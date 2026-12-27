package afkanchors.mixin;

import afkanchors.statue.AfkStatuePlayer;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Vanilla lists every player in the tab list. A statue's entry says "not listed": clients still learn of it (they need
 * that to show its skin) but leave it out of the list.
 */
@Mixin(ClientboundPlayerInfoUpdatePacket.Entry.class)
public abstract class PlayerInfoEntryMixin {
    @Shadow
    @Final
    @Mutable
    private boolean listed;

    @Inject(method = "<init>(Lnet/minecraft/server/level/ServerPlayer;)V", at = @At("RETURN"))
    private void afkanchors$unlistStatues(ServerPlayer player, CallbackInfo ci) {
        if (player instanceof AfkStatuePlayer) listed = false;
    }
}
