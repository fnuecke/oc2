/* SPDX-License-Identifier: MIT */

package li.cil.oc2.common.util;

import li.cil.oc2.common.serialization.NBTSerialization;
import li.cil.oc2.common.vm.device.Terminal;
import net.minecraft.nbt.CompoundTag;

import java.nio.ByteBuffer;
import java.util.function.Consumer;

public final class TerminalUtils {
    // This can get quite big, so we don't want it in e.g. chunk data update packets.
    public static final String SCROLLBACK_TAG_NAME = "terminal_scrollback";

    private static final ByteBuffer TERMINAL_RESET_SEQUENCE = ByteBuffer.wrap(new byte[]{
        // Make sure we're in normal mode.
        'J',
        // Reset.
        '\033', 'c',
    });

    // --------------------------------------------------------------------- //

    public static void resetTerminal(final Terminal terminal, final Consumer<ByteBuffer> packetSender) {
        TERMINAL_RESET_SEQUENCE.clear();
        terminal.putOutput(TERMINAL_RESET_SEQUENCE);

        TERMINAL_RESET_SEQUENCE.flip();
        packetSender.accept(TERMINAL_RESET_SEQUENCE);
    }

    public static void saveScrollback(final Terminal terminal, final CompoundTag tag) {
        tag.put(SCROLLBACK_TAG_NAME, NBTSerialization.serialize(terminal.getScrollback()));
    }

    public static void loadScrollback(final Terminal terminal, final CompoundTag tag) {
        if (tag.contains(SCROLLBACK_TAG_NAME)) {
            terminal.setScrollback(NBTSerialization.deserialize(tag.getCompound(SCROLLBACK_TAG_NAME), Terminal.Scrollback.class));
        }
    }
}
