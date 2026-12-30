package afkanchors.statue;

import afkanchors.AFKAnchors;
import afkanchors.Config;
import afkanchors.anchor.AfkAnchorBlock;
import afkanchors.anchor.AfkAnchorEntry;
import afkanchors.anchor.AnchorRegistry;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundEntityPositionSyncPacket;
import net.minecraft.network.protocol.game.ClientboundRotateHeadPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ClientDebugInfo;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.player.ChatVisiblity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The statues: one player logged in without a client for each awake AFK Anchor, standing on it. They come up when
 * the server has started (or an anchor is placed or woken), go when the server stops (and come back on the next
 * start), and fall asleep when their time runs out. The time counts in server ticks while the statue stands.
 */
public final class StatueManager {
    private static final Map<GlobalPos, AfkStatuePlayer> statues = new HashMap<>();
    private static final Set<GlobalPos> coming = new HashSet<>();
    private static final Set<UUID> ids = new HashSet<>();
    private static int ticks;

    private StatueManager() {
    }

    public static AfkStatuePlayer statue(GlobalPos anchor) {
        return statues.get(anchor);
    }

    public static boolean isStatue(UUID player) {
        return ids.contains(player);
    }

    public static boolean isStatue(ServerPlayer player) {
        return player instanceof AfkStatuePlayer;
    }

    public static int count() {
        return statues.size();
    }

    /** Server start: a statue for every anchor that was awake. */
    public static void spawnAll(MinecraftServer server) {
        for (AfkAnchorEntry entry : AnchorRegistry.get(server).afkAnchors()) {
            if (entry.running) spawn(server, entry);
        }
    }

    /** Logs a statue in for this anchor; its skin may take a moment to look up, the rest happens on the server thread. */
    public static void spawn(MinecraftServer server, AfkAnchorEntry entry) {
        if (statues.containsKey(entry.pos) || !coming.add(entry.pos)) return;
        StatueProfiles.resolve(server, entry).whenCompleteAsync((profile, error) -> {
            coming.remove(entry.pos);
            if (error != null) {
                AFKAnchors.LOGGER.warn("No statue for {}: {}", entry.pos, error.toString());
                return;
            }
            AfkAnchorEntry now = AnchorRegistry.get(server).afkAnchor(entry.pos);
            if (now == null || !now.running || statues.containsKey(entry.pos)) return;
            login(server, now, profile);
        }, server);
    }

    private static void login(MinecraftServer server, AfkAnchorEntry entry, GameProfile profile) {
        ServerLevel level = server.getLevel(entry.pos.dimension());
        if (level == null) {
            AFKAnchors.LOGGER.warn("No statue for {}: its dimension is not loaded", entry.pos);
            return;
        }
        if (server.getPlayerList().getPlayer(profile.id()) != null) return;
        int view = Config.get().statueViewDistance() < 0 ? server.getPlayerList().getViewDistance() : Config.get().statueViewDistance();
        ClientInformation info = new ClientInformation("en_us", view, ChatVisiblity.HIDDEN, false, 0x7f, HumanoidArm.RIGHT,
                false, false, ParticleStatus.MINIMAL);
        AfkStatuePlayer statue = new AfkStatuePlayer(server, level, profile, info, entry.pos);
        double x = entry.pos.pos().getX() + 0.5, y = entry.pos.pos().getY() + 1, z = entry.pos.pos().getZ() + 0.5;
        float yaw = facing(level, entry);
        statue.snapTo(x, y, z, yaw, 0f);
        ids.add(profile.id());
        statues.put(entry.pos, statue);
        server.getPlayerList().placeNewPlayer(new StatueConnection(), statue, new CommonListenerCookie(profile, 0, info, false, new ClientDebugInfo()));
        statue.teleportTo(level, x, y, z, Set.<Relative>of(), yaw, 0f, false);
        statue.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        statue.getAbilities().invulnerable = true;
        statue.onUpdateAbilities();
        statue.setHealth(statue.getMaxHealth());
        statue.setYHeadRot(yaw);
        statue.setYBodyRot(yaw);
        server.getPlayerList().broadcastAll(new ClientboundRotateHeadPacket(statue, (byte) (yaw * 256 / 360)), level.dimension());
        server.getPlayerList().broadcastAll(ClientboundEntityPositionSyncPacket.of(statue), level.dimension());
        AFKAnchors.LOGGER.info("Statue {} awake at {} (skin: {})", profile.name(), entry.pos, profile.properties().containsKey("textures"));
    }

    /** The statue looks the way its anchor faces. */
    private static float facing(ServerLevel level, AfkAnchorEntry entry) {
        BlockState state = level.getBlockState(entry.pos.pos());
        Direction direction = state.getBlock() instanceof AfkAnchorBlock ? state.getValue(AfkAnchorBlock.FACING) : Direction.SOUTH;
        return direction.toYRot();
    }

    public static void remove(MinecraftServer server, GlobalPos anchor) {
        coming.remove(anchor);
        AfkStatuePlayer statue = statues.remove(anchor);
        if (statue == null) return;
        statue.connection.onDisconnect(new DisconnectionDetails(Component.literal("Statue asleep")));
        ids.remove(statue.getUUID());
        AFKAnchors.LOGGER.info("Statue {} asleep at {}", statue.getGameProfile().name(), anchor);
    }

    /** Server stop: every statue leaves; their anchors stay awake and bring them back on the next start. */
    public static void removeAll(MinecraftServer server) {
        for (GlobalPos anchor : new ArrayList<>(statues.keySet())) remove(server, anchor);
        coming.clear();
    }

    /** Killed through its invulnerability: it falls asleep, the next tick. */
    static void onDied(AfkStatuePlayer statue) {
        MinecraftServer server = statue.level().getServer();
        server.execute(() -> {
            AnchorRegistry registry = AnchorRegistry.get(server);
            AfkAnchorEntry entry = registry.afkAnchor(statue.anchor);
            if (entry != null) registry.stopAfk(server, statue.anchor, entry.durationTicks);
            else remove(server, statue.anchor);
        });
    }

    /** Every tick: the clocks of the awake statues run down. */
    public static void tick(MinecraftServer server) {
        if (statues.isEmpty()) return;
        AnchorRegistry registry = AnchorRegistry.get(server);
        boolean save = ++ticks % 100 == 0;
        List<AfkAnchorEntry> expired = new ArrayList<>();
        for (GlobalPos anchor : statues.keySet()) {
            AfkAnchorEntry entry = registry.afkAnchor(anchor);
            if (entry == null || !entry.running || entry.infinite()) continue;
            entry.remainingTicks--;
            if (entry.remainingTicks <= 0) expired.add(entry);
        }
        if (save) registry.setDirty();
        for (AfkAnchorEntry entry : expired) {
            registry.stopAfk(server, entry.pos, entry.durationTicks);
            ServerPlayer owner = server.getPlayerList().getPlayer(entry.owner);
            if (owner != null) {
                owner.sendSystemMessage(Component.translatable("message.afkanchors.afk.expired",
                        entry.pos.pos().toShortString(), entry.pos.dimension().identifier().getPath()));
            }
        }
    }

    /** For the sleep count: the players without the statues. */
    public static List<ServerPlayer> withoutStatues(List<ServerPlayer> players) {
        boolean any = false;
        for (ServerPlayer player : players) {
            if (player instanceof AfkStatuePlayer) {
                any = true;
                break;
            }
        }
        if (!any) return players;
        List<ServerPlayer> out = new ArrayList<>(players.size());
        for (ServerPlayer player : players) if (!(player instanceof AfkStatuePlayer)) out.add(player);
        return out;
    }
}
