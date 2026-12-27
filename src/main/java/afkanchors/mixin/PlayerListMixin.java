package afkanchors.mixin;

import afkanchors.statue.AfkStatuePlayer;
import afkanchors.statue.StatueConnectionHandler;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.players.NameAndId;
import net.minecraft.server.players.PlayerList;
import net.minecraft.server.players.UserNameToIdResolver;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Statues join the player list with a connection handler of their own, say nothing on joining, and leave no player
 * file and no user cache entry behind (a statue named like a player must not answer for that name). The handler swap is Carpet's (gnembon, MIT).
 */
@Mixin(PlayerList.class)
public abstract class PlayerListMixin {
    @Shadow
    @Final
    private MinecraftServer server;

    @Redirect(method = "placeNewPlayer", at = @At(value = "NEW", target = "(Lnet/minecraft/server/MinecraftServer;Lnet/minecraft/network/Connection;Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/server/network/CommonListenerCookie;)Lnet/minecraft/server/network/ServerGamePacketListenerImpl;"))
    private ServerGamePacketListenerImpl afkanchors$statueHandler(MinecraftServer server, Connection connection, ServerPlayer player, CommonListenerCookie cookie) {
        if (player instanceof AfkStatuePlayer) return new StatueConnectionHandler(server, connection, player, cookie);
        return new ServerGamePacketListenerImpl(server, connection, player, cookie);
    }

    @Redirect(method = "placeNewPlayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/players/PlayerList;broadcastSystemMessage(Lnet/minecraft/network/chat/Component;Z)V"))
    private void afkanchors$quietJoin(PlayerList list, Component message, boolean overlay, Connection connection, ServerPlayer player, CommonListenerCookie cookie) {
        if (!(player instanceof AfkStatuePlayer)) list.broadcastSystemMessage(message, overlay);
    }

    @Redirect(method = "placeNewPlayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/players/UserNameToIdResolver;add(Lnet/minecraft/server/players/NameAndId;)V"))
    private void afkanchors$noStatueCacheEntry(UserNameToIdResolver cache, NameAndId nameAndId, Connection connection, ServerPlayer player, CommonListenerCookie cookie) {
        if (!(player instanceof AfkStatuePlayer)) cache.add(nameAndId);
    }

    @Inject(method = "save", at = @At("HEAD"), cancellable = true)
    private void afkanchors$noStatueFile(ServerPlayer player, CallbackInfo ci) {
        if (player instanceof AfkStatuePlayer) ci.cancel();
    }
}
