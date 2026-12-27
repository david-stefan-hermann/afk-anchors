package afkanchors.net;

import afkanchors.AFKAnchors;
import afkanchors.Config;
import afkanchors.anchor.AfkAnchorEntry;
import afkanchors.anchor.AnchorKind;
import afkanchors.anchor.AnchorRegistry;
import afkanchors.anchor.ChunkAnchorEntry;
import afkanchors.statue.StatueManager;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import afkanchors.anchor.AfkAnchorBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * The anchors' packets. Every screen is opened by the server with an "Open" payload built from the registry, and
 * every change comes back as a request the server checks: the anchor must exist, the sender must own it or be an
 * operator, and must stand within reach of it, or hold the Overview Scroll when the server allows editing from
 * afar ({@code remote}). On join the client learns the server's settings for the guide book and the screens.
 */
public final class AnchorNetwork {
    public static final double REACH = 8.0;
    public static final int ACTION_SET = 0, ACTION_START = 1, ACTION_STOP = 2;
    public static final int KIND_CHUNK = 0, KIND_AFK = 1;
    private static final StreamCodec<RegistryFriendlyByteBuf, List<Long>> CHUNKS = ByteBufCodecs.LONG.apply(ByteBufCodecs.list(64)).cast();

    private AnchorNetwork() {
    }

    // ---- server → client -------------------------------------------------------------------------------------------

