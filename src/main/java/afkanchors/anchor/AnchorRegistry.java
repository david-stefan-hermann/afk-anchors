package afkanchors.anchor;

import afkanchors.AFKAnchors;
import afkanchors.chunk.ChunkTickets;
import afkanchors.statue.Sleepers;
import afkanchors.statue.StatueManager;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Every anchor on the server, kept with the world: the one truth. The blocks only carry their owner; the chunk
 * tickets ({@link ChunkTickets}) and the statues ({@link StatueManager}) follow what is written here. Everything
 * that changes an anchor goes through this class, so tickets and statues stay in step and the file stays dirty.
 */
public final class AnchorRegistry extends SavedData {
    private record Stored(List<ChunkAnchorEntry> chunk, List<AfkAnchorEntry> afk) {
        static final Codec<Stored> CODEC = RecordCodecBuilder.create(i -> i.group(
                ChunkAnchorEntry.CODEC.listOf().fieldOf("chunk").forGetter(Stored::chunk),
                AfkAnchorEntry.CODEC.listOf().fieldOf("afk").forGetter(Stored::afk)
        ).apply(i, Stored::new));
    }

    private static final Codec<AnchorRegistry> CODEC = Stored.CODEC.xmap(AnchorRegistry::new,
            r -> new Stored(new ArrayList<>(r.chunkAnchors.values()), new ArrayList<>(r.afkAnchors.values())));
    public static final SavedDataType<AnchorRegistry> TYPE = new SavedDataType<>(AFKAnchors.id("anchors"),
            AnchorRegistry::new, CODEC, null);

    private final Map<GlobalPos, ChunkAnchorEntry> chunkAnchors = new LinkedHashMap<>();
    private final Map<GlobalPos, AfkAnchorEntry> afkAnchors = new LinkedHashMap<>();
    /** The anchors standing in each chunk, for the check when a chunk loads. */
    private final Map<ResourceKey<Level>, Map<Long, Set<GlobalPos>>> byChunk = new HashMap<>();

    public AnchorRegistry() {
    }

    private AnchorRegistry(Stored stored) {
        stored.chunk.forEach(e -> {
            chunkAnchors.put(e.pos(), e);
            index(e.pos());
        });
        stored.afk.forEach(e -> {
            afkAnchors.put(e.pos, e);
            index(e.pos);
        });
    }

    public static AnchorRegistry get(MinecraftServer server) {
        return server.getDataStorage().computeIfAbsent(TYPE);
    }

    // ---- chunk anchors ---------------------------------------------------------------------------------------------

    public ChunkAnchorEntry chunkAnchor(GlobalPos pos) {
        return chunkAnchors.get(pos);
    }

    public Collection<ChunkAnchorEntry> chunkAnchors() {
        return Collections.unmodifiableCollection(chunkAnchors.values());
    }

    public List<ChunkAnchorEntry> chunkAnchorsIn(ResourceKey<Level> dimension) {
        List<ChunkAnchorEntry> out = new ArrayList<>();
        for (ChunkAnchorEntry e : chunkAnchors.values()) if (e.pos().dimension() == dimension) out.add(e);
        return out;
    }

    /** A new anchor; one already registered at that position is left as it is. */
    public void addChunkAnchor(MinecraftServer server, ChunkAnchorEntry entry) {
        if (chunkAnchors.containsKey(entry.pos())) return;
        chunkAnchors.put(entry.pos(), entry);
        index(entry.pos());
        setDirty();
        ServerLevel level = server.getLevel(entry.pos().dimension());
        if (level != null) entry.enabled().forEach(chunk -> ChunkTickets.add(level, chunk, entry.pos()));
    }

    public void removeChunkAnchor(MinecraftServer server, GlobalPos pos) {
        ChunkAnchorEntry entry = chunkAnchors.remove(pos);
        if (entry == null) return;
        unindex(pos);
        setDirty();
        ServerLevel level = server.getLevel(pos.dimension());
        if (level != null) entry.enabled().forEach(chunk -> ChunkTickets.remove(level, chunk, pos));
    }

