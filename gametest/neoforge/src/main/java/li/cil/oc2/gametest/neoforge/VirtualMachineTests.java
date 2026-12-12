/* SPDX-License-Identifier: MIT */

package li.cil.oc2.gametest.neoforge;

import li.cil.oc2.api.bus.device.DeviceTypes;
import li.cil.oc2.common.Config;
import li.cil.oc2.common.Constants;
import li.cil.oc2.common.bus.device.data.BlockDeviceDataRegistry;
import li.cil.oc2.common.bus.device.item.MemoryDevice;
import li.cil.oc2.common.item.Items;
import li.cil.oc2.common.util.SerializationUtils;
import li.cil.oc2.common.vm.AbstractVirtualMachine;
import li.cil.oc2.common.vm.VMRunState;
import li.cil.oc2.common.vm.VMRunner;
import li.cil.oc2.common.vm.arch.AbstractArchitecture;
import li.cil.oc2.common.vm.arch.R5Architecture;
import li.cil.oc2.gametest.fixture.ComputerFixture;
import li.cil.oc2.gametest.fixture.Hardware;
import li.cil.oc2.gametest.fixture.MachineFixture;
import li.cil.oc2.gametest.fixture.RobotFixture;
import li.cil.sedna.api.Sizes;
import li.cil.sedna.api.memory.MemoryAccessException;
import li.cil.sedna.riscv.R5Board;
import li.cil.sedna.riscv.R5MemoryRangeAllocationStrategy;
import net.minecraft.core.RegistryAccess;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.item.ItemStack;
import net.neoforged.testframework.annotation.ForEachTest;
import net.neoforged.testframework.annotation.TestHolder;
import net.neoforged.testframework.gametest.GameTest;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import static li.cil.oc2.gametest.util.TestSupport.*;
import static li.cil.oc2.gametest.util.TestSupport.TEMPLATE_ID;

@ForEachTest(groups = "virtual_machine")
public final class VirtualMachineTests {
    private static final String BOOT_RELOAD_BATCH = "oc2_boot_reload";

    // --------------------------------------------------------------------- //

    @GameTest(template = TEMPLATE_ID, timeoutTicks = 900)
    @TestHolder
    public static void computerNeedsAProcessorToRun(final GameTestHelper helper) {
        final ComputerFixture computer = ComputerFixture.placePowered(helper, COMPUTER_POS);

        helper.startSequence()
            .thenExecuteAfter(20, () -> computer
                .install(DeviceTypes.FLASH_MEMORY.get(), Items.FLASH_MEMORY.get().withData(BlockDeviceDataRegistry.FIRMWARE_RISCV.getId()))
                .install(DeviceTypes.MEMORY.get(), new ItemStack(Items.MEMORY_LARGE.get()))
                .install(DeviceTypes.HARD_DRIVE.get(), Items.HARD_DRIVE_LARGE.get().withData(BlockDeviceDataRegistry.SEDNA_LINUX.getId())))
            .thenExecuteAfter(20, computer::start)
            .thenExecuteAfter(60, () -> {
                computer.assertRunState(VMRunState.STOPPED, "without a processor");
                if (computer.virtualMachine().getBootError() == null) {
                    throw new GameTestAssertException(Component.literal("a machine with no processor must say so, not fail silently"), 0);
                }
            })
            .thenExecute(() -> computer.install(DeviceTypes.CPU.get(), new ItemStack(Items.CPU_RISCV.get())))
            .thenExecuteAfter(20, computer::start)
            .thenExecuteAfter(300, () -> computer.assertRunState(VMRunState.RUNNING, "once a processor is installed"))
            .thenExecute(computer::stop)
            .thenExecuteAfter(60, () -> computer.assertRunState(VMRunState.STOPPED, "after stop"))
            .thenSucceed();
    }

    @GameTest(template = TEMPLATE_ID, timeoutTicks = 900)
    @TestHolder
    public static void removingProcessorStopsComputer(final GameTestHelper helper) {
        final ComputerFixture computer = ComputerFixture.placePowered(helper, COMPUTER_POS);

        helper.startSequence()
            .thenExecuteAfter(20, () -> Hardware.installLinux(computer))
            .thenExecuteAfter(20, computer::start)
            .thenExecuteAfter(300, () -> {
                computer.assertRunState(VMRunState.RUNNING, "precondition");
                computer.uninstall(DeviceTypes.CPU.get());
            })
            .thenExecuteAfter(60, () -> {
                computer.assertRunState(VMRunState.STOPPED, "after the processor was removed");
                computer.assertBootError(Constants.COMPUTER_ERROR_MISSING_CPU, "a machine losing its processor must say so");
            })
            .thenSucceed();
    }