    /** On join: what the server's config says, for the guide book and the screens. */
    public record Settings(int maxChunkAnchors, int maxAfkAnchors, int defaultActiveHours, boolean scrollTeleport,
                           boolean scrollEdit, boolean scrollShowsAll) implements CustomPacketPayload {
        public static final Type<Settings> TYPE = new Type<>(AFKAnchors.id("settings"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Settings> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Settings::maxChunkAnchors,
                ByteBufCodecs.VAR_INT, Settings::maxAfkAnchors,
                ByteBufCodecs.VAR_INT, Settings::defaultActiveHours,
                ByteBufCodecs.BOOL, Settings::scrollTeleport,
                ByteBufCodecs.BOOL, Settings::scrollEdit,
                ByteBufCodecs.BOOL, Settings::scrollShowsAll,
                Settings::new);

        public static Settings current() {
            Config.Values c = Config.get();
            return new Settings(c.maxChunkAnchorsPerPlayer(), c.maxAfkAnchorsPerPlayer(), c.defaultActiveHours(),
                    c.scrollTeleport(), c.scrollEdit(), c.scrollShowsAll());
        }

        public Config.Shown shown() {
            return new Config.Shown(maxChunkAnchors, maxAfkAnchors, defaultActiveHours, scrollTeleport, scrollEdit, scrollShowsAll);
        }

        @Override
        public Type<Settings> type() {
            return TYPE;
        }
    }

    /** Open a Chunk Anchor's map: its square, the chunks it loads, the chunks other anchors load. */
    public record OpenChunkAnchor(GlobalPos pos, int radius, String ownerName, boolean editable, boolean remote,
                                  List<Long> enabled, List<Long> others) implements CustomPacketPayload {
        public static final Type<OpenChunkAnchor> TYPE = new Type<>(AFKAnchors.id("open_chunk_anchor"));
        public static final StreamCodec<RegistryFriendlyByteBuf, OpenChunkAnchor> CODEC = StreamCodec.composite(
                GlobalPos.STREAM_CODEC, OpenChunkAnchor::pos,
                ByteBufCodecs.VAR_INT, OpenChunkAnchor::radius,
                ByteBufCodecs.stringUtf8(64), OpenChunkAnchor::ownerName,
                ByteBufCodecs.BOOL, OpenChunkAnchor::editable,
                ByteBufCodecs.BOOL, OpenChunkAnchor::remote,
                CHUNKS, OpenChunkAnchor::enabled,
                CHUNKS, OpenChunkAnchor::others,
                OpenChunkAnchor::new);

        @Override
        public Type<OpenChunkAnchor> type() {
            return TYPE;
        }
    }

    /** A Chunk Anchor's map after a change. */
    public record ChunkAnchorUpdate(GlobalPos pos, List<Long> enabled, List<Long> others) implements CustomPacketPayload {
        public static final Type<ChunkAnchorUpdate> TYPE = new Type<>(AFKAnchors.id("chunk_anchor_update"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ChunkAnchorUpdate> CODEC = StreamCodec.composite(
                GlobalPos.STREAM_CODEC, ChunkAnchorUpdate::pos,
                CHUNKS, ChunkAnchorUpdate::enabled,
                CHUNKS, ChunkAnchorUpdate::others,
                ChunkAnchorUpdate::new);

        @Override
        public Type<ChunkAnchorUpdate> type() {
            return TYPE;
        }
    }

    /** Open an AFK Anchor's clock. */
    public record OpenAfkAnchor(GlobalPos pos, String ownerName, String name, String skin, boolean editable, boolean remote,
                                long durationTicks, long remainingTicks, boolean running) implements CustomPacketPayload {
        public static final Type<OpenAfkAnchor> TYPE = new Type<>(AFKAnchors.id("open_afk_anchor"));
        public static final StreamCodec<RegistryFriendlyByteBuf, OpenAfkAnchor> CODEC = StreamCodec.composite(
                GlobalPos.STREAM_CODEC, OpenAfkAnchor::pos,
                ByteBufCodecs.stringUtf8(64), OpenAfkAnchor::ownerName,
                ByteBufCodecs.stringUtf8(64), OpenAfkAnchor::name,
                ByteBufCodecs.stringUtf8(64), OpenAfkAnchor::skin,
                ByteBufCodecs.BOOL, OpenAfkAnchor::editable,
                ByteBufCodecs.BOOL, OpenAfkAnchor::remote,
                ByteBufCodecs.LONG, OpenAfkAnchor::durationTicks,
                ByteBufCodecs.LONG, OpenAfkAnchor::remainingTicks,
                ByteBufCodecs.BOOL, OpenAfkAnchor::running,
                OpenAfkAnchor::new);

        @Override
        public Type<OpenAfkAnchor> type() {
            return TYPE;
        }
    }

    /** An AFK Anchor's clock after a change. */
    public record AfkAnchorUpdate(GlobalPos pos, String name, String skin, long durationTicks, long remainingTicks,
                                  boolean running) implements CustomPacketPayload {
        public static final Type<AfkAnchorUpdate> TYPE = new Type<>(AFKAnchors.id("afk_anchor_update"));
        public static final StreamCodec<RegistryFriendlyByteBuf, AfkAnchorUpdate> CODEC = StreamCodec.composite(
                GlobalPos.STREAM_CODEC, AfkAnchorUpdate::pos,
                ByteBufCodecs.stringUtf8(64), AfkAnchorUpdate::name,
                ByteBufCodecs.stringUtf8(64), AfkAnchorUpdate::skin,
                ByteBufCodecs.LONG, AfkAnchorUpdate::durationTicks,
                ByteBufCodecs.LONG, AfkAnchorUpdate::remainingTicks,
                ByteBufCodecs.BOOL, AfkAnchorUpdate::running,
                AfkAnchorUpdate::new);

        @Override
        public Type<AfkAnchorUpdate> type() {
            return TYPE;
        }
    }

    /** One line of the Overview Scroll; {@code name} is the anchor's own name, empty when it has none. */
    public record ScrollEntry(GlobalPos pos, int kind, int radius, String name, UUID owner, String ownerName, boolean mine,
                              int enabledCount, boolean running, long remainingTicks) {
        public static final StreamCodec<RegistryFriendlyByteBuf, ScrollEntry> CODEC = StreamCodec.composite(
                GlobalPos.STREAM_CODEC, ScrollEntry::pos,
                ByteBufCodecs.VAR_INT, ScrollEntry::kind,
                ByteBufCodecs.VAR_INT, ScrollEntry::radius,
                ByteBufCodecs.stringUtf8(64), ScrollEntry::name,
                UUIDUtil.STREAM_CODEC, ScrollEntry::owner,
                ByteBufCodecs.stringUtf8(64), ScrollEntry::ownerName,
                ByteBufCodecs.BOOL, ScrollEntry::mine,
                ByteBufCodecs.VAR_INT, ScrollEntry::enabledCount,
                ByteBufCodecs.BOOL, ScrollEntry::running,
                ByteBufCodecs.LONG, ScrollEntry::remainingTicks,
                ScrollEntry::new);
    }

    /** Open the Overview Scroll with every anchor the reader may see. */
    public record OpenScroll(List<ScrollEntry> entries, boolean canTeleport, boolean canEdit) implements CustomPacketPayload {
        public static final Type<OpenScroll> TYPE = new Type<>(AFKAnchors.id("open_scroll"));
        public static final StreamCodec<RegistryFriendlyByteBuf, OpenScroll> CODEC = StreamCodec.composite(
                ScrollEntry.CODEC.apply(ByteBufCodecs.list(100_000)), OpenScroll::entries,
                ByteBufCodecs.BOOL, OpenScroll::canTeleport,
                ByteBufCodecs.BOOL, OpenScroll::canEdit,
                OpenScroll::new);

        @Override
        public Type<OpenScroll> type() {
            return TYPE;
        }
    }

    // ---- client → server -------------------------------------------------------------------------------------------

    /** Load or unload one chunk of a Chunk Anchor's square. */
    public record ToggleChunk(GlobalPos pos, ChunkPos chunk, boolean remote) implements CustomPacketPayload {
        public static final Type<ToggleChunk> TYPE = new Type<>(AFKAnchors.id("toggle_chunk"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ToggleChunk> CODEC = StreamCodec.composite(
                GlobalPos.STREAM_CODEC, ToggleChunk::pos,
                ChunkPos.STREAM_CODEC, ToggleChunk::chunk,
                ByteBufCodecs.BOOL, ToggleChunk::remote,
                ToggleChunk::new);

        @Override
        public Type<ToggleChunk> type() {
            return TYPE;
        }
    }

    /** Set an AFK Anchor's active time ({@link #ACTION_SET}), wake its statue ({@link #ACTION_START}) or send it to sleep ({@link #ACTION_STOP}). */
    public record SetAfkAnchor(GlobalPos pos, long durationTicks, int action, boolean remote) implements CustomPacketPayload {
        public static final Type<SetAfkAnchor> TYPE = new Type<>(AFKAnchors.id("set_afk_anchor"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SetAfkAnchor> CODEC = StreamCodec.composite(
                GlobalPos.STREAM_CODEC, SetAfkAnchor::pos,
                ByteBufCodecs.LONG, SetAfkAnchor::durationTicks,
                ByteBufCodecs.VAR_INT, SetAfkAnchor::action,
                ByteBufCodecs.BOOL, SetAfkAnchor::remote,
                SetAfkAnchor::new);

        @Override
        public Type<SetAfkAnchor> type() {
            return TYPE;
        }
    }

    /** Rename an AFK Anchor's statue or give it another player's skin (empty: the owner's). */
    public record SetAfkLook(GlobalPos pos, String name, String skin, boolean remote) implements CustomPacketPayload {
        public static final Type<SetAfkLook> TYPE = new Type<>(AFKAnchors.id("set_afk_look"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SetAfkLook> CODEC = StreamCodec.composite(
                GlobalPos.STREAM_CODEC, SetAfkLook::pos,
                ByteBufCodecs.stringUtf8(64), SetAfkLook::name,
                ByteBufCodecs.stringUtf8(64), SetAfkLook::skin,
                ByteBufCodecs.BOOL, SetAfkLook::remote,
                SetAfkLook::new);

        @Override
        public Type<SetAfkLook> type() {
            return TYPE;
        }
    }

    /** The scroll's Teleport button. */
    public record ScrollTeleport(GlobalPos pos) implements CustomPacketPayload {
        public static final Type<ScrollTeleport> TYPE = new Type<>(AFKAnchors.id("scroll_teleport"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ScrollTeleport> CODEC = GlobalPos.STREAM_CODEC
                .map(ScrollTeleport::new, ScrollTeleport::pos).cast();

        @Override
        public Type<ScrollTeleport> type() {
            return TYPE;
        }
    }

    /** The scroll's Edit button: open that anchor's screen from afar. */
    public record ScrollEdit(GlobalPos pos) implements CustomPacketPayload {
        public static final Type<ScrollEdit> TYPE = new Type<>(AFKAnchors.id("scroll_edit"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ScrollEdit> CODEC = GlobalPos.STREAM_CODEC
                .map(ScrollEdit::new, ScrollEdit::pos).cast();

        @Override
        public Type<ScrollEdit> type() {
            return TYPE;
        }
    }

    /** The scroll asks for a fresh list. */
    public record ScrollRefresh() implements CustomPacketPayload {
        public static final Type<ScrollRefresh> TYPE = new Type<>(AFKAnchors.id("scroll_refresh"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ScrollRefresh> CODEC = StreamCodec.unit(new ScrollRefresh());

        @Override
        public Type<ScrollRefresh> type() {
            return TYPE;
        }
    }

    // ---- registration and the server's side ------------------------------------------------------------------------

    public static void register() {
        PayloadTypeRegistry.clientboundPlay().register(Settings.TYPE, Settings.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(OpenChunkAnchor.TYPE, OpenChunkAnchor.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(ChunkAnchorUpdate.TYPE, ChunkAnchorUpdate.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(OpenAfkAnchor.TYPE, OpenAfkAnchor.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(AfkAnchorUpdate.TYPE, AfkAnchorUpdate.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(OpenScroll.TYPE, OpenScroll.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(ToggleChunk.TYPE, ToggleChunk.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(SetAfkAnchor.TYPE, SetAfkAnchor.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(SetAfkLook.TYPE, SetAfkLook.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(ScrollTeleport.TYPE, ScrollTeleport.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(ScrollEdit.TYPE, ScrollEdit.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(ScrollRefresh.TYPE, ScrollRefresh.CODEC);

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            if (!StatueManager.isStatue(handler.player)) sender.sendPacket(Settings.current());
        });

        ServerPlayNetworking.registerGlobalReceiver(ToggleChunk.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            MinecraftServer server = player.level().getServer();
            AnchorRegistry registry = AnchorRegistry.get(server);
            ChunkAnchorEntry entry = registry.chunkAnchor(payload.pos());
            if (entry == null || !canEdit(player, entry.owner(), entry.pos(), payload.remote())) return;
            boolean on = !entry.isEnabled(payload.chunk());
            registry.setChunk(server, entry.pos(), payload.chunk(), on);
            ServerPlayNetworking.send(player, new ChunkAnchorUpdate(entry.pos(), new LongArrayList(entry.enabled()), registry.othersLoading(entry)));
        });
        ServerPlayNetworking.registerGlobalReceiver(SetAfkAnchor.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            MinecraftServer server = player.level().getServer();
            AnchorRegistry registry = AnchorRegistry.get(server);
            AfkAnchorEntry entry = registry.afkAnchor(payload.pos());
            if (entry == null || !canEdit(player, entry.owner, entry.pos, payload.remote())) return;
            switch (payload.action()) {
                case ACTION_SET -> registry.setAfkDuration(entry.pos, clampDuration(payload.durationTicks()));
                case ACTION_START -> registry.startAfk(server, entry.pos);
                case ACTION_STOP -> registry.stopAfk(server, entry.pos, entry.durationTicks);
                default -> {
                    return;
                }
            }
            ServerPlayNetworking.send(player, update(entry));
        });
        ServerPlayNetworking.registerGlobalReceiver(SetAfkLook.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            MinecraftServer server = player.level().getServer();
            AnchorRegistry registry = AnchorRegistry.get(server);
            AfkAnchorEntry entry = registry.afkAnchor(payload.pos());
            if (entry == null || !canEdit(player, entry.owner, entry.pos, payload.remote())) return;
            registry.setAfkLook(server, entry.pos, payload.name(), payload.skin());
            ServerPlayNetworking.send(player, update(entry));
        });
        ServerPlayNetworking.registerGlobalReceiver(ScrollTeleport.TYPE, (payload, context) -> teleport(context.player(), payload.pos()));
        ServerPlayNetworking.registerGlobalReceiver(ScrollEdit.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            if (!Config.get().scrollEdit() || !holdsScroll(player)) return;
            AnchorRegistry registry = AnchorRegistry.get(player.level().getServer());
            if (registry.chunkAnchor(payload.pos()) != null) openChunkAnchor(player, payload.pos(), true);
            else if (registry.afkAnchor(payload.pos()) != null) openAfkAnchor(player, payload.pos(), true);
        });
        ServerPlayNetworking.registerGlobalReceiver(ScrollRefresh.TYPE, (payload, context) -> {
            if (holdsScroll(context.player())) openScroll(context.player());
        });
    }

    /** Owner or operator, and either within reach or, from afar, with the server's leave and the scroll in hand. */
    public static boolean canEdit(ServerPlayer player, UUID owner, GlobalPos pos, boolean remote) {
        boolean operator = player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER);
        if (!owner.equals(player.getUUID()) && !operator) return false;
        if (owner.equals(Util.NIL_UUID) && !operator) return false;
        if (remote) return Config.get().scrollEdit() && (holdsScroll(player) || operator);
        return player.level().dimension() == pos.dimension()
                && player.distanceToSqr(Vec3.atCenterOf(pos.pos())) <= REACH * REACH;
    }

    public static boolean holdsScroll(ServerPlayer player) {
        return player.isHolding(AFKAnchors.OVERVIEW_SCROLL);
    }

    /** An hour at least, a month at most, or for ever. */
    public static long clampDuration(long ticks) {
        if (ticks == AfkAnchorEntry.INFINITE) return ticks;
        return Math.clamp(ticks, AfkAnchorEntry.TICKS_PER_HOUR, Config.MAX_HOURS * AfkAnchorEntry.TICKS_PER_HOUR);
    }

    public static void openChunkAnchor(ServerPlayer player, GlobalPos pos, boolean remote) {
        AnchorRegistry registry = AnchorRegistry.get(player.level().getServer());
        ChunkAnchorEntry entry = registry.chunkAnchor(pos);
        if (entry == null) return;
        boolean editable = canEdit(player, entry.owner(), entry.pos(), remote);
        ServerPlayNetworking.send(player, new OpenChunkAnchor(entry.pos(), entry.radius(), entry.ownerName(), editable, remote,
                new LongArrayList(entry.enabled()), registry.othersLoading(entry)));
    }

    public static void openAfkAnchor(ServerPlayer player, GlobalPos pos, boolean remote) {
        AfkAnchorEntry entry = AnchorRegistry.get(player.level().getServer()).afkAnchor(pos);
        if (entry == null) return;
        boolean editable = canEdit(player, entry.owner, entry.pos, remote);
        ServerPlayNetworking.send(player, new OpenAfkAnchor(entry.pos, entry.ownerName, entry.name, entry.skin, editable, remote,
                entry.durationTicks, entry.remainingTicks, entry.running));
    }

    public static AfkAnchorUpdate update(AfkAnchorEntry entry) {
        return new AfkAnchorUpdate(entry.pos, entry.name, entry.skin, entry.durationTicks, entry.remainingTicks, entry.running);
    }

    public static void openScroll(ServerPlayer player) {
        Config.Values config = Config.get();
        ServerPlayNetworking.send(player, new OpenScroll(scrollEntries(player), config.scrollTeleport(), config.scrollEdit()));
    }

    /** Every anchor, or the reader's own when the server keeps others private; operators always see all. */
    public static List<ScrollEntry> scrollEntries(ServerPlayer player) {
        AnchorRegistry registry = AnchorRegistry.get(player.level().getServer());
        boolean all = Config.get().scrollShowsAll() || player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER);
        List<ScrollEntry> entries = new ArrayList<>();
        for (ChunkAnchorEntry e : registry.chunkAnchors()) {
            boolean mine = e.owner().equals(player.getUUID());
            if (all || mine) entries.add(new ScrollEntry(e.pos(), KIND_CHUNK, e.radius(), e.name(), e.owner(), e.ownerName(), mine, e.enabled().size(), false, 0));
        }
        for (AfkAnchorEntry e : registry.afkAnchors()) {
            boolean mine = e.owner.equals(player.getUUID());
            if (all || mine) entries.add(new ScrollEntry(e.pos, KIND_AFK, 0, e.name.equals(AfkAnchorEntry.DEFAULT_NAME) ? "" : e.name, e.owner, e.ownerName, mine, 0, e.running, e.remainingTicks));
        }
        return entries;
    }

    /** The scroll's Teleport: onto the anchor, in whatever dimension, looking the way the player looked. */
    public static boolean teleport(ServerPlayer player, GlobalPos pos) {
        if (!Config.get().scrollTeleport() || !holdsScroll(player)) return false;
        MinecraftServer server = player.level().getServer();
        AnchorRegistry registry = AnchorRegistry.get(server);
        if (registry.chunkAnchor(pos) == null && registry.afkAnchor(pos) == null) return false;
        ServerLevel level = server.getLevel(pos.dimension());
        if (level == null) return false;
        Vec3 target = registry.afkAnchor(pos) != null ? besideStatue(level, pos.pos()) : Vec3.atBottomCenterOf(pos.pos().above());
        return player.teleportTo(level, target.x, target.y, target.z, Set.<Relative>of(), player.getYRot(), player.getXRot(), false);
    }

    /**
     * The statue stands on its anchor, so the reader lands beside it: in front of the anchor's face if there is room
     * for a player there, else on another side, else above the statue's head.
     */
    public static Vec3 besideStatue(ServerLevel level, BlockPos anchor) {
        BlockState state = level.getBlockState(anchor);
        Direction front = state.getBlock() instanceof AfkAnchorBlock ? state.getValue(AfkAnchorBlock.FACING) : Direction.SOUTH;
        List<Direction> sides = new ArrayList<>(List.of(front, front.getClockWise(), front.getCounterClockWise(), front.getOpposite()));
        for (Direction side : sides) {
            BlockPos feet = anchor.relative(side);
            if (level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
                    && level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty()) {
                return Vec3.atBottomCenterOf(feet);
            }
        }
        return Vec3.atBottomCenterOf(anchor.above(3));
    }

    public static Component kindName(AnchorKind kind) {
        return Component.translatable("gui.afkanchors.scroll.kind." + kind.key());
    }
}
