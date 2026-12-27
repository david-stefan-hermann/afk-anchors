package afkanchors.anchor;

import afkanchors.Config;

/** The two kinds of anchor: one loads chunks, the other stands a statue in the world. */
public enum AnchorKind {
    CHUNK("chunk"),
    AFK("afk");

    private final String key;

    AnchorKind(String key) {
        this.key = key;
    }

    /** For translation keys and the scroll. */
    public String key() {
        return key;
    }

    /** How many of this kind one player may have; 0 or less is no limit. */
    public int limit() {
        return this == CHUNK ? Config.get().maxChunkAnchorsPerPlayer() : Config.get().maxAfkAnchorsPerPlayer();
    }
}