    @GameTest(template = TEMPLATE_ID, timeoutTicks = 900)
    @TestHolder
    public static void swappingProcessorStopsComputer(final GameTestHelper helper) {
        final ComputerFixture computer = ComputerFixture.placePowered(helper, COMPUTER_POS);

        helper.startSequence()
            .thenExecuteAfter(20, () -> Hardware.installLinux(computer))
            .thenExecuteAfter(20, computer::start)
            .thenExecuteAfter(300, () -> {
                computer.assertRunState(VMRunState.RUNNING, "precondition");
                computer.uninstall(DeviceTypes.CPU.get());
                computer.install(DeviceTypes.CPU.get(), new ItemStack(Items.CPU_Z80.get()));
            })
            .thenExecuteAfter(60, () -> {
                computer.assertRunState(VMRunState.STOPPED, "after the processor was swapped");
                computer.assertBootError(Constants.COMPUTER_ERROR_STATE_LOST, "a machine losing its state to a new architecture must say so");
            })
            .thenSucceed();
    }

    @GameTest(template = TEMPLATE_ID, timeoutTicks = 900)
    @TestHolder
    public static void swappingProcessorFrequencyStopsComputer(final GameTestHelper helper) {
        final ComputerFixture computer = ComputerFixture.placePowered(helper, COMPUTER_POS);

        helper.startSequence()
            .thenExecuteAfter(20, () -> Hardware.installLinux(computer))
            .thenExecuteAfter(20, computer::start)
            .thenExecuteAfter(300, () -> {
                computer.assertRunState(VMRunState.RUNNING, "precondition");
                computer.uninstall(DeviceTypes.CPU.get());
                computer.install(DeviceTypes.CPU.get(), Items.CPU_RISCV.get().withFrequency(new ItemStack(Items.CPU_RISCV.get()), Config.riscvCycleBudgetPerSecond / 2));
            })
            .thenExecuteAfter(60, () -> {
                computer.assertRunState(VMRunState.STOPPED, "after the processor was swapped for a slower one");
                computer.assertBootError(Constants.COMPUTER_ERROR_STATE_LOST, "a machine losing its clock rate must say so");
            })
            .thenSucceed();
    }

    @GameTest(template = TEMPLATE_ID, timeoutTicks = 900)
    @TestHolder
    public static void unrecoverableTrapStopsComputer(final GameTestHelper helper) {
        final ComputerFixture computer = ComputerFixture.placePowered(helper, COMPUTER_POS);

        helper.startSequence()
            .thenExecuteAfter(20, () -> Hardware.installLinux(computer))
            .thenExecuteAfter(20, computer::start)
            .thenExecuteAfter(300, () -> {
                computer.assertRunState(VMRunState.RUNNING, "precondition");
                // Wipes the firmware, so the next machine level trap faults in its handler.
                zeroMemory(computer, R5MemoryRangeAllocationStrategy.PHYSICAL_MEMORY_FIRST, 64 * 1024);
            })
            .thenExecuteAfter(60, () -> {
                computer.assertRunState(VMRunState.STOPPED, "after the trap handler was wiped");
                computer.assertBootError(Constants.COMPUTER_ERROR_HALTED, "a halted processor must say so");
            })
            .thenSucceed();
    }

    @GameTest(template = TEMPLATE_ID, timeoutTicks = 900)
    @TestHolder
    public static void runningComputerConsumesEnergy(final GameTestHelper helper) {
        final ComputerFixture computer = ComputerFixture.placePowered(helper, COMPUTER_POS);

        final long[] charged = new long[1];
        helper.startSequence()
            .thenExecuteAfter(20, () -> Hardware.installLinux(computer))
            .thenExecuteAfter(20, computer::start)
            .thenExecuteAfter(200, () -> {
                charged[0] = computer.energy();
                if (charged[0] <= 0) {
                    throw new GameTestAssertException(Component.literal("computer never charged from the creative source"), 0);
                }
                breakBlock(helper, POWER_POS);
            })
            .thenExecuteAfter(120, () -> {
                final long drained = computer.energy();
                if (drained >= charged[0]) {
                    throw new GameTestAssertException(Component.literal("energy did not drain once the source was removed: "
                        + charged[0] + " -> " + drained), 0);
                }
            })
            .thenSucceed();
    }

