package afkanchors.statue;

import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;

import java.util.Set;

/**
 * The game's side of a statue's connection. Nothing ticks it (it is not in the server's connection list), so the
 * statue never moves, never gets hungry and is never kicked for idling. Kicks are ignored: a statue leaves only when
 * its anchor says so ({@link StatueManager#remove}). After a teleport the chunk tracking follows at once, since no
 * client will report the new position. Adapted from Carpet's NetHandlerPlayServerFake (gnembon, MIT).
 */
public class StatueConnectionHandler extends ServerGamePacketListenerImpl {
    public StatueConnectionHandler(MinecraftServer server, Connection connection, ServerPlayer player, CommonListenerCookie cookie) {
        super(server, connection, player, cookie);
    }

    @Override
    public void disconnect(Component message) {
    }

    @Override
    public void teleport(PositionMoveRotation position, Set<Relative> relatives) {
        super.teleport(position, relatives);
        if (player.level().getPlayerByUUID(player.getUUID()) != null) {
            resetPosition();
            player.level().getChunkSource().move(player);
        }
    }
}
