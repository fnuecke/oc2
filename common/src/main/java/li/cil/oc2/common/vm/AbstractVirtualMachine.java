/* SPDX-License-Identifier: MIT */

package li.cil.oc2.common.vm;

import li.cil.oc2.api.bus.device.vm.ArchitectureType;
import li.cil.oc2.api.bus.device.vm.FirmwareLoader;
import li.cil.oc2.api.bus.device.vm.VMDeviceLoadResult;
import li.cil.oc2.common.Constants;
import li.cil.oc2.common.bus.CommonDeviceBusController;
import li.cil.oc2.common.serialization.NBTSerialization;
import li.cil.oc2.common.util.SerializationUtils;
import li.cil.oc2.common.util.TickUtils;
import li.cil.oc2.common.vm.arch.AbstractArchitecture;
import li.cil.oc2.common.vm.arch.R5Architecture;
import li.cil.oc2.common.vm.arch.Z80Architecture;
import li.cil.sedna.api.memory.MemoryAccessException;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import javax.annotation.Nullable;
import java.time.Duration;
import java.util.function.LongSupplier;

public abstract class AbstractVirtualMachine implements VirtualMachine, VirtualMachineClientState {
    private static final Logger LOGGER = LogManager.getLogger(AbstractVirtualMachine.class);

    // --------------------------------------------------------------------- //

    private static final String ARCHITECTURE_TAG_NAME = "architecture";
    private static final String STATE_TAG_NAME = "state";
    private static final String RUNNER_TAG_NAME = "runner";

    public static final String BUS_STATE_TAG_NAME = "busState";
    public static final String RUN_STATE_TAG_NAME = "runState";
    public static final String BOOT_ERROR_TAG_NAME = "bootError";

    private static final int DEVICE_LOAD_RETRY_INTERVAL = TickUtils.toTicks(Duration.ofSeconds(10));

    // --------------------------------------------------------------------- //

    private final CommonDeviceBusController busController;
    private CommonDeviceBusController.BusState busState = CommonDeviceBusController.BusState.SCAN_PENDING;
    private int loadDevicesDelay;

    @Nullable
    private AbstractArchitecture architecture;
    @Nullable
    private PendingState pending;

    private DeviceLocationProvider deviceLocationProvider = unused -> DeviceLocation.UNSPECIFIED;
    private LongSupplier gameTimeSource = () -> 0L;

    private AbstractTerminalVMRunner runner;
    private VMRunState runState = VMRunState.STOPPED;
    @Nullable
    private Component bootError;

    // --------------------------------------------------------------------- //

    public AbstractVirtualMachine(final CommonDeviceBusController busController) {
        this.busController = busController;

        busController.onArchitectureChanged.add(this::handleArchitectureChanged);
        busController.onAfterDeviceScan.add(this::handleAfterDeviceScan);
        busController.onAfterBusScan.add(this::handleAfterBusScan);
        busController.onSaving.add(this::joinWorkerThread);
    }

    // --------------------------------------------------------------------- //

    public CommonDeviceBusController getBusController() {
        return busController;
    }

    public void setGameTimeSource(final LongSupplier gameTime) {
        gameTimeSource = gameTime;
    }

    public void dispose() {
        disposeArchitecture();
        busController.dispose();
    }

    public void suspend() {
        joinWorkerThread();
        if (architecture != null) {
            pending = capturePendingState(architecture);
            architecture.unmountAllDevices();
        }
    }

    // --------------------------------------------------------------------- //
    // VirtualMachine

    @Override
    public CommonDeviceBusController.BusState getBusState() {
        return busState;
    }

    @Override
    public VMRunState getRunState() {
        return runState;
    }

    @Override
    @Nullable
    public Component getBootError() {
        return bootError;
    }

    @Override
    @Nullable
    public Component getError() {
        switch (busState) {
            case SCAN_PENDING:
            case INCOMPLETE:
                return Component.translatable(Constants.COMPUTER_BUS_STATE_INCOMPLETE);
            case TOO_COMPLEX:
                return Component.translatable(Constants.COMPUTER_BUS_STATE_TOO_COMPLEX);
            case MULTIPLE_CONTROLLERS:
                return Component.translatable(Constants.COMPUTER_BUS_STATE_MULTIPLE_CONTROLLERS);
            case READY:
                switch (runState) {
                    case STOPPED:
                    case LOADING_DEVICES:
                        return bootError;
                }
                break;
        }
        return null;
    }

