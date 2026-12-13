/* SPDX-License-Identifier: MIT */

package li.cil.oc2.common.network.message;

import dev.architectury.networking.NetworkManager;
import li.cil.oc2.common.blockentity.TerminalBlockEntity;
import li.cil.oc2.common.network.MessageUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;

public abstract class TerminalScrollMessage extends AbstractMessage {
    protected BlockPos pos;
    protected long anchor;

    // --------------------------------------------------------------------- //

    protected TerminalScrollMessage(final TerminalBlockEntity terminal, final long anchor) {
        this.pos = terminal.getBlockPos();
        this.anchor = anchor;
    }

    protected TerminalScrollMessage(final RegistryFriendlyByteBuf buffer) {
        super(buffer);
    }

    // --------------------------------------------------------------------- //

    @Override
    public void fromBytes(final RegistryFriendlyByteBuf buffer) {
        pos = buffer.readBlockPos();
        anchor = buffer.readVarLong();
    }

    @Override
    public void toBytes(final RegistryFriendlyByteBuf buffer) {
        buffer.writeBlockPos(pos);
        buffer.writeVarLong(anchor);
    }

    // --------------------------------------------------------------------- //

    public static final class ToClient extends TerminalScrollMessage {
        public ToClient(final TerminalBlockEntity terminal, final long anchor) {
            super(terminal, anchor);
        }

        public ToClient(final RegistryFriendlyByteBuf buffer) {
            super(buffer);
        }

        @Override
        protected void handleMessage(final NetworkManager.PacketContext context) {
            MessageUtils.withClientBlockEntityAt(pos, TerminalBlockEntity.class,
                terminal -> terminal.getTerminal().setScrollAnchor(anchor));
        }
    }

    public static final class ToServer extends TerminalScrollMessage {
        public ToServer(final TerminalBlockEntity terminal, final long anchor) {
            super(terminal, anchor);
        }

        public ToServer(final RegistryFriendlyByteBuf buffer) {
            super(buffer);
        }

        @Override
        protected void handleMessage(final NetworkManager.PacketContext context) {
            MessageUtils.withNearbyServerBlockEntityForInteraction(context, pos, TerminalBlockEntity.class,
                (player, terminal) -> terminal.setTerminalScrollAnchor(player, anchor));
        }
    }
}