    /** Loads or unloads one chunk of an anchor's square; false when the chunk is out of its reach or nothing changed. */
    public boolean setChunk(MinecraftServer server, GlobalPos pos, ChunkPos chunk, boolean on) {
        ChunkAnchorEntry entry = chunkAnchors.get(pos);
        if (entry == null || !entry.inRange(chunk)) return false;
        boolean changed = on ? entry.enabled().add(chunk.pack()) : entry.enabled().remove(chunk.pack());
        if (!changed) return false;
        setDirty();
        ServerLevel level = server.getLevel(pos.dimension());
        if (level != null) {
            if (on) ChunkTickets.add(level, chunk.pack(), pos);
            else ChunkTickets.remove(level, chunk.pack(), pos);
        }
        return true;
    }

    /** Chunks of this anchor's square that other anchors keep loaded, for the map's grey outlines. */
    public List<Long> othersLoading(ChunkAnchorEntry entry) {
        List<Long> out = new ArrayList<>();
        for (ChunkPos chunk : entry.range()) {
            Set<GlobalPos> holders = ChunkTickets.holders(entry.pos().dimension(), chunk.pack());
            for (GlobalPos holder : holders) {
                if (!holder.equals(entry.pos())) {
                    out.add(chunk.pack());
                    break;
                }
            }
        }
        return out;
    }

    // ---- AFK anchors -----------------------------------------------------------------------------------------------

    public AfkAnchorEntry afkAnchor(GlobalPos pos) {
        return afkAnchors.get(pos);
    }

    public Collection<AfkAnchorEntry> afkAnchors() {
        return Collections.unmodifiableCollection(afkAnchors.values());
    }

    public void addAfkAnchor(MinecraftServer server, AfkAnchorEntry entry) {
        if (afkAnchors.containsKey(entry.pos)) return;
        afkAnchors.put(entry.pos, entry);
        index(entry.pos);
        setDirty();
        if (entry.running) StatueManager.spawn(server, entry);
        shown(server, entry.pos, false);
    }

    public void removeAfkAnchor(MinecraftServer server, GlobalPos pos) {
        AfkAnchorEntry entry = afkAnchors.remove(pos);
        if (entry == null) return;
        unindex(pos);
        setDirty();
        StatueManager.remove(server, pos);
        Sleepers.sync(server, pos, false);
    }

    /** The statue's name tag and skin (a player's name, empty for the owner's); an awake statue logs in anew. */
    public void setAfkLook(MinecraftServer server, GlobalPos pos, String name, String skin) {
        AfkAnchorEntry entry = afkAnchors.get(pos);
        if (entry == null) return;
        String newName = AfkAnchorEntry.cleanName(name), newSkin = AfkAnchorEntry.cleanSkin(skin);
        if (newName.equals(entry.name) && newSkin.equals(entry.skin)) return;
        entry.name = newName;
        entry.skin = newSkin;
        setDirty();
        if (entry.running) {
            StatueManager.remove(server, pos);
            StatueManager.spawn(server, entry);
        }
        shown(server, pos, true);
    }

    /** The statue's active time; a running statue starts its count anew. */
    public void setAfkDuration(GlobalPos pos, long durationTicks) {
        AfkAnchorEntry entry = afkAnchors.get(pos);
        if (entry == null) return;
        entry.durationTicks = durationTicks;
        if (entry.running) entry.remainingTicks = durationTicks;
        setDirty();
    }

    /** Wakes the statue for the anchor's full active time. */
    public void startAfk(MinecraftServer server, GlobalPos pos) {
        AfkAnchorEntry entry = afkAnchors.get(pos);
        if (entry == null) return;
        entry.running = true;
        entry.remainingTicks = entry.durationTicks;
        setDirty();
        StatueManager.spawn(server, entry);
        shown(server, pos, false);
    }

