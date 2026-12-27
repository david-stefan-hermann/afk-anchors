package afkanchors.statue;

import afkanchors.anchor.AfkAnchorBlock;
import afkanchors.anchor.AfkAnchorEntry;
import afkanchors.anchor.AnchorRegistry;
import afkanchors.mixin.MannequinAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.StringUtil;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.PropertyMap;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * An asleep statue: a mannequin with the statue's name and skin (the same profile the awake statue logs in with, so
 * both look alike), sitting on its anchor (it rides an empty item display, which is what makes it sit). It is no player, so it loads no chunks and spawns no mobs. Both entities are
 * saved with the chunk and carry the anchor's position in their tags; whenever they load, or the anchor changes, the
 * registry decides whether they stay ({@link #sync}).
 */
public final class Sleepers {
    public static final String TAG = "afkanchors.sleeper";
    private static final String AT = "afkanchors.at.";
    /** The seat's height above the anchor's top: a sitting player's legs rest on the block. */
    private static final double SEAT_Y = 1.0, SEAT_BACK = 0.2;
    /** Anchors whose sleeper waits for its skin to be looked up. */
    private static final Set<GlobalPos> coming = new HashSet<>();

    private Sleepers() {
    }

    /** The anchor a sleeper belongs to, from its tags; null for any other entity. */
    public static BlockPos anchorOf(Entity entity) {
        if (!entity.entityTags().contains(TAG)) return null;
        for (String tag : entity.entityTags()) {
            if (tag.startsWith(AT)) {
                try {
                    return BlockPos.of(Long.parseLong(tag.substring(AT.length())));
                } catch (NumberFormatException e) {
                    return null;
                }
            }
        }
        return null;
    }

    /**
     * Makes the world match the registry: one sitting mannequin while the anchor is asleep, none otherwise.
     * {@code renew} replaces a fitting one too (its name or skin changed). Does nothing while the anchor's entities
     * are not loaded; their loading calls this again.
     */
    public static void sync(MinecraftServer server, GlobalPos pos, boolean renew) {
        ServerLevel level = server.getLevel(pos.dimension());
        if (level == null || !level.areEntitiesLoaded(ChunkPos.pack(pos.pos()))) return;
        String at = AT + pos.pos().asLong();
        List<Entity> found = level.getEntities((Entity) null, new AABB(pos.pos()).inflate(2), e -> e.entityTags().contains(at));
        AfkAnchorEntry entry = AnchorRegistry.get(server).afkAnchor(pos);
        boolean wanted = entry != null && !entry.running && level.getBlockState(pos.pos()).getBlock() instanceof AfkAnchorBlock;
        if (wanted && !renew && found.size() == 2) {
            Entity seat = found.stream().filter(e -> e instanceof Display).findFirst().orElse(null);
            Entity sitter = found.stream().filter(e -> e instanceof Mannequin).findFirst().orElse(null);
            // a sitter without the statue's profile lost it while being saved (older versions gave it a name with spaces)
            if (seat != null && sitter instanceof Mannequin m && m.getVehicle() == seat && m.isAlive()
                    && StatueProfiles.isStatue(m.getProfile().partialProfile())) return;
        }
        for (Entity entity : found) {
            entity.ejectPassengers();
            entity.discard();
        }
        if (!wanted || !coming.add(pos)) return;
        String name = entry.name, skin = entry.skin;
        StatueProfiles.resolve(server, entry).whenCompleteAsync((profile, error) -> {
            coming.remove(pos);
            AfkAnchorEntry now = AnchorRegistry.get(server).afkAnchor(pos);
            if (now == null || now.running || !level.areEntitiesLoaded(ChunkPos.pack(pos.pos()))) return;
            if (!now.name.equals(name) || !now.skin.equals(skin)) {
                sync(server, pos, true); // renamed while the skin was looked up
                return;
            }
            if (!(level.getBlockState(pos.pos()).getBlock() instanceof AfkAnchorBlock)
                    || !level.getEntities((Entity) null, new AABB(pos.pos()).inflate(2), e -> e.entityTags().contains(at)).isEmpty()) return;
            spawn(level, now, at, error == null ? profile : StatueProfiles.profile(StatueProfiles.uuid(now), now.name, PropertyMap.EMPTY));
        }, server);
    }

    private static void spawn(ServerLevel level, AfkAnchorEntry entry, String at, GameProfile profile) {
        BlockPos pos = entry.pos.pos();
        BlockState state = level.getBlockState(pos);
        Direction facing = state.getValue(AfkAnchorBlock.FACING);
        float yaw = facing.toYRot();
        double x = pos.getX() + 0.5 - facing.getStepX() * SEAT_BACK, y = pos.getY() + SEAT_Y, z = pos.getZ() + 0.5 - facing.getStepZ() * SEAT_BACK;

        Display.ItemDisplay seat = new Display.ItemDisplay(EntityTypes.ITEM_DISPLAY, level);
        seat.snapTo(x, y, z, yaw, 0f);
        seat.addTag(TAG);
        seat.addTag(at);
        level.addFreshEntity(seat);

        Mannequin sitter = Mannequin.create(EntityTypes.MANNEQUIN, level);
        sitter.snapTo(x, y, z, yaw, 0f);
        sitter.setYHeadRot(yaw);
        sitter.setYBodyRot(yaw);
        sitter.setComponent(DataComponents.PROFILE, ResolvableProfile.createResolved(storable(profile)));
        sitter.setCustomName(Component.literal(entry.name));
        sitter.setCustomNameVisible(false); // shown while looked at, like the awake statue's
        ((MannequinAccessor) sitter).afkanchors$setHideDescription(true);
        ((MannequinAccessor) sitter).afkanchors$setImmovable(true);
        sitter.setPermanentlyInvulnerable(true);
        sitter.setSilent(true);
        sitter.addTag(TAG);
        sitter.addTag(at);
        level.addFreshEntity(sitter);
        sitter.startRiding(seat, true, false);
        seat.positionRider(sitter);
    }

    /**
     * The profile with a name the chunk can save: a stored profile must have a valid player name (16 characters, no
     * spaces), else the whole profile, skin included, is dropped when the chunk is written. The name tag shows the
     * mannequin's custom name, so the profile's name is never seen.
     */
    static GameProfile storable(GameProfile profile) {
        if (StringUtil.isValidPlayerName(profile.name())) return profile;
        StringBuilder name = new StringBuilder();
        profile.name().codePoints().limit(16).forEach(c -> name.appendCodePoint(c <= 32 || c >= 127 ? '_' : c));
        return new GameProfile(profile.id(), name.isEmpty() ? "Statue" : name.toString(), profile.properties());
    }

    /** Now and then: a sleeper someone took away comes back. */
    public static void checkAll(MinecraftServer server) {
        for (AfkAnchorEntry entry : List.copyOf(AnchorRegistry.get(server).afkAnchors())) {
            if (!entry.running) sync(server, entry.pos, false);
        }
    }
}
