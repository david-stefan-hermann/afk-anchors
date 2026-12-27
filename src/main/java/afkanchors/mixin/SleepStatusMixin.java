package afkanchors.mixin;

import afkanchors.statue.StatueManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.SleepStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.List;

/** Statues never sleep, so they do not count when the night is skipped. */
@Mixin(SleepStatus.class)
public abstract class SleepStatusMixin {
    @ModifyVariable(method = "update", at = @At("HEAD"), argsOnly = true)
    private List<ServerPlayer> afkanchors$withoutStatues(List<ServerPlayer> players) {
        return StatueManager.withoutStatues(players);
    }

    @ModifyVariable(method = "areEnoughDeepSleeping", at = @At("HEAD"), argsOnly = true)
    private List<ServerPlayer> afkanchors$deepWithoutStatues(List<ServerPlayer> players) {
        return StatueManager.withoutStatues(players);
    }
}