    @GameTest(template = TEMPLATE_ID, timeoutTicks = BOOT_TIMEOUT_TICKS, batch = BOOT_RELOAD_BATCH)
    @TestHolder
    public static void bootedGuestSurvivesSaveAndLoad(final GameTestHelper helper) {
        final ComputerFixture computer = ComputerFixture.placePowered(helper, COMPUTER_POS);

        final long[] instructionsAtReload = new long[1];
        final List<String> memoryAtReload = new ArrayList<>();
        helper.startSequence()
            .thenExecuteAfter(20, () -> Hardware.installLinux(computer))
            .thenExecuteAfter(20, computer::start)
            .thenWaitUntil(() -> requireBooted(computer))
            .thenExecute(() -> {
                memoryAtReload.addAll(memory(computer));
                computer.load(computer.save());
                instructionsAtReload[0] = computer.guestInstructions();
            })
            .thenWaitUntil(() -> {
                computer.assertNoGuestPanic();
                computer.assertRunState(VMRunState.RUNNING, "after reload");
                if (computer.guestInstructions() <= instructionsAtReload[0]) {
                    throw new GameTestAssertException(Component.literal("guest is not retiring instructions after reload"), 0);
                }
                if (!memory(computer).equals(memoryAtReload)) {
                    throw new GameTestAssertException(Component.literal("memory did not survive reload: "
                        + memoryAtReload + " -> " + memory(computer)), 0);
                }
            })
            .thenSucceed();
    }

    @GameTest(template = TEMPLATE_ID, timeoutTicks = BOOT_TIMEOUT_TICKS, batch = BOOT_RELOAD_BATCH)
    @TestHolder
    public static void runningRobotKeepsMemoryOnSaveAndLoad(final GameTestHelper helper) {
        final RobotFixture robot = RobotFixture.place(helper, ROBOT_POS);

        final long[] instructionsAtReload = new long[1];
        final List<String> memoryAtReload = new ArrayList<>();
        helper.startSequence()
            .thenExecuteAfter(20, () -> {
                robot.charge();
                Hardware.installLinux(robot);
            })
            .thenExecuteAfter(20, robot::start)
            .thenWaitUntil(() -> {
                robot.charge();
                robot.assertRunState(VMRunState.RUNNING, "before reload");
                if (robot.guestInstructions() == 0) {
                    throw new GameTestAssertException(Component.literal("guest has not started yet"), 0);
                }
            })
            .thenExecute(() -> {
                memoryAtReload.addAll(memory(robot));
                final RegistryAccess registries = helper.getLevel().registryAccess();
                final CompoundTag tag = SerializationUtils.saveToTag(ProblemReporter.Collector.EMPTY_ROOT, registries, robot.entity()::saveWithoutId);
                SerializationUtils.loadFromTag(ProblemReporter.Collector.EMPTY_ROOT, registries, tag, robot.entity()::load);
                instructionsAtReload[0] = robot.guestInstructions();
            })
            .thenWaitUntil(() -> {
                robot.charge();
                robot.assertNoGuestPanic();
                robot.assertRunState(VMRunState.RUNNING, "after reload");
                if (robot.guestInstructions() <= instructionsAtReload[0]) {
                    throw new GameTestAssertException(Component.literal("guest is not retiring instructions after reload"), 0);
                }
                if (!memory(robot).equals(memoryAtReload)) {
                    throw new GameTestAssertException(Component.literal("memory did not survive reload: "
                        + memoryAtReload + " -> " + memory(robot)), 0);
                }
            })
            .thenSucceed();
    }

    @GameTest(template = TEMPLATE_ID, timeoutTicks = 900)
    @TestHolder
    public static void taggedProcessorAndMemoryAreApplied(final GameTestHelper helper) {
        final int frequency = Config.riscvCycleBudgetPerSecond / 2;
        final int capacity = 12 * Constants.MEGABYTE;
        final ComputerFixture computer = ComputerFixture.placePowered(helper, COMPUTER_POS);

        helper.startSequence()
            .thenExecuteAfter(20, () -> computer
                .install(DeviceTypes.CPU.get(), Items.CPU_RISCV.get().withFrequency(new ItemStack(Items.CPU_RISCV.get()), frequency))
                .install(DeviceTypes.FLASH_MEMORY.get(), Items.FLASH_MEMORY.get().withData(BlockDeviceDataRegistry.FIRMWARE_RISCV.getId()))
                .install(DeviceTypes.MEMORY.get(), Items.MEMORY_SMALL.get().withCapacity(capacity))
                .install(DeviceTypes.HARD_DRIVE.get(), Items.HARD_DRIVE_LARGE.get().withData(BlockDeviceDataRegistry.SEDNA_LINUX.getId())))
            .thenExecuteAfter(20, computer::start)
            .thenExecuteAfter(100, () -> {
                computer.assertRunState(VMRunState.RUNNING, "with a tagged processor and memory");
                assertFrequency(computer, frequency, "after start");
                final List<Integer> sizes = memorySizes(computer);
                if (!sizes.equals(List.of(capacity))) {
                    throw new GameTestAssertException(Component.literal("expected memory of " + capacity + " bytes, got " + sizes), 0);
                }
                computer.load(computer.save());
            })
            .thenExecuteAfter(20, () -> {
                computer.assertRunState(VMRunState.RUNNING, "after reload");
                assertFrequency(computer, frequency, "after reload");
            })
            .thenSucceed();
    }

