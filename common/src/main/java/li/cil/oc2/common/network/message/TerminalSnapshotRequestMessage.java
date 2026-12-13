/* SPDX-License-Identifier: MIT */

package li.cil.oc2.common.network.message;

import dev.architectury.networking.NetworkManager;
import li.cil.oc2.common.blockentity.ComputerBlockEntity;
import li.cil.oc2.common.blockentity.TerminalBlockEntity;
import li.cil.oc2.common.util.LevelUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class TerminalSnapshotRequestMessage extends AbstractMessage {
    private BlockPos pos;

    // --------------------------------------------------------------------- //

    public TerminalSnapshotRequestMessage(final BlockEntity blockEntity) {
        this.pos = blockEntity.getBlockPos();
    }

    public TerminalSnapshotRequestMessage(final RegistryFriendlyByteBuf buffer) {
        super(buffer);
    }

    // --------------------------------------------------------------------- //

    @Override
    public void fromBytes(final RegistryFriendlyByteBuf buffer) {
        pos = buffer.readBlockPos();
    }

    @Override
    public void toBytes(final RegistryFriendlyByteBuf buffer) {
        buffer.writeBlockPos(pos);
    }

    // --------------------------------------------------------------------- //

    @Override
    protected void handleMessage(final NetworkManager.PacketContext context) {
        if (!(context.getPlayer() instanceof final ServerPlayer player)) {
            return;
        }

        final BlockEntity blockEntity = LevelUtils.getBlockEntityIfChunkExists(player.serverLevel(), pos);
        if (blockEntity instanceof final ComputerBlockEntity computer) {
            computer.handleTerminalSnapshotRequest(player);
        } else if (blockEntity instanceof final TerminalBlockEntity terminal) {
            terminal.handleTerminalSnapshotRequest(player);
        }
    }
}
