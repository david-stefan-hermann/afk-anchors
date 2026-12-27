package afkanchors.chunk;

import afkanchors.AFKAnchors;
import afkanchors.anchor.AnchorRegistry;
import afkanchors.anchor.ChunkAnchorEntry;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * The chunk tickets behind the Chunk Anchors. A ticket of {@link #TYPE} loads and simulates a chunk and keeps its
 * dimension ticking, exactly what vanilla's {@code /forceload} does, minus the persistence: tickets are set again
 * from the registry when the server starts, so none can outlive its anchor. Vanilla spawns mobs only around
 * players, so these chunks tick (block entities, redstone, crops, snow) but never spawn anything.
 * <p>
 * Several anchors may load the same chunk: the ticket stays while any of them does.
 */
public final class ChunkTickets {
    public static final TicketType TYPE = new TicketType(TicketType.NO_TIMEOUT,
            TicketType.FLAG_LOADING | TicketType.FLAG_SIMULATION | TicketType.FLAG_KEEP_DIMENSION_ACTIVE);
    /** Ticket level 33 minus this: the chunk itself ticks entities (31), its neighbours tick blocks, the ring beyond is loaded. */
    public static final int RADIUS = 2;

    private static final Map<ResourceKey<Level>, Map<Long, Set<GlobalPos>>> holders = new HashMap<>();

    private ChunkTickets() {
    }

    public static void register() {
        Registry.register(BuiltInRegistries.TICKET_TYPE, AFKAnchors.id("anchor"), TYPE);
    }

    /** Server start: every level's tickets from the registry. */
    public static void applyAll(MinecraftServer server) {
        holders.clear();
        for (ServerLevel level : server.getAllLevels()) applyLevel(server, level);
    }

    /** A level that has just come up: its tickets from the registry. */
    public static void applyLevel(MinecraftServer server, ServerLevel level) {
        holders.remove(level.dimension());
        int chunks = 0;
        for (ChunkAnchorEntry entry : AnchorRegistry.get(server).chunkAnchorsIn(level.dimension())) {
            for (long chunk : entry.enabled()) {
                add(level, chunk, entry.pos());
                chunks++;
            }
        }
        if (chunks > 0) AFKAnchors.LOGGER.info("{}: {} chunk(s) held by Chunk Anchors", level.dimension().identifier(), chunks);
    }

    /** A level goes down with its tickets. */
    public static void forget(ServerLevel level) {
        holders.remove(level.dimension());
    }

    public static void add(ServerLevel level, long chunk, GlobalPos anchor) {
        Set<GlobalPos> set = holders.computeIfAbsent(level.dimension(), d -> new HashMap<>()).computeIfAbsent(chunk, c -> new HashSet<>());
        if (set.add(anchor) && set.size() == 1) {
            level.getChunkSource().addTicketWithRadius(TYPE, ChunkPos.unpack(chunk), RADIUS);
        }
    }

    public static void remove(ServerLevel level, long chunk, GlobalPos anchor) {
        Map<Long, Set<GlobalPos>> index = holders.get(level.dimension());
        if (index == null) return;
        Set<GlobalPos> set = index.get(chunk);
        if (set == null || !set.remove(anchor)) return;
        if (set.isEmpty()) {
            index.remove(chunk);
            level.getChunkSource().removeTicketWithRadius(TYPE, ChunkPos.unpack(chunk), RADIUS);
        }
    }

    /** The anchors keeping a chunk loaded. */
    public static Set<GlobalPos> holders(ResourceKey<Level> dimension, long chunk) {
        Map<Long, Set<GlobalPos>> index = holders.get(dimension);
        if (index == null) return Set.of();
        Set<GlobalPos> set = index.get(chunk);
        return set == null ? Set.of() : set;
    }

    public static boolean held(ResourceKey<Level> dimension, long chunk) {
        return !holders(dimension, chunk).isEmpty();
    }

    /** How many chunks all anchors of a level hold between them. */
    public static int count(ResourceKey<Level> dimension) {
        Map<Long, Set<GlobalPos>> index = holders.get(dimension);
        return index == null ? 0 : index.size();
    }
}