    @Override
    public boolean isRunning() {
        return getBusState() == CommonDeviceBusController.BusState.READY &&
            getRunState() == VMRunState.RUNNING;
    }

    @Override
    public void start() {
        if (runState == VMRunState.RUNNING) {
            return;
        }

        setBootError(null);
        setRunState(VMRunState.LOADING_DEVICES);
        loadDevicesDelay = 0;
    }

    @Override
    public void shutdown() {
        if (architecture == null || !architecture.requestShutdown()) {
            stop();
        }
    }

    @Override
    public void reboot() {
        if (runState == VMRunState.STOPPED) {
            return;
        }

        if (architecture == null || !architecture.requestReboot()) {
            stop();
            start();
        }
    }

    @Override
    public void stop() {
        stopRunnerAndReset();
    }

    // --------------------------------------------------------------------- /
    // VirtualMachineClientState

    @Override
    @Environment(EnvType.CLIENT)
    public void setBusStateClient(final CommonDeviceBusController.BusState value) {
        busState = value;
    }

    @Override
    @Environment(EnvType.CLIENT)
    public void setRunStateClient(final VMRunState value) {
        runState = value;
    }

    @Override
    @Environment(EnvType.CLIENT)
    public void setBootErrorClient(@Nullable final Component value) {
        bootError = value;
    }

    // --------------------------------------------------------------------- //

    public void tick() {
        busController.scan();
        setBusState(busController.getState());
        if (busState != CommonDeviceBusController.BusState.READY) {
            return;
        }

        if (architecture != null && architecture.isRestarting()) {
            stop();
            start();
        }

        switch (runState) {
            case LOADING_DEVICES -> load();
            case RUNNING -> run();
        }
    }

    public void serialize(final ValueOutput output) {
        joinWorkerThread();

        if (architecture == null) {
            // Didn't get to set architecture, save what we loaded, if anything.
            if (pending != null) {
                output.putString(ARCHITECTURE_TAG_NAME, pending.architectureType().name());
                output.store(STATE_TAG_NAME, CompoundTag.CODEC, pending.state());
            }
            if (pending != null && pending.runner() != null) {
                output.store(RUNNER_TAG_NAME, CompoundTag.CODEC, pending.runner());
            } else {
                SerializationUtils.putEnum(output, RUN_STATE_TAG_NAME, runState);
            }
            return;
        }

        if (runner != null) {
            output.store(RUNNER_TAG_NAME, CompoundTag.CODEC, NBTSerialization.serialize(runner));
        } else {
            SerializationUtils.putEnum(output, RUN_STATE_TAG_NAME, runState);
        }

        output.store(STATE_TAG_NAME, CompoundTag.CODEC, NBTSerialization.serialize(architecture));
        output.putString(ARCHITECTURE_TAG_NAME, architecture.getType().name());
    }

    public void deserialize(final ValueInput input) {
        if (architecture != null) {
            joinWorkerThread();
            architecture.unmountAllDevices();
            disposeArchitecture();
        }

        final CompoundTag runnerTag = input.read(RUNNER_TAG_NAME, CompoundTag.CODEC).orElse(null);
        if (runnerTag != null) {
            runState = VMRunState.LOADING_DEVICES;
        } else {
            runState = SerializationUtils.getEnum(input, RUN_STATE_TAG_NAME, VMRunState.class);
            if (runState == null) {
                runState = VMRunState.STOPPED;
            } else if (runState == VMRunState.RUNNING) {
                runState = VMRunState.LOADING_DEVICES;
            }
        }

        final ArchitectureType architectureType = input.getString(ARCHITECTURE_TAG_NAME)
            .map(AbstractVirtualMachine::findArchitecture).orElse(null);
        final CompoundTag stateTag = input.read(STATE_TAG_NAME, CompoundTag.CODEC).orElse(null);
        pending = architectureType != null && stateTag != null
            ? new PendingState(architectureType, stateTag, runnerTag)
            : null;
    }

