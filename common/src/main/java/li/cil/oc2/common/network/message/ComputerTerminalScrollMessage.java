/* SPDX-License-Identifier: MIT */

package li.cil.oc2.common.network.message;

import dev.architectury.networking.NetworkManager;
import li.cil.oc2.common.blockentity.ComputerBlockEntity;
import li.cil.oc2.common.network.MessageUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;

public abstract class ComputerTerminalScrollMessage extends AbstractMessage {
    protected BlockPos pos;
    protected long anchor;

    // --------------------------------------------------------------------- //

    protected ComputerTerminalScrollMessage(final ComputerBlockEntity computer, final long anchor) {
        this.pos = computer.getBlockPos();
        this.anchor = anchor;
    }

    protected ComputerTerminalScrollMessage(final RegistryFriendlyByteBuf buffer) {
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

    public static final class ToClient extends ComputerTerminalScrollMessage {
        public ToClient(final ComputerBlockEntity computer, final long anchor) {
            super(computer, anchor);
        }

        public ToClient(final RegistryFriendlyByteBuf buffer) {
            super(buffer);
        }

        @Override
        protected void handleMessage(final NetworkManager.PacketContext context) {
            MessageUtils.withClientBlockEntityAt(pos, ComputerBlockEntity.class,
                computer -> computer.getTerminal().setScrollAnchor(anchor));
        }
    }

    public static final class ToServer extends ComputerTerminalScrollMessage {
        public ToServer(final ComputerBlockEntity computer, final long anchor) {
            super(computer, anchor);
        }

        public ToServer(final RegistryFriendlyByteBuf buffer) {
            super(buffer);
        }

        @Override
        protected void handleMessage(final NetworkManager.PacketContext context) {
            MessageUtils.withNearbyServerBlockEntityForInteraction(context, pos, ComputerBlockEntity.class,
                (player, computer) -> computer.setTerminalScrollAnchor(player, anchor));
        }
    }
}