    @GameTest(template = TEMPLATE_ID, timeoutTicks = 900)
    @TestHolder
    public static void slowProcessorRunsItsCycleBudget(final GameTestHelper helper) {
        final int cyclesPerTick = 10;
        final int ticks = 40;
        final ComputerFixture computer = ComputerFixture.placePowered(helper, COMPUTER_POS);

        final long[] start = new long[1];
        helper.startSequence()
            .thenExecuteAfter(20, () -> {
                Hardware.installLinux(computer);
                computer.uninstall(DeviceTypes.CPU.get());
                computer.install(DeviceTypes.CPU.get(), Items.CPU_RISCV.get().withFrequency(new ItemStack(Items.CPU_RISCV.get()), cyclesPerTick * VMRunner.TICKS_PER_SECOND));
            })
            .thenExecuteAfter(20, computer::start)
            .thenExecuteAfter(20, () -> {
                computer.assertRunState(VMRunState.RUNNING, "with a slow processor");
                start[0] = runnerCycles(computer);
            })
            .thenExecuteAfter(ticks, () -> {
                final long elapsed = runnerCycles(computer) - start[0];
                if (elapsed < (ticks - 2) * cyclesPerTick || elapsed > (ticks + 2) * cyclesPerTick) {
                    throw new GameTestAssertException(Component.literal("expected about " + ticks * cyclesPerTick + " cycles, got " + elapsed), 0);
                }
            })
            .thenSucceed();
    }

    // --------------------------------------------------------------------- //

    private static AbstractArchitecture architecture(final ComputerFixture computer) {
        try {
            final Field architectureField = AbstractVirtualMachine.class.getDeclaredField("architecture");
            architectureField.setAccessible(true);
            return (AbstractArchitecture) architectureField.get(computer.virtualMachine());
        } catch (final ReflectiveOperationException e) {
            throw new GameTestAssertException(Component.literal("could not access architecture: " + e), 0);
        }
    }

    private static long runnerCycles(final ComputerFixture computer) {
        try {
            final Field runnerField = AbstractVirtualMachine.class.getDeclaredField("runner");
            runnerField.setAccessible(true);
            final Field cyclesField = VMRunner.class.getDeclaredField("cycles");
            cyclesField.setAccessible(true);
            return cyclesField.getLong(runnerField.get(computer.virtualMachine()));
        } catch (final ReflectiveOperationException e) {
            throw new GameTestAssertException(Component.literal("could not access runner cycles: " + e), 0);
        }
    }

    private static void assertFrequency(final ComputerFixture computer, final int expected, final String what) {
        final int actual = architecture(computer).getFrequency();
        if (actual != expected) {
            throw new GameTestAssertException(Component.literal(what + ": expected frequency " + expected + ", got " + actual), 0);
        }
    }

    private static List<Integer> memorySizes(final MachineFixture machine) {
        try {
            final Field sizeField = MemoryDevice.class.getDeclaredField("size");
            sizeField.setAccessible(true);
            final List<Integer> sizes = new ArrayList<>();
            for (final var device : machine.devices()) {
                if (device instanceof MemoryDevice) {
                    sizes.add(sizeField.getInt(device));
                }
            }
            return sizes;
        } catch (final ReflectiveOperationException e) {
            throw new GameTestAssertException(Component.literal("could not access memory size: " + e), 0);
        }
    }

    private static void zeroMemory(final ComputerFixture computer, final long address, final int length) {
        try {
            final Field boardField = R5Architecture.class.getDeclaredField("board");
            boardField.setAccessible(true);
            final R5Board board = (R5Board) boardField.get(architecture(computer));
            for (int offset = 0; offset < length; offset += 8) {
                board.getMemoryMap().store(address + offset, 0, Sizes.SIZE_64_LOG2);
            }
        } catch (final ReflectiveOperationException | MemoryAccessException e) {
            throw new GameTestAssertException(Component.literal("could not wipe guest memory: " + e), 0);
        }
    }

    private static List<String> memory(final MachineFixture machine) {
        return machine.devices().stream()
            .filter(device -> device instanceof MemoryDevice)
            .map(device -> SerializationUtils.saveToTag(ProblemReporter.Collector.EMPTY_ROOT, RegistryAccess.EMPTY, device::serialize).toString())
            .sorted()
            .toList();
    }

    private static void requireBooted(final ComputerFixture computer) {
        computer.assertNoGuestPanic();
        final String text = computer.screen();
        if (!text.contains("Mounted root") || !text.contains("Run /sbin/init")) {
            throw new GameTestAssertException(Component.literal("guest has not handed off to userspace; screen:\n" + text), 0);
        }
    }

    // --------------------------------------------------------------------- //

    private VirtualMachineTests() {
    }
}