    public void joinWorkerThread() {
        if (runner != null) {
            runner.join();
        }
    }

    public void flushTerminalOutput() {
        if (runner != null) {
            runner.flushPendingOutput();
        }
    }

    // --------------------------------------------------------------------- //

    protected final void setDeviceLocationProvider(final DeviceLocationProvider provider) {
        deviceLocationProvider = provider;
    }

    protected abstract AbstractTerminalVMRunner createRunner(AbstractArchitecture architecture);

    protected abstract boolean hasEnergy(final int amount);

    protected abstract boolean consumeEnergy(final int amount);

    protected abstract int getCpuFrequency();

    protected void handleBusStateChanged(final CommonDeviceBusController.BusState value) {
    }

    protected void handleRunStateChanged(final VMRunState value) {
    }

    protected void handleBootErrorChanged(@Nullable final Component value) {
    }

    protected void error(@Nullable final Component message) {
        error(message, true);
    }

    protected void error(@Nullable final Component message, final boolean reset) {
        if (reset) {
            stopRunnerAndReset();
        }
        setBootError(message);
    }

    protected void stopRunnerAndReset() {
        joinWorkerThread();
        setRunState(VMRunState.STOPPED);

        if (architecture != null) {
            architecture.stopAndReset();
        }

        pending = null;
        runner = null;
    }

    // --------------------------------------------------------------------- //

    // Technically private, for tests only.
    public long getInstructionsRetired() {
        return architecture != null ? architecture.getInstructionsRetired() : 0;
    }

    @Nullable
    private static ArchitectureType findArchitecture(final String name) {
        for (final ArchitectureType value : ArchitectureType.values()) {
            if (value.name().equals(name)) {
                return value;
            }
        }

        LOGGER.warn("Discarding state of unknown architectureType [{}].", name);
        return null;
    }

    private void applyArchitecture(final ArchitectureType type) {
        if (architecture != null && architecture.getType() == type) {
            applyPendingState(architecture);
            return;
        }

        joinWorkerThread();

        if (architecture != null) {
            architecture.stopAndReset();
            architecture.dispose();
            runner = null;
        }

        final var config = new AbstractArchitecture.Config(
            device -> deviceLocationProvider.getDeviceLocation(device),
            this::joinWorkerThread,
            () -> gameTimeSource.getAsLong(),
            this::consumeInvocationEnergy);
        architecture = switch (type) {
            case RISCV -> new R5Architecture(config);
            case Z80 -> new Z80Architecture(config);
        };
        architecture.setFrequency(getCpuFrequency());

        applyPendingState(architecture);

        architecture.handleAfterDeviceScan(busController);
    }

    private void disposeArchitecture() {
        joinWorkerThread();
        if (architecture != null) {
            architecture.dispose();
            architecture = null;
            runner = null;
        }
    }

    private PendingState capturePendingState(final AbstractArchitecture architecture) {
        return new PendingState(
            architecture.getType(),
            NBTSerialization.serialize(architecture),
            runner != null ? NBTSerialization.serialize(runner) : null);
    }

    private void applyPendingState(final AbstractArchitecture architecture) {
        final PendingState pending = this.pending;
        this.pending = null;

        if (pending == null || pending.architectureType() != architecture.getType()) {
            return;
        }

        try {
            NBTSerialization.deserialize(pending.state(), architecture);
            if (pending.runner() != null) {
                runner = createRunner(architecture);
                NBTSerialization.deserialize(pending.runner(), runner);
            }
        } catch (final Throwable e) {
            LOGGER.error("Failed restoring virtual machine state; it will start cold.", e);
            setRunState(VMRunState.STOPPED);
            runner = null;
        }
    }

