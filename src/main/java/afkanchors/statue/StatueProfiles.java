package afkanchors.statue;

import afkanchors.AFKAnchors;
import afkanchors.anchor.AfkAnchorEntry;
import afkanchors.anchor.AnchorRegistry;
import com.google.common.collect.LinkedHashMultimap;
import com.google.common.collect.Multimap;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Util;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * Who a statue is: a uuid of its own, made from its anchor (the same statue comes back after a restart), the anchor's
 * name for its name tag, a mark that tells clients it is a statue, and a skin: the chosen player's, or else the
 * owner's. Skins are asked of Mojang directly (name to id, then the signed profile), so they work on offline servers
 * too, whose own name lookup only makes offline ids. Mojang's session server is often slow, so each request may take
 * 20 seconds and is tried three times; when all fail the statue first stands in the default skin and the lookup goes
 * on in the background, putting the skin on once it arrives. Found skins are kept for half an hour, failures not at
 * all; "no such player" is kept for ten minutes.
 */
public final class StatueProfiles {
    /** A property every statue's profile carries; clients use it to show the name tag only when looked at. */
    public static final String MARK = "afkanchors:statue";
    private static final long KEEP_FOUND = 30 * 60 * 1000, KEEP_MISSING = 10 * 60 * 1000;
    private static final int TRIES = 3, LATER_TRIES = 6;
    private static final long LATER_SECONDS = 30;
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private static final Map<String, Found> skins = new ConcurrentHashMap<>();
    /** Anchors whose skin is being looked up again in the background, so a second retry does not start. */
    private static final Map<GlobalPos, Boolean> retrying = new ConcurrentHashMap<>();

    /** A lookup's result; {@code failed}: Mojang did not answer, worth asking again. */
    private record Found(PropertyMap skin, long at, boolean failed) {
    }

    private StatueProfiles() {
    }