    /** Sends the statue to sleep; {@code remaining} is what the anchor shows afterwards. */
    public void stopAfk(MinecraftServer server, GlobalPos pos, long remaining) {
        AfkAnchorEntry entry = afkAnchors.get(pos);
        if (entry == null) return;
        entry.running = false;
        entry.remainingTicks = remaining;
        setDirty();
        StatueManager.remove(server, pos);
        shown(server, pos, false);
    }

    /** What the world shows of an AFK Anchor: its glinting face while awake, its statue sitting on it while asleep. */
    /** The statue's skin arrived late (its first lookup failed): the statue, awake or asleep, puts it on. */
    public void refreshLook(MinecraftServer server, GlobalPos pos) {
        AfkAnchorEntry entry = afkAnchors.get(pos);
        if (entry == null) return;
        if (entry.running) {
            StatueManager.remove(server, pos);
            StatueManager.spawn(server, entry);
        }
        shown(server, pos, true);
    }

    private void shown(MinecraftServer server, GlobalPos pos, boolean renew) {
        AfkAnchorEntry entry = afkAnchors.get(pos);
        AfkAnchorBlock.showAwake(server, pos, entry != null && entry.running);
        Sleepers.sync(server, pos, renew);
    }

    // ---- both ------------------------------------------------------------------------------------------------------

    public int count(AnchorKind kind, UUID owner) {
        int n = 0;
        if (kind == AnchorKind.CHUNK) {
            for (ChunkAnchorEntry e : chunkAnchors.values()) if (e.owner().equals(owner)) n++;
        } else {
            for (AfkAnchorEntry e : afkAnchors.values()) if (e.owner.equals(owner)) n++;
        }
        return n;
    }

    public boolean isEmpty() {
        return chunkAnchors.isEmpty() && afkAnchors.isEmpty();
    }

    /**
     * A chunk has just loaded: anchors registered in it whose block is gone (removed while the mod was absent, or
     * by something that skipped the block entity) are dropped, with their tickets and statues.
     */
    public void validateChunk(ServerLevel level, LevelChunk chunk) {
        Map<Long, Set<GlobalPos>> index = byChunk.get(level.dimension());
        if (index == null) return;
        Set<GlobalPos> here = index.get(chunk.getPos().pack());
        if (here == null) return;
        for (GlobalPos pos : new ArrayList<>(here)) {
            if (chunkAnchors.containsKey(pos) && !(chunk.getBlockState(pos.pos()).getBlock() instanceof ChunkAnchorBlock)) {
                AFKAnchors.LOGGER.info("Chunk Anchor at {} is gone, forgetting it", pos);
                removeChunkAnchor(level.getServer(), pos);
            }
            if (afkAnchors.containsKey(pos) && !(chunk.getBlockState(pos.pos()).getBlock() instanceof AfkAnchorBlock)) {
                AFKAnchors.LOGGER.info("AFK Anchor at {} is gone, forgetting it", pos);
                removeAfkAnchor(level.getServer(), pos);
            } else if (afkAnchors.containsKey(pos)) {
                // the statue may have fallen asleep while nobody was near
                MinecraftServer server = level.getServer();
                afkanchors.AnchorEvents.nextTick(() -> {
                    AfkAnchorEntry entry = afkAnchors.get(pos);
                    if (entry != null) AfkAnchorBlock.showAwake(server, pos, entry.running);
                });
            }
        }
    }

    private void index(GlobalPos pos) {
        byChunk.computeIfAbsent(pos.dimension(), d -> new HashMap<>())
                .computeIfAbsent(ChunkPos.pack(pos.pos()), c -> new HashSet<>()).add(pos);
    }

    private void unindex(GlobalPos pos) {
        Map<Long, Set<GlobalPos>> index = byChunk.get(pos.dimension());
        if (index == null) return;
        Set<GlobalPos> here = index.get(ChunkPos.pack(pos.pos()));
        if (here != null && here.remove(pos) && here.isEmpty()) index.remove(ChunkPos.pack(pos.pos()));
    }
}
