package afkanchors.statue;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import org.jspecify.annotations.Nullable;

/**
 * A statue: a player logged in without a client, standing on its AFK Anchor. To the game it is a player like any
 * other (mobs spawn and despawn around it, it has its own mob cap, chunks load around it), but it is invulnerable
 * and so not a target for monsters, it does not move, push or get pushed, and it is not listed in the tab list.
 */
public class AfkStatuePlayer extends ServerPlayer {
    public final GlobalPos anchor;

    public AfkStatuePlayer(MinecraftServer server, ServerLevel level, GameProfile profile, ClientInformation info, GlobalPos anchor) {
        super(server, level, profile, info);
        this.anchor = anchor;
    }

    /** Only something that kills through invulnerability (/kill, the void) gets here: the statue goes to sleep. */
    @Override
    public void die(DamageSource cause) {
        setHealth(getMaxHealth());
        StatueManager.onDied(this);
    }

    /** Nothing ticks a statue, so a fire (lightning, a burning arrow) would never go out: it does not catch any. */
    @Override
    public void setRemainingFireTicks(int remainingTicks) {
        super.setRemainingFireTicks(Math.min(remainingTicks, 0));
    }

    @Override
    public boolean canFreeze() {
        return false;
    }

    /** Nor would a potion's or a beacon's effect ever run out. */
    @Override
    public boolean addEffect(MobEffectInstance effect, @Nullable Entity source) {
        return false;
    }

    @Override
    public void forceAddEffect(MobEffectInstance effect, @Nullable Entity source) {
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean isPushedByFluid() {
        return false;
    }

    @Override
    public boolean allowsListing() {
        return false;
    }

    @Override
    public String getIpAddress() {
        return "127.0.0.1";
    }
}
