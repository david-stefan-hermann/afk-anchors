package afkanchors;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** {@code config/afkanchors.json}, read by the server: limits, the statues' default active time, the scroll's rights. */
public final class Config {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    public static final int MAX_HOURS = 720;
    private static Values values = new Values();
    /** What the server this client plays on uses, told on join (AnchorNetwork.Settings); its own values until then. */
    private static Shown shown;

    /** Gson fills the fields; missing ones keep these defaults. */
    public static final class Values {
        /** How many Chunk Anchors one player may have in the world; 0 or less means no limit. */
        int maxChunkAnchorsPerPlayer = -1;
        /** How many AFK Anchors one player may have in the world; 0 or less means no limit. */
        int maxAfkAnchorsPerPlayer = -1;
        /** How long a freshly placed AFK Anchor keeps its statue awake, in hours; 0 means without limit. */
        int defaultActiveHours = 8;
        /** How far a statue loads chunks, in chunks; -1 means the server's view distance. */
        int statueViewDistance = -1;
        /** May the Overview Scroll teleport players to an anchor? */
        boolean scrollTeleport = true;
        /** May the Overview Scroll open an anchor's settings from afar? */
        boolean scrollEdit = true;
        /** Does the Overview Scroll list every player's anchors, or only the reader's own? */
        boolean scrollShowsAll = true;

        public int maxChunkAnchorsPerPlayer() {
            return Math.min(maxChunkAnchorsPerPlayer, 10_000);
        }

        public int maxAfkAnchorsPerPlayer() {
            return Math.min(maxAfkAnchorsPerPlayer, 10_000);
        }

        public int defaultActiveHours() {
            return Math.clamp(defaultActiveHours, 0, MAX_HOURS);
        }

        public int statueViewDistance() {
            return statueViewDistance < 0 ? -1 : Math.clamp(statueViewDistance, 2, 32);
        }

        public boolean scrollTeleport() {
            return scrollTeleport;
        }

        public boolean scrollEdit() {
            return scrollEdit;
        }

        public boolean scrollShowsAll() {
            return scrollShowsAll;
        }
    }

    /** The server's settings as the client sees them. */
    public record Shown(int maxChunkAnchors, int maxAfkAnchors, int defaultActiveHours, boolean scrollTeleport,
                        boolean scrollEdit, boolean scrollShowsAll) {
    }

    private Config() {
    }

    public static Values get() {
        return values;
    }

    /** For the guide book and the screens on a client: the settings of the server it plays on. */
    public static Shown shown() {
        if (shown != null) return shown;
        return new Shown(values.maxChunkAnchorsPerPlayer(), values.maxAfkAnchorsPerPlayer(), values.defaultActiveHours(),
                values.scrollTeleport(), values.scrollEdit(), values.scrollShowsAll());
    }

    public static void setShown(Shown settings) {
        shown = settings;
    }

    /** For the self-test: other values without touching the file. */
    public static void set(Values values) {
        Config.values = values;
    }

    public static void load() {
        Path file = FabricLoader.getInstance().getConfigDir().resolve(AFKAnchors.MOD_ID + ".json");
        try {
            if (Files.exists(file)) {
                Values read = GSON.fromJson(Files.readString(file), Values.class);
                if (read != null) values = read;
            }
            Files.writeString(file, GSON.toJson(values));
        } catch (IOException | RuntimeException e) {
            AFKAnchors.LOGGER.warn("Could not read {}, using defaults: {}", file, e.toString());
        }
    }
}