    private void load() {
        if (loadDevicesDelay > 0) {
            loadDevicesDelay--;
            return;
        }

        if (!hasEnergy(busController.getEnergyConsumption())) {
            // Don't even start running if we couldn't keep running.
            error(Component.translatable(Constants.COMPUTER_ERROR_NOT_ENOUGH_ENERGY));
            return;
        }

        final var selected = busController.getArchitectureType();
        if (selected.isEmpty()) {
            error(Component.translatable(Constants.COMPUTER_ERROR_MISSING_CPU));
            return;
        }

        applyArchitecture(selected.get());

        if (busController.getDevices().stream().noneMatch(device -> device instanceof FirmwareLoader)) {
            error(Component.translatable(Constants.COMPUTER_ERROR_MISSING_FIRMWARE));
            return;
        }

        final VMDeviceLoadResult loadResult = architecture.mountVMDevices();
        if (!loadResult.wasSuccessful()) {
            final Component message = loadResult.getErrorMessage() != null
                ? loadResult.getErrorMessage()
                : Component.translatable(Constants.COMPUTER_ERROR_UNKNOWN);
            error(message, loadResult.isPermanent());
            if (!loadResult.isPermanent()) {
                loadDevicesDelay = DEVICE_LOAD_RETRY_INTERVAL;
            }
            return;
        }

        // May have a valid runner after load. In which case we just had to wait for
        // bus setup and devices to load. So we can keep using it.
        if (runner == null) {
            architecture.setFrequency(getCpuFrequency());
            try {
                architecture.boot();
            } catch (final IllegalStateException e) {
                // Either no memory is installed at all, or on RISC-V the FDT did not fit into
                // what there is. Technically it's possible to run with a program that only uses
                // registers. But not supporting that esoteric use-case loses out against
                // avoiding people getting confused for having forgotten to add some RAM modules.
                error(Component.translatable(Constants.COMPUTER_ERROR_INSUFFICIENT_MEMORY));
                return;
            } catch (final MemoryAccessException e) {
                LOGGER.error("Failed booting virtual machine.", e);
                error(Component.translatable(Constants.COMPUTER_ERROR_UNKNOWN));
                return;
            }

            runner = createRunner(architecture);
        }

        architecture.mountDynamicDevices();

        setRunState(VMRunState.RUNNING);

        // Only start running next tick. Doing so gives loaded devices one tick to do async
        // initialization. This is used by devices to restore data from disk, for example.
    }

    private void run() {
        final Component runtimeError = runner.getRuntimeError();
        if (runtimeError != null) {
            error(runtimeError);
            return;
        }

        if (!architecture.isRunning()) {
            stopRunnerAndReset();
            return;
        }

        if (!consumeEnergy(busController.getEnergyConsumption())) {
            error(Component.translatable(Constants.COMPUTER_ERROR_NOT_ENOUGH_ENERGY));
            return;
        }

        runner.tick();
    }

    private boolean consumeInvocationEnergy(final int amount) {
        if (amount < 0) {
            throw new IllegalArgumentException("Energy amount [" + amount + "] is negative.");
        }
        return consumeEnergy(amount);
    }

    private void setBusState(final CommonDeviceBusController.BusState value) {
        if (value == busState) {
            return;
        }

        busState = value;

        handleBusStateChanged(busState);
    }

    private void setRunState(final VMRunState value) {
        if (value == runState) {
            return;
        }

        runState = value;

        handleRunStateChanged(value);
    }

    private void setBootError(@Nullable final Component value) {
        bootError = value;
        handleBootErrorChanged(value);
    }

    private void handleArchitectureChanged(@Nullable final ArchitectureType type) {
        if (architecture == null || runState == VMRunState.STOPPED) {
            return;
        }

        error(Component.translatable(type == null
            ? Constants.COMPUTER_ERROR_MISSING_CPU
            : Constants.COMPUTER_ERROR_STATE_LOST));
    }

    private void handleAfterDeviceScan() {
        joinWorkerThread();
        if (architecture != null) {
            architecture.handleAfterDeviceScan(busController);
        }

        if (runState == VMRunState.RUNNING) {
            runState = VMRunState.LOADING_DEVICES;
        }
    }

    private void handleAfterBusScan() {
        if (runner != null && architecture.getFrequency() != getCpuFrequency()) {
            error(Component.translatable(Constants.COMPUTER_ERROR_STATE_LOST));
        }
    }

    private record PendingState(ArchitectureType architectureType, CompoundTag state, @Nullable CompoundTag runner) {
    }
}
