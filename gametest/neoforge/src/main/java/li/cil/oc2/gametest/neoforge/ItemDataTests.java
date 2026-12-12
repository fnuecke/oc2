/* SPDX-License-Identifier: MIT */

package li.cil.oc2.gametest.neoforge;

import li.cil.oc2.api.bus.device.vm.ArchitectureType;
import li.cil.oc2.common.Config;
import li.cil.oc2.common.blockentity.BlockEntities;
import li.cil.oc2.common.item.CpuItem;
import li.cil.oc2.common.item.Items;
import li.cil.oc2.common.item.NetworkInterfaceCardItem;
import li.cil.oc2.common.util.ItemStackUtils;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static li.cil.oc2.gametest.util.TestSupport.MOD_ID;
import static li.cil.oc2.gametest.util.TestSupport.TEMPLATE;

@GameTestHolder(MOD_ID)
@PrefixGameTestTemplate(false)
public final class ItemDataTests {
    private static final String KEY = "test_key";

    // --------------------------------------------------------------------- //

    @GameTest(template = TEMPLATE)
    public static void networkCardSideConfigurationPersists(final GameTestHelper helper) {
        final ItemStack card = new ItemStack(Items.NETWORK_INTERFACE_CARD.get());

        for (final Direction side : Direction.values()) {
            if (!NetworkInterfaceCardItem.getSideConfiguration(card, side)) {
                throw new GameTestAssertException("a fresh card should enable every side, but " + side + " was off");
            }
        }
        if (NetworkInterfaceCardItem.hasConfiguration(card)) {
            throw new GameTestAssertException("a fresh card should not report a configuration");
        }

        NetworkInterfaceCardItem.setSideConfiguration(card, Direction.UP, false);

        if (NetworkInterfaceCardItem.getSideConfiguration(card, Direction.UP)) {
            throw new GameTestAssertException("disabling a side did not persist on the stack");
        }
        if (!NetworkInterfaceCardItem.getSideConfiguration(card, Direction.NORTH)) {
            throw new GameTestAssertException("disabling one side must not disable the others");
        }
        if (!NetworkInterfaceCardItem.hasConfiguration(card)) {
            throw new GameTestAssertException("a configured card should report that it is configured");
        }

        NetworkInterfaceCardItem.setSideConfiguration(card, Direction.UP, true);

        if (!NetworkInterfaceCardItem.getSideConfiguration(card, Direction.UP)) {
            throw new GameTestAssertException("re-enabling a side did not persist on the stack");
        }

        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void modDataMutationPersists(final GameTestHelper helper) {
        final ItemStack stack = new ItemStack(Items.FLASH_MEMORY.get());

        ItemStackUtils.modifyModDataTag(stack, tag -> tag.putInt(KEY, 42));

        final int read = ItemStackUtils.getModDataTag(stack).getInt(KEY);
        if (read != 42) {
            throw new GameTestAssertException("mod data did not persist; got " + read);
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void modDataGetterReturnsCopy(final GameTestHelper helper) {
        final ItemStack stack = new ItemStack(Items.FLASH_MEMORY.get());

        final CompoundTag detached = ItemStackUtils.getModDataTag(stack);
        detached.putInt(KEY, 7);

        if (ItemStackUtils.getModDataTag(stack).contains(KEY)) {
            throw new GameTestAssertException(
                "getModDataTag returned a live tag; mutating it must not write through");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void blockEntityDataMutationPersists(final GameTestHelper helper) {
        final ItemStack stack = new ItemStack(Items.COMPUTER.get());

        ItemStackUtils.modifyBlockEntityDataTag(stack, BlockEntities.COMPUTER.get(),
            tag -> tag.putInt(KEY, 13));

        final int read = ItemStackUtils.getBlockEntityDataTag(stack).getInt(KEY);
        if (read != 13) {
            throw new GameTestAssertException(
                "modifyBlockEntityDataTag did not persist: expected 13, got " + read);
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void modDataAndBlockEntityDataAreDistinct(final GameTestHelper helper) {
        final ItemStack stack = new ItemStack(Items.COMPUTER.get());

        ItemStackUtils.modifyModDataTag(stack, tag -> tag.putInt(KEY, 1));
        ItemStackUtils.modifyBlockEntityDataTag(stack, BlockEntities.COMPUTER.get(),
            tag -> tag.putInt(KEY, 2));

        if (ItemStackUtils.getModDataTag(stack).getInt(KEY) != 1) {
            throw new GameTestAssertException("block entity data leaked into mod data");
        }
        if (ItemStackUtils.getBlockEntityDataTag(stack).getInt(KEY) != 2) {
            throw new GameTestAssertException("mod data leaked into block entity data");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void processorFrequencyDefaultsToConfig(final GameTestHelper helper) {
        final CpuItem item = Items.CPU_Z80.get();
        final ItemStack stack = new ItemStack(item);

        if (item.getFrequency(stack) != Config.z80CycleBudgetPerSecond) {
            throw new GameTestAssertException("an untagged processor should run at the configured frequency, got " + item.getFrequency(stack));
        }
        if (item.getEnergyPerTick(stack) != Config.z80CpuEnergyPerTick) {
            throw new GameTestAssertException("an untagged processor should use the configured energy, got " + item.getEnergyPerTick(stack));
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void creativeProcessorRunsAtOneGigahertz(final GameTestHelper helper) {
        final CpuItem item = Items.CPU_CREATIVE.get();
        final ItemStack stack = new ItemStack(item);
        final int energy = (int) Math.round(Config.riscvCpuEnergyPerTick * 1e9 / Config.riscvCycleBudgetPerSecond);

        if (item.getArchitectureType() != ArchitectureType.RISCV) {
            throw new GameTestAssertException("the creative processor should be a RISC-V processor, got " + item.getArchitectureType());
        }
        if (item.getFrequency(stack) != 1_000_000_000) {
            throw new GameTestAssertException("the creative processor should run at 1 GHz, got " + item.getFrequency(stack));
        }
        if (item.getEnergyPerTick(stack) != energy) {
            throw new GameTestAssertException("energy should scale with frequency, got " + item.getEnergyPerTick(stack));
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void processorFrequencyTagScalesEnergy(final GameTestHelper helper) {
        final CpuItem item = Items.CPU_RISCV.get();
        final int frequency = 50_000_000;
        final ItemStack stack = item.withFrequency(new ItemStack(item), frequency);
        final int energy = (int) Math.round(Config.riscvCpuEnergyPerTick * (double) frequency / Config.riscvCycleBudgetPerSecond);

        if (item.getFrequency(stack) != frequency) {
            throw new GameTestAssertException("the frequency tag was not applied, got " + item.getFrequency(stack));
        }
        if (item.getEnergyPerTick(stack) != energy) {
            throw new GameTestAssertException("energy should scale with frequency, got " + item.getEnergyPerTick(stack));
        }
        if (!item.getName(stack).getString().contains("50 MHz")) {
            throw new GameTestAssertException("the name should show the frequency, got " + item.getName(stack).getString());
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void processorFrequencyTagHasALowerBound(final GameTestHelper helper) {
        final CpuItem item = Items.CPU_Z80.get();
        final ItemStack stack = item.withFrequency(new ItemStack(item), 1);

        if (item.getFrequency(stack) != 20) {
            throw new GameTestAssertException("a frequency below one cycle per tick should be raised, got " + item.getFrequency(stack));
        }
        if (item.getEnergyPerTick(stack) != Config.z80CpuEnergyPerTick) {
            throw new GameTestAssertException("a slow processor should use the configured energy, got " + item.getEnergyPerTick(stack));
        }
        helper.succeed();
    }

    // --------------------------------------------------------------------- //

    private ItemDataTests() {
    }
}
