/* SPDX-License-Identifier: MIT */

package li.cil.oc2.common.network.message;

import dev.architectury.networking.NetworkManager;
import li.cil.oc2.common.entity.Robot;
import li.cil.oc2.common.network.MessageUtils;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

public abstract class RobotTerminalScrollMessage extends AbstractMessage {
    protected int entityId;
    protected long anchor;

    // --------------------------------------------------------------------- //

    protected RobotTerminalScrollMessage(final Robot robot, final long anchor) {
        this.entityId = robot.getId();
        this.anchor = anchor;
    }

    protected RobotTerminalScrollMessage(final RegistryFriendlyByteBuf buffer) {
        super(buffer);
    }

    // --------------------------------------------------------------------- //

    @Override
    public void fromBytes(final RegistryFriendlyByteBuf buffer) {
        entityId = buffer.readVarInt();
        anchor = buffer.readVarLong();
    }

    @Override
    public void toBytes(final RegistryFriendlyByteBuf buffer) {
        buffer.writeVarInt(entityId);
        buffer.writeVarLong(anchor);
    }

    // --------------------------------------------------------------------- //

    public static final class ToClient extends RobotTerminalScrollMessage {
        public ToClient(final Robot robot, final long anchor) {
            super(robot, anchor);
        }

        public ToClient(final RegistryFriendlyByteBuf buffer) {
            super(buffer);
        }

        @Override
        protected void handleMessage(final NetworkManager.PacketContext context) {
            MessageUtils.withClientEntity(entityId, Robot.class,
                robot -> robot.getTerminal().setScrollAnchor(anchor));
        }
    }

    public static final class ToServer extends RobotTerminalScrollMessage {
        public ToServer(final Robot robot, final long anchor) {
            super(robot, anchor);
        }

        public ToServer(final RegistryFriendlyByteBuf buffer) {
            super(buffer);
        }

        @Override
        protected void handleMessage(final NetworkManager.PacketContext context) {
            MessageUtils.withNearbyServerEntity(context, entityId, Robot.class,
                robot -> robot.setTerminalScrollAnchor((ServerPlayer) context.getPlayer(), anchor));
        }
    }
}
