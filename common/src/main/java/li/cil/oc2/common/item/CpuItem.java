/* SPDX-License-Identifier: MIT */

package li.cil.oc2.common.item;

import li.cil.oc2.api.bus.device.vm.ArchitectureType;
import li.cil.oc2.common.Config;
import li.cil.oc2.common.util.ItemStackUtils;
import li.cil.oc2.common.util.TextFormatUtils;
import li.cil.oc2.common.vm.VMRunner;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

import java.util.function.Consumer;
import java.util.function.IntSupplier;

public final class CpuItem extends ModItem {
    private static final String FREQUENCY_TAG_NAME = "frequency";
    private static final int MIN_FREQUENCY = VMRunner.TICKS_PER_SECOND;

    // --------------------------------------------------------------------- //

    private final ArchitectureType architectureType;
    private final IntSupplier defaultFrequency;

    // --------------------------------------------------------------------- //

    public CpuItem(final Properties properties, final ArchitectureType architectureType, final IntSupplier defaultFrequency) {
        super(properties);
        this.architectureType = architectureType;
        this.defaultFrequency = defaultFrequency;
    }

    // --------------------------------------------------------------------- //

    public ArchitectureType getArchitectureType() {
        return architectureType;
    }

    public int getFrequency(final ItemStack stack) {
        return ItemStackUtils.getModDataTag(stack).getInt(FREQUENCY_TAG_NAME)
            .map(frequency -> Math.max(frequency, MIN_FREQUENCY))
            .orElseGet(defaultFrequency::getAsInt);
    }

    public ItemStack withFrequency(final ItemStack stack, final int frequency) {
        ItemStackUtils.modifyModDataTag(stack, tag -> tag.putInt(FREQUENCY_TAG_NAME, frequency));
        return stack;
    }

    public int getEnergyPerTick(final ItemStack stack) {
        final int energy = Config.cpuEnergyPerTick(architectureType);
        final double scale = (double) getFrequency(stack) / Config.cpuFrequency(architectureType);
        return Math.max(energy, (int) Math.round(energy * scale));
    }

    @Override
    public Component getName(final ItemStack stack) {
        return Component.literal("")
            .append(super.getName(stack))
            .append(" (")
            .append(TextFormatUtils.formatFrequency(getFrequency(stack)))
            .append(")");
    }

    @Environment(EnvType.CLIENT)
    @Override
    public void appendHoverText(final ItemStack stack, final TooltipContext context, final TooltipDisplay display, final Consumer<Component> tooltip, final TooltipFlag flag) {
        super.appendHoverText(stack, context, display, tooltip, flag);
        TooltipUtils.addEnergyConsumption(getEnergyPerTick(stack), tooltip);
    }
}
