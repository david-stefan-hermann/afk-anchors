package afkanchors.anchor;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;

import java.util.UUID;

/**
 * An AFK Anchor as the registry knows it: where it stands, who owns it, its statue's name and skin (a player's name,
 * empty for the owner's own), how long its statue stays awake once started ({@code durationTicks}, {@link #INFINITE}
 * for ever), how much of that is left and whether it is awake now. Changed only through {@link AnchorRegistry}.
 */
public final class AfkAnchorEntry {
    public static final long INFINITE = -1;
    public static final long TICKS_PER_HOUR = 20L * 60 * 60;
    public static final String DEFAULT_NAME = "AFK Anchor";
    /** A player's name tag holds 16 characters. */
    public static final int NAME_LENGTH = 16;
    public static final Codec<AfkAnchorEntry> CODEC = RecordCodecBuilder.create(i -> i.group(
            GlobalPos.CODEC.fieldOf("pos").forGetter(e -> e.pos),
            UUIDUtil.CODEC.fieldOf("owner").forGetter(e -> e.owner),
            Codec.STRING.fieldOf("owner_name").forGetter(e -> e.ownerName),
            Codec.STRING.optionalFieldOf("name", DEFAULT_NAME).forGetter(e -> e.name),
            Codec.STRING.optionalFieldOf("skin", "").forGetter(e -> e.skin),
            Codec.LONG.fieldOf("duration").forGetter(e -> e.durationTicks),
            Codec.LONG.fieldOf("remaining").forGetter(e -> e.remainingTicks),
            Codec.BOOL.fieldOf("running").forGetter(e -> e.running)
    ).apply(i, AfkAnchorEntry::new));

    public final GlobalPos pos;
    public final UUID owner;
    public final String ownerName;
    public String name;
    public String skin;
    public long durationTicks;
    public long remainingTicks;
    public boolean running;

    public AfkAnchorEntry(GlobalPos pos, UUID owner, String ownerName, String name, String skin, long durationTicks,
                          long remainingTicks, boolean running) {
        this.pos = pos;
        this.owner = owner;
        this.ownerName = ownerName;
        this.name = cleanName(name);
        this.skin = cleanSkin(skin);
        this.durationTicks = durationTicks;
        this.remainingTicks = remainingTicks;
        this.running = running;
    }

    /** A new anchor starts awake for the configured hours (0 hours: for ever), its statue named as the item was in an anvil. */
    public static AfkAnchorEntry fresh(GlobalPos pos, UUID owner, String ownerName, String name, int hours) {
        long duration = hours <= 0 ? INFINITE : hours * TICKS_PER_HOUR;
        return new AfkAnchorEntry(pos, owner, ownerName, name, "", duration, duration, true);
    }

    /** A name tag: printable characters, at most {@link #NAME_LENGTH}, the default when nothing is left. */
    public static String cleanName(String name) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < name.length() && out.length() < NAME_LENGTH; i++) {
            char c = name.charAt(i);
            if (c >= ' ' && c != '\u00a7' && c != 127) out.append(c);
        }
        String clean = out.toString().strip();
        return clean.isEmpty() ? DEFAULT_NAME : clean;
    }

    /** A player's name as Mojang allows them (3 to 16 letters, digits, underscores), or empty for the owner's skin. */
    public static String cleanSkin(String skin) {
        String clean = skin.strip();
        return clean.matches("[A-Za-z0-9_]{3,16}") ? clean : "";
    }

    public boolean infinite() {
        return durationTicks == INFINITE;
    }
}
