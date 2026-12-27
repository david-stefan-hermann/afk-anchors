package afkanchors.mixin;

import afkanchors.statue.AfkStatuePlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** A statue falling asleep says nothing in the chat. */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class GamePacketListenerMixin {
    @Shadow
    public ServerPlayer player;

    @Redirect(method = "removePlayerFromWorld", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/players/PlayerList;broadcastSystemMessage(Lnet/minecraft/network/chat/Component;Z)V"))
    private void afkanchors$quietLeave(PlayerList list, Component message, boolean overlay) {
        if (!(player instanceof AfkStatuePlayer)) list.broadcastSystemMessage(message, overlay);
    }
}
