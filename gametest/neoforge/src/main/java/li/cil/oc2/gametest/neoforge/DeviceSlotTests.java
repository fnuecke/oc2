/* SPDX-License-Identifier: MIT */

package li.cil.oc2.gametest.neoforge;

import li.cil.oc2.api.bus.device.DeviceTypes;
import li.cil.oc2.common.container.DeviceTypeSlotItemHandler;
import li.cil.oc2.common.item.Items;
import li.cil.oc2.gametest.fixture.ComputerFixture;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.neoforged.testframework.annotation.ForEachTest;
import net.neoforged.testframework.annotation.TestHolder;
import net.neoforged.testframework.gametest.GameTest;

import static li.cil.oc2.gametest.util.TestSupport.*;

@ForEachTest(groups = "device_slot")
public final class DeviceSlotTests {
    @GameTest(template = TEMPLATE_ID, timeoutTicks = 100)
    @TestHolder
    public static void clickingInstalledDeviceWithOtherDeviceSwapsThem(final GameTestHelper helper) {
        final Player player = fakePlayer(helper);
        final ComputerFixture computer = ComputerFixture.place(helper, player);
        helper.startSequence()
            .thenExecuteAfter(10, () -> {
                computer.install(DeviceTypes.CPU.get(), new ItemStack(Items.CPU_RISCV.get()));
                final SlotMenu menu = new SlotMenu(computer);

                menu.setCarried(new ItemStack(Items.MEMORY_SMALL.get()));
                menu.clicked(0, 0, ClickType.PICKUP, player);
                assertTrue(helper, "memory is rejected by the CPU slot", computer.slot(DeviceTypes.CPU.get()).is(Items.CPU_RISCV.get()));

                menu.setCarried(new ItemStack(Items.CPU_Z80.get()));
                menu.clicked(0, 0, ClickType.PICKUP, player);
                assertTrue(helper, "Z80 is installed", computer.slot(DeviceTypes.CPU.get()).is(Items.CPU_Z80.get()));
                assertTrue(helper, "RISC-V CPU is carried", menu.getCarried().is(Items.CPU_RISCV.get()));
            })
            .thenSucceed();
    }

    // --------------------------------------------------------------------- //

    private static final class SlotMenu extends AbstractContainerMenu {
        private SlotMenu(final ComputerFixture computer) {
            super(null, 0);
            addSlot(new DeviceTypeSlotItemHandler(computer.handler(DeviceTypes.CPU.get()), DeviceTypes.CPU.get(), 0, 0, 0));
        }

        @Override
        public ItemStack quickMoveStack(final Player player, final int index) {
            return ItemStack.EMPTY;
        }

        @Override
        public boolean stillValid(final Player player) {
            return true;
        }
    }
}
