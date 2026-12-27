package afkanchors.anchor;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.world.level.ChunkPos;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * A Chunk Anchor as the registry knows it: where it stands, how far it reaches ({@code radius} chunks around its
 * own, so a square of {@code 2 * radius + 1}), who owns it, the name it was given in an anvil (empty for none) and
 * which chunks of that square it keeps loaded. The set is changed only through {@link AnchorRegistry}.
 */
public record ChunkAnchorEntry(GlobalPos pos, int radius, UUID owner, String ownerName, String name, LongSet enabled) {
    public static final int NAME_LENGTH = 32;
    public static final Codec<ChunkAnchorEntry> CODEC = RecordCodecBuilder.create(i -> i.group(
            GlobalPos.CODEC.fieldOf("pos").forGetter(ChunkAnchorEntry::pos),
            Codec.INT.fieldOf("radius").forGetter(ChunkAnchorEntry::radius),
            UUIDUtil.CODEC.fieldOf("owner").forGetter(ChunkAnchorEntry::owner),
            Codec.STRING.fieldOf("owner_name").forGetter(ChunkAnchorEntry::ownerName),
            Codec.STRING.optionalFieldOf("name", "").forGetter(ChunkAnchorEntry::name),
            Codec.LONG.listOf().fieldOf("chunks").forGetter(e -> (List<Long>) new LongArrayList(e.enabled))
    ).apply(i, (pos, radius, owner, ownerName, name, chunks) -> new ChunkAnchorEntry(pos, radius, owner, ownerName, name,
            new LongOpenHashSet(chunks))));

    /** A new anchor loads the chunk it stands in and nothing else. */
    public static ChunkAnchorEntry fresh(GlobalPos pos, int radius, UUID owner, String ownerName, String name) {
        LongSet enabled = new LongOpenHashSet();
        enabled.add(ChunkPos.pack(pos.pos()));
        return new ChunkAnchorEntry(pos, radius, owner, ownerName, name, enabled);
    }

    /** A name from an anvil: printable characters, at most {@link #NAME_LENGTH}; empty for none. */
    public static String cleanName(String name) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < name.length() && out.length() < NAME_LENGTH; i++) {
            char c = name.charAt(i);
            if (c >= ' ' && c != '\u00a7' && c != 127) out.append(c);
        }
        return out.toString().strip();
    }

    public ChunkPos centre() {
        return ChunkPos.containing(pos.pos());
    }

    /** Chunks per side of the square it reaches. */
    public int size() {
        return 2 * radius + 1;
    }

    public boolean inRange(ChunkPos chunk) {
        ChunkPos centre = centre();
        return Math.abs(chunk.x() - centre.x()) <= radius && Math.abs(chunk.z() - centre.z()) <= radius;
    }

    /** Every chunk of its square, row by row from the north-west corner. */
    public List<ChunkPos> range() {
        ChunkPos centre = centre();
        List<ChunkPos> chunks = new ArrayList<>(size() * size());
        for (int dz = -radius; dz <= radius; dz++) {
            for (int dx = -radius; dx <= radius; dx++) chunks.add(new ChunkPos(centre.x() + dx, centre.z() + dz));
        }
        return chunks;
    }

    public boolean isEnabled(ChunkPos chunk) {
        return enabled.contains(chunk.pack());
    }
}
