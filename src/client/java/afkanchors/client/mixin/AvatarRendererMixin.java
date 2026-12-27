package afkanchors.client.mixin;

import afkanchors.statue.StatueProfiles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A statue's name tag shows only while the crosshair is on it, like a named mob's; players show theirs always. */
@Mixin(AvatarRenderer.class)
public abstract class AvatarRendererMixin {
    @Inject(method = "shouldShowName(Lnet/minecraft/world/entity/Avatar;D)Z", at = @At("RETURN"), cancellable = true)
    private void afkanchors$statueNameWhenLookedAt(Avatar entity, double distance, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && entity instanceof Player player && StatueProfiles.isStatue(player.getGameProfile())
                && Minecraft.getInstance().crosshairPickEntity != entity) {
            cir.setReturnValue(false);
        }
    }
}
