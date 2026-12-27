package afkanchors;

import afkanchors.anchor.AfkAnchorBlockEntity;
import afkanchors.anchor.AnchorRegistry;
import afkanchors.anchor.ChunkAnchorBlockEntity;
import afkanchors.chunk.ChunkTickets;
import afkanchors.net.AnchorNetwork;
import afkanchors.statue.AfkStatuePlayer;
import afkanchors.statue.Sleepers;
import afkanchors.statue.StatueManager;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLevelEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

import java.util.ArrayList;
import java.util.List;

/**
 * Where the registry meets the server's life: tickets and statues are set up when the server has started (and a
 * level loads later), torn down when it stops, anchors are checked when their chunk loads, sleeping statues when
 * they load and every few seconds, a right click on a statue opens its anchor, and small jobs wait for the next tick
 * ({@link #nextTick}).
 */
public final class AnchorEvents {
    private static boolean started;
    private static final List<Runnable> queued = new ArrayList<>();
    private static final int SLEEPER_CHECK = 200;
    private static int ticks;
    private static final java.util.Map<ServerPlayer, Long> lastOpen = new java.util.WeakHashMap<>();

    private AnchorEvents() {
    }

    public static boolean started() {
        return started;
    }

    /** Runs at the end of the next server tick (the block entity's "is the block still gone?" check). */
    public static void nextTick(Runnable job) {
        synchronized (queued) {
            queued.add(job);
        }
    }

    public static void register() {
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            started = true;
            ChunkTickets.applyAll(server);
            StatueManager.spawnAll(server);
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            started = false;
            StatueManager.removeAll(server);
            synchronized (queued) {
                queued.clear();
            }
        });
        ServerLevelEvents.LOAD.register((server, level) -> {
            if (started) ChunkTickets.applyLevel(server, level);
        });
        ServerLevelEvents.UNLOAD.register((server, level) -> ChunkTickets.forget(level));
        ServerChunkEvents.CHUNK_LOAD.register((level, chunk, newlyGenerated) -> {
            if (started && !newlyGenerated) AnchorRegistry.get(level.getServer()).validateChunk(level, chunk);
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            List<Runnable> jobs;
            synchronized (queued) {
                if (queued.isEmpty()) jobs = List.of();
                else {
                    jobs = new ArrayList<>(queued);
                    queued.clear();
                }
            }
            jobs.forEach(Runnable::run);
            StatueManager.tick(server);
            if (++ticks % SLEEPER_CHECK == 0) Sleepers.checkAll(server);
        });
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            BlockPos anchor = Sleepers.anchorOf(entity);
            if (anchor != null && started) {
                GlobalPos pos = GlobalPos.of(level.dimension(), anchor);
                nextTick(() -> Sleepers.sync(level.getServer(), pos, false));
            }
        });
        // a statue, awake or asleep, opens its anchor's clock; both hands and both kinds of click arrive, once is enough
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (level.isClientSide() || !(player instanceof ServerPlayer serverPlayer)) return InteractionResult.PASS;
            BlockPos anchor = entity instanceof AfkStatuePlayer statue ? statue.anchor.pos() : Sleepers.anchorOf(entity);
            if (anchor == null) return InteractionResult.PASS;
            Long last = hand == InteractionHand.MAIN_HAND ? lastOpen.put(serverPlayer, level.getGameTime()) : null;
            if (hand == InteractionHand.MAIN_HAND && (last == null || last != level.getGameTime())) {
                AnchorNetwork.openAfkAnchor(serverPlayer, GlobalPos.of(level.dimension(), anchor), false);
            }
            return InteractionResult.SUCCESS_SERVER;
        });
    }
}