    public static UUID uuid(AfkAnchorEntry entry) {
        String key = "afkanchors:" + entry.owner + ":" + entry.pos.dimension().identifier() + ":" + entry.pos.pos().asLong();
        return UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8));
    }

    public static String name(AfkAnchorEntry entry) {
        return entry.name;
    }

    public static boolean isStatue(GameProfile profile) {
        return profile.properties().containsKey(MARK);
    }

    public static CompletableFuture<GameProfile> resolve(MinecraftServer server, AfkAnchorEntry entry) {
        UUID id = uuid(entry);
        String name = name(entry);
        if (entry.owner.equals(Util.NIL_UUID) && entry.skin.isEmpty()) return CompletableFuture.completedFuture(profile(id, name, PropertyMap.EMPTY));
        ServerPlayer owner = server.getPlayerList().getPlayer(entry.owner);
        if (entry.skin.isEmpty() && owner != null && hasSkin(owner.getGameProfile().properties())) {
            return CompletableFuture.completedFuture(profile(id, name, owner.getGameProfile().properties()));
        }
        String skinName = entry.skin, ownerName = entry.ownerName;
        UUID ownerId = entry.owner;
        GlobalPos pos = entry.pos;
        return CompletableFuture.supplyAsync(() -> {
            Found found = lookup(skinName, ownerId, ownerName);
            if (found.failed()) later(server, pos, skinName, ownerId, ownerName);
            return profile(id, name, found.skin());
        }, Util.nonCriticalIoPool());
    }

    /** The chosen player's skin, or else the owner's: by uuid unless it is an offline one, then by name. */
    private static Found lookup(String skinName, UUID ownerId, String ownerName) {
        if (!skinName.isEmpty()) return byName(skinName);
        if (ownerId.version() != 3) {
            Found found = byId(ownerId);
            if (hasSkin(found.skin()) || ownerName.isEmpty()) return found;
        }
        return ownerName.isEmpty() ? new Found(PropertyMap.EMPTY, 0, false) : byName(ownerName);
    }

    /** The lookup failed: asked again every half minute, a few times; when it works the statue changes its skin. */
    private static void later(MinecraftServer server, GlobalPos pos, String skinName, UUID ownerId, String ownerName) {
        if (retrying.putIfAbsent(pos, true) != null) return;
        retry(server, pos, skinName, ownerId, ownerName, 1);
    }

    private static void retry(MinecraftServer server, GlobalPos pos, String skinName, UUID ownerId, String ownerName, int attempt) {
        CompletableFuture.runAsync(() -> {
            AfkAnchorEntry now = AnchorRegistry.get(server).afkAnchor(pos);
            if (now == null || !now.skin.equals(skinName) || !server.isRunning()) {
                retrying.remove(pos);
                return;
            }
            Found found = lookup(skinName, ownerId, ownerName);
            if (hasSkin(found.skin())) {
                retrying.remove(pos);
                AFKAnchors.LOGGER.info("Skin for the statue at {} found on try {}", pos, attempt + 1);
                server.execute(() -> AnchorRegistry.get(server).refreshLook(server, pos));
            } else if (found.failed() && attempt < LATER_TRIES) {
                retry(server, pos, skinName, ownerId, ownerName, attempt + 1);
            } else {
                retrying.remove(pos);
            }
        }, CompletableFuture.delayedExecutor(LATER_SECONDS, TimeUnit.SECONDS, Util.nonCriticalIoPool()));
    }

    /** A player's skin by name: name to id at Mojang's API, then the signed profile. */
    private static Found byName(String player) {
        String key = player.toLowerCase(Locale.ROOT);
        Found kept = skins.get(key);
        if (kept != null && System.currentTimeMillis() - kept.at() < (hasSkin(kept.skin()) ? KEEP_FOUND : KEEP_MISSING)) return kept;
        Found found;
        Optional<JsonObject> known = get("https://api.mojang.com/users/profiles/minecraft/" + player);
        if (known == null) {
            found = new Found(PropertyMap.EMPTY, 0, true);
        } else if (known.isEmpty() || !known.get().has("id")) {
            AFKAnchors.LOGGER.info("No player named {}", player);
            found = new Found(PropertyMap.EMPTY, System.currentTimeMillis(), false);
        } else {
            found = byId(parseId(known.get().get("id").getAsString()));
        }
        if (!found.failed()) skins.put(key, found);
        return found;
    }

    private static Found byId(UUID player) {
        String id = player.toString().replace("-", "");
        Optional<JsonObject> profile = get("https://sessionserver.mojang.com/session/minecraft/profile/" + id + "?unsigned=false");
        if (profile == null) return new Found(PropertyMap.EMPTY, 0, true);
        Multimap<String, Property> properties = LinkedHashMultimap.create();
        if (profile.isPresent() && profile.get().has("properties")) {
            for (JsonElement element : profile.get().getAsJsonArray("properties")) {
                JsonObject property = element.getAsJsonObject();
                String name = property.get("name").getAsString();
                properties.put(name, new Property(name, property.get("value").getAsString(),
                        property.has("signature") ? property.get("signature").getAsString() : null));
            }
        }
        return new Found(new PropertyMap(properties), System.currentTimeMillis(), false);
    }

    /**
     * A JSON answer from Mojang, tried {@link #TRIES} times: the object, empty when there is none (no such player), or
     * null when Mojang did not answer.
     */
    private static Optional<JsonObject> get(String url) {
        for (int attempt = 1; attempt <= TRIES; attempt++) {
            try {
                HttpRequest request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(20)).GET().build();
                HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() == 204 || response.statusCode() == 404) return Optional.empty();
                if (response.statusCode() == 200) {
                    JsonElement body = JsonParser.parseString(response.body());
                    return body.isJsonObject() ? Optional.of(body.getAsJsonObject()) : Optional.empty();
                }
                AFKAnchors.LOGGER.warn("Skin lookup: {} answered {} (try {})", url, response.statusCode(), attempt);
            } catch (IOException | RuntimeException e) {
                AFKAnchors.LOGGER.warn("Skin lookup: {} failed (try {}): {}", url, attempt, e.toString());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return null;
            }
        }
        return null;
    }

    private static UUID parseId(String id) {
        return UUID.fromString(id.replaceFirst("(\\p{XDigit}{8})(\\p{XDigit}{4})(\\p{XDigit}{4})(\\p{XDigit}{4})(\\p{XDigit}+)", "$1-$2-$3-$4-$5"));
    }

    private static boolean hasSkin(PropertyMap properties) {
        return properties.containsKey("textures");
    }

    /** The statue's profile: its own id and name, the skin's textures, and the statue mark. */
    static GameProfile profile(UUID id, String name, PropertyMap skin) {
        Multimap<String, Property> properties = LinkedHashMultimap.create();
        properties.putAll("textures", skin.get("textures"));
        properties.put(MARK, new Property(MARK, "1"));
        return new GameProfile(id, name, new PropertyMap(properties));
    }
}
