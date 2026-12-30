package afkanchors;

import afkanchors.anchor.AfkAnchorEntry;
import afkanchors.anchor.AnchorKind;
import afkanchors.anchor.AnchorRegistry;
import afkanchors.anchor.ChunkAnchorEntry;
import afkanchors.chunk.ChunkTickets;
import afkanchors.net.AnchorNetwork;
import afkanchors.statue.AfkStatuePlayer;
import afkanchors.statue.Sleepers;
import afkanchors.statue.StatueConnection;
import afkanchors.statue.StatueManager;
import afkanchors.anchor.AfkAnchorBlock;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.phys.AABB;
import afkanchors.statue.StatueProfiles;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSetPlayerInventoryPacket;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import com.mojang.authlib.GameProfile;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.item.component.ResolvableProfile;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.server.network.ClientDebugInfo;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/**
 * Dev-only check, active with {@code -Dafkanchors.selftest} ({@code ./gradlew runServer -PselfTest}): places anchors
 * on platforms high above spawn, loads and unloads far chunks through them, checks the limits, logs statues in and
 * out, checks the scroll, the recipes and the book's keys, writes run/afkanchors-selftest/summary.txt and stops the
 * server. Chunk loading and logging in take ticks, so the test is a list of steps: each acts, waits for its
 * condition (or its timeout) and then checks.
 */
public final class DevSelfTest {
    private static final String PROPERTY = "afkanchors.selftest";
    private static final int Y = 200;
    private static final int SLOTS = 12;
    private static final int WARM_UP = 20 * 120;
    private static int ticks;
    private static DevSelfTest running;

    private record Step(String name, Runnable act, BooleanSupplier until, int timeout, Runnable check) {
    }

    private final MinecraftServer server;
    private final ServerLevel level;
    private final FakePlayer alice, bob;
    private final List<String> lines = new ArrayList<>();
    private final Deque<Step> steps = new ArrayDeque<>();
    private Step current;
    private int waited;
    private boolean timedOut;
    private int failures, checks, slot;

    private DevSelfTest(MinecraftServer server) {
        this.server = server;
        level = server.overworld();
        alice = FakePlayer.get(level, new GameProfile(UUID.randomUUID(), "alice"));
        bob = FakePlayer.get(level, new GameProfile(UUID.randomUUID(), "bob"));
    }

    static void register() {
        if (System.getProperty(PROPERTY) == null) return;
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            for (int i = 0; i < SLOTS; i++) server.overworld().setChunkForced(i * 2, 0, true);
            server.getLevel(Level.NETHER).setChunkForced(0, 0, true);
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (running != null) {
                running.tick();
                return;
            }
            if (++ticks % 20 != 0) return;
            ServerLevel level = server.overworld();
            boolean ready = true;
            for (int i = 0; i < SLOTS; i++) ready &= level.isPositionEntityTicking(new BlockPos(i * 32 + 8, Y, 8));
            if (ready || ticks >= WARM_UP) {
                running = new DevSelfTest(server);
                running.start();
            }
        });
    }

    private void start() {
        lines.add("platform chunks ready after " + ticks + " ticks");
        Config.set(new Config.Values());
        try {
            plan();
        } catch (RuntimeException e) {
            check("no exception while planning", false, e.toString());
            AFKAnchors.LOGGER.error("self-test crashed", e);
            finish();
        }
    }

    private void tick() {
        try {
            if (current == null) {
                current = steps.poll();
                if (current == null) {
                    finish();
                    return;
                }
                waited = 0;
                timedOut = false;
                current.act.run();
            }
            waited++;
            if (current.until.getAsBoolean() || waited >= current.timeout) {
                timedOut = waited >= current.timeout && !current.until.getAsBoolean();
                Step step = current;
                current = null;
                step.check.run();
            }
        } catch (RuntimeException e) {
            check("no exception in step " + (current == null ? "?" : current.name), false, e.toString());
            AFKAnchors.LOGGER.error("self-test crashed", e);
            finish();
        }
    }

    private void finish() {
        Config.set(new Config.Values());
        lines.add(String.format("RESULT: %d checks, %d failures", checks, failures));
        Path out = FabricLoader.getInstance().getGameDir().resolve("afkanchors-selftest");
        try {
            Files.createDirectories(out);
            Files.write(out.resolve("summary.txt"), lines);
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        lines.forEach(l -> System.out.println("[afkanchors-selftest] " + l));
        running = null;
        server.halt(false);
    }

    private void step(String name, Runnable act, BooleanSupplier until, int timeout, Runnable check) {
        steps.add(new Step(name, act, until, timeout, check));
    }

    private void now(String name, Runnable act) {
        steps.add(new Step(name, act, () -> true, 1, () -> {
        }));
    }

    // ------------------------------------------------------------------ the plan

    private void plan() {
        ticketType();
        chunkAnchor();
        overlap();
        limits();
        statues();
        recipes();
        bookKeys();
    }

    private void ticketType() {
        now("ticket type", () -> {
            TicketType type = BuiltInRegistries.TICKET_TYPE.getValue(AFKAnchors.id("anchor"));
            check("ticket type registered", type == ChunkTickets.TYPE, String.valueOf(type));
            int flags = TicketType.FLAG_LOADING | TicketType.FLAG_SIMULATION | TicketType.FLAG_KEEP_DIMENSION_ACTIVE;
            check("ticket type loads, simulates and keeps the dimension active", ChunkTickets.TYPE.flags() == flags, String.valueOf(ChunkTickets.TYPE.flags()));
            check("ticket type is not persisted by vanilla", !ChunkTickets.TYPE.persist(), "");
        });
    }

    private void chunkAnchor() {
        BlockPos pos = platform();
        GlobalPos where = GlobalPos.of(level.dimension(), pos);
        ChunkPos far = new ChunkPos(100, 100);
        BlockPos farBlock = far.getMiddleBlockPosition(Y);
        now("place grand anchor", () -> {
            place(AFKAnchors.GRAND_CHUNK_ANCHOR, pos, alice);
            ChunkAnchorEntry entry = registry().chunkAnchor(where);
            check("placing registers the anchor with its owner", entry != null && entry.owner().equals(alice.getUUID()) && "alice".equals(entry.ownerName()), String.valueOf(entry));
            check("a new anchor loads only its own chunk", entry != null && entry.enabled().size() == 1 && entry.isEnabled(ChunkPos.containing(pos)), entry == null ? "" : entry.enabled().toString());
            check("the grand anchor reaches 5 by 5 chunks", entry != null && entry.radius() == 2 && entry.range().size() == 25, "");
            check("the far chunk is out of its reach", entry != null && !registry().setChunk(server, where, far, true), "");
            check("the far chunk is not ticking before", !level.isPositionEntityTicking(farBlock), "");
        });
        ChunkPos near = new ChunkPos(ChunkPos.containing(pos).x() + 2, ChunkPos.containing(pos).z() + 2);
        BlockPos nearBlock = near.getMiddleBlockPosition(Y);
        step("load a chunk at the corner of the square",
                () -> check("the corner chunk can be switched on", registry().setChunk(server, where, near, true), ""),
                () -> level.isPositionEntityTicking(nearBlock), 1200,
                () -> {
                    check("the corner chunk ticks entities (" + waited + " ticks)", level.isPositionEntityTicking(nearBlock), "");
                    check("the corner chunk ticks blocks", level.shouldTickBlocksAt(near.pack()), "");
                    check("the registry holds the corner chunk", ChunkTickets.held(level.dimension(), near.pack()), "");
                });
        step("unload the corner chunk",
                () -> check("the corner chunk can be switched off", registry().setChunk(server, where, near, false), ""),
                () -> !level.isPositionEntityTicking(nearBlock), 2400,
                () -> {
                    check("the corner chunk stops ticking (" + waited + " ticks)", !level.isPositionEntityTicking(nearBlock), "");
                    check("the registry no longer holds the corner chunk", !ChunkTickets.held(level.dimension(), near.pack()), "");
                    check("switching off twice changes nothing", !registry().setChunk(server, where, near, false), "");
                });
        step("remove the anchor",
                () -> {
                    registry().setChunk(server, where, near, true);
                    level.removeBlock(pos, false);
                },
                () -> registry().chunkAnchor(where) == null, 40,
                () -> {
                    check("breaking the block drops the registry entry", registry().chunkAnchor(where) == null, "");
                    check("breaking the block drops its tickets", !ChunkTickets.held(level.dimension(), near.pack())
                            && !ChunkTickets.held(level.dimension(), ChunkPos.pack(pos)), "");
                });
    }

    private void overlap() {
        BlockPos a = platform(), b = platform();
        GlobalPos whereA = GlobalPos.of(level.dimension(), a), whereB = GlobalPos.of(level.dimension(), b);
        ChunkPos shared = new ChunkPos(ChunkPos.containing(a).x() + 1, ChunkPos.containing(a).z() + 2);
        BlockPos sharedBlock = shared.getMiddleBlockPosition(Y);
        step("two anchors load one chunk",
                () -> {
                    place(AFKAnchors.GRAND_CHUNK_ANCHOR, a, alice);
                    place(AFKAnchors.GRAND_CHUNK_ANCHOR, b, bob);
                    check("alice's anchor reaches the shared chunk", registry().setChunk(server, whereA, shared, true), "");
                    check("bob's anchor reaches the shared chunk", registry().setChunk(server, whereB, shared, true), "");
                    check("both anchors hold the shared chunk", ChunkTickets.holders(level.dimension(), shared.pack()).size() == 2, "");
                    check("the map shows bob's chunk as held by another anchor", registry().othersLoading(registry().chunkAnchor(whereA)).contains(shared.pack()), "");
                },
                () -> level.isPositionEntityTicking(sharedBlock), 1200,
                () -> check("the shared chunk ticks (" + waited + " ticks)", level.isPositionEntityTicking(sharedBlock), ""));
        step("one anchor lets go",
                () -> level.removeBlock(a, false),
                () -> registry().chunkAnchor(whereA) == null, 40,
                () -> check("the shared chunk stays held by the other anchor", ChunkTickets.held(level.dimension(), shared.pack())
                        && level.isPositionEntityTicking(sharedBlock), ""));
        step("the other anchor lets go",
                () -> level.removeBlock(b, false),
                () -> !level.isPositionEntityTicking(sharedBlock), 2400,
                () -> check("the shared chunk unloads once no anchor holds it (" + waited + " ticks)", !level.isPositionEntityTicking(sharedBlock)
                        && !ChunkTickets.held(level.dimension(), shared.pack()), ""));
    }

    private void limits() {
        BlockPos first = platform(), second = platform(), bobs = platform();
        now("limits", () -> {
            Config.Values values = new Config.Values();
            setField(values, "maxChunkAnchorsPerPlayer", 1);
            Config.set(values);
            check("alice may place her first anchor", placeByItem(AFKAnchors.CHUNK_ANCHOR_ITEM, first, alice) instanceof InteractionResult.Success, "");
            check("alice counts one chunk anchor", registry().count(AnchorKind.CHUNK, alice.getUUID()) == 1, "");
            InteractionResult refused = placeByItem(AFKAnchors.GREATER_CHUNK_ANCHOR_ITEM, second, alice);
            check("her second is refused", refused == InteractionResult.FAIL, String.valueOf(refused));
            check("no block was placed", level.getBlockState(second).isAir(), level.getBlockState(second).toString());
            check("bob may still place one", placeByItem(AFKAnchors.CHUNK_ANCHOR_ITEM, bobs, bob) instanceof InteractionResult.Success, "");
            Config.set(new Config.Values());
            check("without a limit alice may place more", placeByItem(AFKAnchors.GREATER_CHUNK_ANCHOR_ITEM, second, alice) instanceof InteractionResult.Success, "");
            level.removeBlock(first, false);
            level.removeBlock(second, false);
            level.removeBlock(bobs, false);
        });
        now("a refused placement corrects the client's item count", () -> {
            Config.Values values = new Config.Values();
            setField(values, "maxChunkAnchorsPerPlayer", 1);
            setField(values, "maxAfkAnchorsPerPlayer", 1);
            Config.set(values);
            place(AFKAnchors.CHUNK_ANCHOR, first, alice);
            place(AFKAnchors.AFK_ANCHOR, bobs, alice);
            List<Packet<?>> sent = new ArrayList<>();
            ServerGamePacketListenerImpl usual = alice.connection;
            alice.connection = new ServerGamePacketListenerImpl(server, new StatueConnection(), alice,
                    new CommonListenerCookie(alice.getGameProfile(), 0, ClientInformation.createDefault(), false, new ClientDebugInfo())) {
                @Override
                public void send(Packet<?> packet) {
                    sent.add(packet);
                }
            };
            for (Item item : List.of(AFKAnchors.CHUNK_ANCHOR_ITEM, AFKAnchors.GREATER_CHUNK_ANCHOR_ITEM, AFKAnchors.GRAND_CHUNK_ANCHOR_ITEM, AFKAnchors.AFK_ANCHOR_ITEM)) {
                for (InteractionHand hand : InteractionHand.values()) {
                    for (GameType mode : List.of(GameType.SURVIVAL, GameType.CREATIVE)) {
                        sent.clear();
                        alice.gameMode.changeGameModeForPlayer(mode);
                        alice.getInventory().setSelectedSlot(3);
                        alice.setItemInHand(hand, new ItemStack(item, 5));
                        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(second.below()), Direction.UP, second.below(), false);
                        InteractionResult result = alice.gameMode.useItemOn(alice, level, alice.getItemInHand(hand), hand, hit);
                        int slot = hand == InteractionHand.OFF_HAND ? Inventory.SLOT_OFFHAND : 3;
                        check(item + ", " + hand + ", " + mode + ": refused, the client is told it still has 5", result == InteractionResult.FAIL
                                && level.getBlockState(second).isAir() && alice.getItemInHand(hand).getCount() == 5
                                && sent.stream().anyMatch(p -> p instanceof ClientboundSetPlayerInventoryPacket s && s.slot() == slot
                                && s.contents().is(item) && s.contents().getCount() == 5), result + ", " + sent.size() + " packets");
                        alice.setItemInHand(hand, ItemStack.EMPTY);
                    }
                }
            }
            alice.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
            alice.getInventory().setSelectedSlot(0);
            alice.connection = usual;
            Config.set(new Config.Values());
            level.removeBlock(first, false);
            level.removeBlock(bobs, false);
        });
    }

    private void statues() {
        BlockPos pos = platform(), netherPos = new BlockPos(8, 100, 8);
        GlobalPos where = GlobalPos.of(level.dimension(), pos);
        ServerLevel nether = server.getLevel(Level.NETHER);
        GlobalPos netherWhere = GlobalPos.of(Level.NETHER, netherPos);
        ChunkPos home = ChunkPos.containing(pos);
        step("an AFK anchor wakes a statue",
                () -> {
                    server.setDifficulty(Difficulty.NORMAL, true);
                    place(AFKAnchors.AFK_ANCHOR, pos, alice);
                    AfkAnchorEntry entry = registry().afkAnchor(where);
                    check("placing registers the AFK anchor awake for 8 hours", entry != null && entry.running
                            && entry.durationTicks == 8 * AfkAnchorEntry.TICKS_PER_HOUR, String.valueOf(entry == null ? null : entry.durationTicks));
                },
                () -> StatueManager.statue(where) != null, 400,
                () -> {
                    AfkStatuePlayer statue = StatueManager.statue(where);
                    check("the statue logged in (" + waited + " ticks)", statue != null, "");
                    if (statue == null) return;
                    check("the statue is in the level's players", level.players().contains(statue), "");
                    check("the statue is in the player list", server.getPlayerList().getPlayers().contains(statue), "");
                    check("the statue is named AFK Anchor", statue.getGameProfile().name().equals(AfkAnchorEntry.DEFAULT_NAME), statue.getGameProfile().name());
                    check("the anchor's face glints while awake", level.getBlockState(pos).getValue(AfkAnchorBlock.AWAKE), "");
                    check("no sleeper while awake", sleepers(pos).isEmpty(), String.valueOf(sleepers(pos).size()));
                    check("the statue's uuid comes from its anchor", statue.getUUID().equals(StatueProfiles.uuid(registry().afkAnchor(where))), "");
                    check("the statue stands on its anchor", statue.position().distanceTo(Vec3.atBottomCenterOf(pos.above())) < 0.01, statue.position().toString());
                    check("the statue is invulnerable", statue.getAbilities().invulnerable, "");
                    check("the statue is neither spectator nor creative", !statue.isSpectator() && !statue.isCreative(), "");
                    check("monsters do not see the statue as an enemy", !statue.canBeSeenAsEnemy(), "");
                    check("the statue is left out of the tab list", !new ClientboundPlayerInfoUpdatePacket(ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LISTED, statue).entries().get(0).listed(), "");
                    check("the statue does not count for sleeping", StatueManager.withoutStatues(level.players()).size() == level.players().size() - 1, "");
                });
        BlockPos near = new ChunkPos(home.x() + 6, home.z()).getMiddleBlockPosition(Y);
        BlockPos sim = new ChunkPos(home.x() + 4, home.z()).getMiddleBlockPosition(Y);
        step("the statue counts as a player for spawning",
                () -> {
                },
                () -> level.getChunkSource().chunkMap.anyPlayerCloseEnoughForSpawning(home) && level.isPositionEntityTicking(sim), 600,
                () -> {
                    var map = level.getChunkSource().chunkMap;
                    check("mobs may spawn in the statue's chunk (" + waited + " ticks)", map.anyPlayerCloseEnoughForSpawning(home), "");
                    check("mobs may spawn 6 chunks away", map.anyPlayerCloseEnoughForSpawning(ChunkPos.containing(near)), "");
                    check("no mobs spawn for it 12 chunks away", !map.anyPlayerCloseEnoughForSpawning(new ChunkPos(home.x() + 12, home.z() + 12)), "");
                    check("chunks 4 away tick around the statue", level.isPositionEntityTicking(sim), "");
                });
        Zombie[] zombie = new Zombie[1];
        step("a zombie next to the statue",
                () -> zombie[0] = EntityTypes.ZOMBIE.spawn(level, pos.offset(3, 0, 0), EntitySpawnReason.COMMAND),
                () -> false, 100,
                () -> {
                    check("the zombie spawned", zombie[0] != null, "");
                    if (zombie[0] != null) {
                        check("the zombie leaves the statue alone", zombie[0].getTarget() == null, String.valueOf(zombie[0].getTarget()));
                        zombie[0].discard();
                    }
                    server.setDifficulty(Difficulty.PEACEFUL, true);
                });
        for (String source : List.of("lightning_bolt ~ ~ ~", "arrow ~ ~1 ~ {Motion:[0.0,-1.0,0.0],Fire:200s}", "small_fireball ~ ~1 ~ {Motion:[0.0,-0.5,0.0]}",
                "area_effect_cloud ~ ~ ~ {Radius:2f,Duration:40,WaitTime:0,potion_contents:{potion:\"minecraft:poison\"}}")) {
            String name = source.substring(0, source.indexOf(' '));
            step(name + " on the statue",
                    () -> command(StatueManager.statue(where), "summon " + source),
                    () -> false, 60,
                    () -> checkUntouched(name, StatueManager.statue(where)));
        }
        for (Block block : List.of(Blocks.FIRE, Blocks.LAVA, Blocks.POWDER_SNOW)) {
            step(block + " around the statue",
                    () -> {
                        level.setBlockAndUpdate(pos.above(), block.defaultBlockState());
                        StatueManager.statue(where).doTick(); // nothing ticks it by itself; even then it must not catch fire
                    },
                    () -> false, 40,
                    () -> {
                        checkUntouched(block.toString(), StatueManager.statue(where));
                        level.removeBlock(pos.above(), false);
                    });
        }
        now("effects and fire set from outside", () -> {
            AfkStatuePlayer statue = StatueManager.statue(where);
            check("the statue takes no effect", !statue.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 200)), "");
            statue.forceAddEffect(new MobEffectInstance(MobEffects.GLOWING, 200), null);
            statue.igniteForSeconds(8);
            checkUntouched("igniting by code", statue);
        });
        step("the statue's time runs out",
                () -> registry().afkAnchor(where).remainingTicks = 40,
                () -> StatueManager.statue(where) == null && sleepers(pos).size() == 2, 400,
                () -> {
                    AfkAnchorEntry entry = registry().afkAnchor(where);
                    check("the statue falls asleep when its time is up (" + waited + " ticks)", StatueManager.statue(where) == null, "");
                    check("the anchor shows asleep", entry != null && !entry.running, "");
                    check("the statue left the level", level.players().stream().noneMatch(p -> p instanceof AfkStatuePlayer), "");
                    check("the anchor's face stops glinting", !level.getBlockState(pos).getValue(AfkAnchorBlock.AWAKE), "");
                    checkSitting(pos, AfkAnchorEntry.DEFAULT_NAME);
                });
        step("wake it again",
                () -> registry().startAfk(server, where),
                () -> StatueManager.statue(where) != null, 400,
                () -> {
                    AfkAnchorEntry entry = registry().afkAnchor(where);
                    check("waking brings the statue back", StatueManager.statue(where) != null && entry.running
                            && entry.remainingTicks > entry.durationTicks - 400, "");
                    check("waking takes the sitting statue away", sleepers(pos).isEmpty(), String.valueOf(sleepers(pos).size()));
                    check("the face glints again", level.getBlockState(pos).getValue(AfkAnchorBlock.AWAKE), "");
                });
        step("rename the statue and give it a skin",
                () -> registry().setAfkLook(server, where, "  Farm Guard  ", "Notch"),
                () -> StatueManager.statue(where) != null && StatueManager.statue(where).getGameProfile().name().equals("Farm Guard"), 400,
                () -> {
                    AfkAnchorEntry entry = registry().afkAnchor(where);
                    check("the renamed statue comes back under its new name (" + waited + " ticks)", StatueManager.statue(where) != null
                            && StatueManager.statue(where).getGameProfile().name().equals("Farm Guard"), "");
                    check("the skin is kept", entry.skin.equals("Notch"), entry.skin);
                    check("the statue's profile carries the statue mark", StatueManager.statue(where) != null
                            && StatueProfiles.isStatue(StatueManager.statue(where).getGameProfile()), "");
                    check("statues stay out of the user cache", StatueManager.statue(where) != null
                            && server.services().nameToIdCache().get(StatueManager.statue(where).getUUID()).isEmpty(), "");
                    check("a name tag holds 16 characters", AfkAnchorEntry.cleanName("A very long statue name").length() == 16, "");
                    check("colour codes are dropped from names", AfkAnchorEntry.cleanName("\u00a7cRed").equals("cRed"), AfkAnchorEntry.cleanName("\u00a7cRed"));
                    check("an empty name is the default", AfkAnchorEntry.cleanName("   ").equals(AfkAnchorEntry.DEFAULT_NAME), "");
                    check("a skin must be a player's name", AfkAnchorEntry.cleanSkin("not a name").isEmpty() && AfkAnchorEntry.cleanSkin("x").isEmpty(), "");
                });
        step("the statue puts on Notch's skin",
                () -> {
                },
                () -> StatueManager.statue(where) != null && !StatueManager.statue(where).getGameProfile().properties().get("textures").isEmpty(), 3600,
                () -> check("the statue wears Notch's skin (needs the Mojang API, " + waited + " ticks)", StatueManager.statue(where) != null
                        && !StatueManager.statue(where).getGameProfile().properties().get("textures").isEmpty(), ""));
        step("the infinite clock",
                () -> {
                    registry().setAfkDuration(where, AnchorNetwork.clampDuration(AfkAnchorEntry.INFINITE));
                },
                () -> false, 80, // a player is invulnerable for its first 60 ticks (its client is loading); the kill below waits that out
                () -> check("an infinite statue keeps its clock", registry().afkAnchor(where).remainingTicks == AfkAnchorEntry.INFINITE
                        && StatueManager.statue(where) != null, String.valueOf(registry().afkAnchor(where).remainingTicks)));
        step("kill the statue",
                () -> StatueManager.statue(where).kill(level),
                () -> StatueManager.statue(where) == null && sleepers(pos).size() == 2, 400,
                () -> {
                    check("a killed statue falls asleep", StatueManager.statue(where) == null && !registry().afkAnchor(where).running, "");
                    checkSitting(pos, "Farm Guard");
                });
        step("a sitting statue that went missing comes back",
                () -> sleepers(pos).forEach(e -> e.discard()),
                () -> sleepers(pos).size() == 2, 400,
                () -> checkSitting(pos, "Farm Guard"));
        step("a sitting statue that lost its profile is dressed again",
                () -> {
                    sleepers(pos).stream().filter(e -> e instanceof Mannequin)
                            .forEach(e -> e.setComponent(DataComponents.PROFILE, Mannequin.DEFAULT_PROFILE));
                    Sleepers.sync(server, where, false);
                },
                () -> sleepers(pos).size() == 2 && sleepers(pos).stream().anyMatch(e -> e instanceof Mannequin m
                        && StatueProfiles.isStatue(m.getProfile().partialProfile())), 400,
                () -> checkSitting(pos, "Farm Guard"));
        step("a statue in the Nether",
                () -> {
                    registry().startAfk(server, where);
                    for (int dx = -2; dx <= 2; dx++) {
                        for (int dz = -2; dz <= 2; dz++) {
                            nether.setBlockAndUpdate(netherPos.offset(dx, -1, dz), Blocks.NETHERRACK.defaultBlockState());
                            for (int dy = 0; dy < 4; dy++) nether.removeBlock(netherPos.offset(dx, dy, dz), false);
                        }
                    }
                    nether.setBlockAndUpdate(netherPos, AFKAnchors.AFK_ANCHOR.defaultBlockState());
                    AFKAnchors.AFK_ANCHOR.setPlacedBy(nether, netherPos, nether.getBlockState(netherPos), bob, new ItemStack(AFKAnchors.AFK_ANCHOR));
                },
                () -> StatueManager.statue(netherWhere) != null && StatueManager.statue(where) != null, 400,
                () -> {
                    AfkStatuePlayer statue = StatueManager.statue(netherWhere);
                    check("bob's statue stands in the Nether", statue != null && statue.level() == nether && nether.players().contains(statue), "");
                    check("two statues are awake", StatueManager.count() == 2, String.valueOf(StatueManager.count()));
                    check("no sleeper left on alice's anchor", sleepers(pos).isEmpty(), String.valueOf(sleepers(pos).size()));
                });
        long[] before = new long[1];
        step("a restart brings them back",
                () -> {
                    registry().setAfkDuration(where, 2 * AfkAnchorEntry.TICKS_PER_HOUR);
                    before[0] = registry().afkAnchor(where).remainingTicks;
                    StatueManager.removeAll(server);
                    check("stopping the server takes the statues away", StatueManager.count() == 0 && level.players().isEmpty(), "");
                    StatueManager.spawnAll(server);
                },
                () -> StatueManager.count() == 2, 400,
                () -> {
                    check("starting the server brings both statues back", StatueManager.count() == 2, String.valueOf(StatueManager.count()));
                    check("their time left is kept", registry().afkAnchor(where).remainingTicks <= before[0]
                            && registry().afkAnchor(where).remainingTicks > before[0] - 400, "");
                });
        now("the scroll lists them", () -> {
            List<AnchorNetwork.ScrollEntry> all = AnchorNetwork.scrollEntries(alice);
            check("the scroll lists both statues' anchors", all.stream().filter(e -> e.kind() == AnchorNetwork.KIND_AFK).count() == 2, String.valueOf(all.size()));
            check("the scroll lists the Nether's anchor", all.stream().anyMatch(e -> e.pos().equals(netherWhere)), "");
            Config.Values values = new Config.Values();
            setField(values, "scrollShowsAll", false);
            Config.set(values);
            List<AnchorNetwork.ScrollEntry> mine = AnchorNetwork.scrollEntries(alice);
            check("kept private, the scroll lists only alice's own", !mine.isEmpty() && mine.stream().allMatch(AnchorNetwork.ScrollEntry::mine), String.valueOf(mine.size()));
            Config.set(new Config.Values());
            Vec3 beside = AnchorNetwork.besideStatue(level, pos);
            check("Teleport lands beside the statue, not in it", beside.distanceTo(Vec3.atBottomCenterOf(pos.above())) >= 0.9
                    && level.getBlockState(BlockPos.containing(beside)).isAir(), beside.toString());
        });
        now("an anvil's name goes with the anchor", () -> {
            BlockPos at = pos.offset(4, 0, 0);
            ItemStack named = new ItemStack(AFKAnchors.CHUNK_ANCHOR);
            named.set(DataComponents.CUSTOM_NAME, Component.literal("Iron Farm"));
            level.setBlockAndUpdate(at, AFKAnchors.CHUNK_ANCHOR.defaultBlockState());
            AFKAnchors.CHUNK_ANCHOR.setPlacedBy(level, at, level.getBlockState(at), alice, named);
            GlobalPos g = GlobalPos.of(level.dimension(), at);
            ChunkAnchorEntry entry = registry().chunkAnchor(g);
            check("a chunk anchor keeps the name it was given in an anvil", entry != null && "Iron Farm".equals(entry.name()), String.valueOf(entry));
            List<AnchorNetwork.ScrollEntry> lines = AnchorNetwork.scrollEntries(alice);
            check("the scroll shows that name", lines.stream().anyMatch(e -> e.pos().equals(g) && "Iron Farm".equals(e.name())), "");
            check("the scroll carries each owner's id for the face", lines.stream().filter(e -> e.pos().equals(g)).allMatch(e -> e.owner().equals(alice.getUUID())), "");
            AnchorNetwork.ScrollEntry statue = lines.stream().filter(e -> e.pos().equals(where)).findFirst().orElse(null);
            String statueName = registry().afkAnchor(where).name;
            check("the scroll names an AFK Anchor after its statue, unless it has the default name", statue != null
                    && statue.name().equals(statueName.equals(AfkAnchorEntry.DEFAULT_NAME) ? "" : statueName), String.valueOf(statue));
            level.removeBlock(at, false);
            check("the named anchor goes when broken", registry().chunkAnchor(g) == null, "");
        });
        UUID[] id = new UUID[1];
        step("send alice's statue to sleep",
                () -> {
                    id[0] = StatueManager.statue(where).getUUID();
                    registry().stopAfk(server, where, registry().afkAnchor(where).durationTicks);
                },
                () -> sleepers(pos).size() == 2, 400,
                () -> checkSitting(pos, "Farm Guard"));
        step("breaking the anchor",
                () -> {
                    level.removeBlock(pos, false);
                    nether.removeBlock(netherPos, false);
                },
                () -> StatueManager.count() == 0, 40,
                () -> {
                    check("breaking the anchors sends their statues away", StatueManager.count() == 0 && registry().afkAnchor(where) == null
                            && registry().afkAnchor(netherWhere) == null, "");
                    check("breaking the anchor takes its sitting statue away", sleepers(pos).isEmpty(), String.valueOf(sleepers(pos).size()));
                    server.getPlayerList().saveAll();
                    check("no player file for the statue", !Files.exists(server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(id[0] + ".dat")), "");
                });
    }

    private void command(AfkStatuePlayer statue, String command) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withLevel(statue.level()).withPosition(statue.position()), command);
    }

    private void checkUntouched(String by, AfkStatuePlayer statue) {
        check(by + ": the statue does not burn or freeze, has no effect and is unhurt", !statue.isOnFire() && statue.getRemainingFireTicks() <= 0
                && statue.getTicksFrozen() == 0 && statue.getActiveEffects().isEmpty() && statue.getHealth() == statue.getMaxHealth(),
                statue.getRemainingFireTicks() + " " + statue.getTicksFrozen() + " " + statue.getActiveEffects() + " " + statue.getHealth());
    }

    private List<Entity> sleepers(BlockPos pos) {
        return level.getEntities((Entity) null, new AABB(pos).inflate(2), e -> pos.equals(Sleepers.anchorOf(e)));
    }

    /** An asleep anchor has one mannequin with the statue's name, sitting on a seat on top of the block. */
    private void checkSitting(BlockPos pos, String name) {
        List<Entity> found = sleepers(pos);
        Mannequin sitter = (Mannequin) found.stream().filter(e -> e instanceof Mannequin).findFirst().orElse(null);
        check("the asleep statue sits on its anchor", found.size() == 2 && sitter != null && sitter.getVehicle() instanceof Display, String.valueOf(found.size()));
        if (sitter == null) return;
        check("the sitting statue carries the name " + name, sitter.getCustomName() != null && sitter.getCustomName().getString().equals(name),
                String.valueOf(sitter.getCustomName()));
        check("the sitting statue sits on the block's top", Math.abs(sitter.getY() - (pos.getY() + 0.4)) < 0.05, String.valueOf(sitter.getY()));
        check("the sitting statue cannot be hurt", sitter.isInvulnerable(), "");
        check("the sitting statue's name shows only when looked at", !sitter.isCustomNameVisible(), "");
        AfkAnchorEntry entry = registry().afkAnchor(GlobalPos.of(level.dimension(), pos));
        check("the sitting statue wears the awake statue's profile", entry != null
                && sitter.getProfile().partialProfile().id().equals(StatueProfiles.uuid(entry)), String.valueOf(sitter.getProfile().partialProfile().id()));
        // the chunk saves the profile; it must come back whole, the skin included, whatever the statue is called
        GameProfile before = sitter.getProfile().partialProfile();
        GameProfile after = ResolvableProfile.CODEC.encodeStart(NbtOps.INSTANCE, sitter.getProfile())
                .flatMap(tag -> ResolvableProfile.CODEC.parse(NbtOps.INSTANCE, tag)).result()
                .map(ResolvableProfile::partialProfile).orElse(null);
        check("the sitting statue's profile survives saving", after != null && StatueProfiles.isStatue(after)
                && after.properties().get("textures").size() == before.properties().get("textures").size(), after == null ? "lost" : after.name());
    }

    private void setField(Object target, String name, boolean value) {
        try {
            java.lang.reflect.Field field = target.getClass().getDeclaredField(name);
            field.setAccessible(true);
            field.setBoolean(target, value);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private void recipes() {
        now("recipes", () -> {
            ItemStack i = new ItemStack(Items.IRON_INGOT), a = new ItemStack(Items.AMETHYST_SHARD), e = new ItemStack(Items.ENDER_PEARL);
            ItemStack r = new ItemStack(Items.REDSTONE_BLOCK);
            check("iron, amethyst, an ender pearl and redstone give the chunk anchor",
                    craft(3, 3, List.of(i, a, i, a, e, a, i, r, i)).is(AFKAnchors.CHUNK_ANCHOR_ITEM), "");
            ItemStack ab = new ItemStack(Items.AMETHYST_BLOCK), c = new ItemStack(AFKAnchors.CHUNK_ANCHOR_ITEM);
            check("amethyst blocks, ender pearls and a chunk anchor give the greater one",
                    craft(3, 3, List.of(ab, e, ab, e, c, e, ab, e, ab)).is(AFKAnchors.GREATER_CHUNK_ANCHOR_ITEM), "");
            ItemStack d = new ItemStack(Items.DIAMOND), y = new ItemStack(Items.ENDER_EYE), g = new ItemStack(AFKAnchors.GREATER_CHUNK_ANCHOR_ITEM);
            check("diamonds, ender eyes and a greater anchor give the grand one",
                    craft(3, 3, List.of(d, y, d, y, g, y, d, y, d)).is(AFKAnchors.GRAND_CHUNK_ANCHOR_ITEM), "");
            ItemStack clock = new ItemStack(Items.CLOCK), stand = new ItemStack(Items.ARMOR_STAND), o = new ItemStack(Items.OBSIDIAN);
            check("amethyst, a clock, ender pearls, an armor stand and obsidian give the AFK anchor",
                    craft(3, 3, List.of(a, clock, a, e, stand, e, o, o, o)).is(AFKAnchors.AFK_ANCHOR_ITEM), "");
            check("paper, an ink sac and an ender eye give the scroll",
                    craft(3, 1, List.of(new ItemStack(Items.PAPER), new ItemStack(Items.INK_SAC), y)).is(AFKAnchors.OVERVIEW_SCROLL), "");
            check("a book and an amethyst shard give the guide",
                    craft(2, 1, List.of(new ItemStack(Items.BOOK), a)).is(AFKAnchors.GUIDE_BOOK), "");
        });
    }

    private void bookKeys() {
        now("book keys", () -> {
            List<String> missing = GuideBook.BOOK.missingKeys("en_us", "de_de");
            check("book keys in en_us and de_de", missing.isEmpty(), String.join(", ", missing));
        });
    }

    // ------------------------------------------------------------------ helpers

    private AnchorRegistry registry() {
        return AnchorRegistry.get(server);
    }

    private void place(Block block, BlockPos pos, FakePlayer placer) {
        level.setBlockAndUpdate(pos, block.defaultBlockState());
        block.setPlacedBy(level, pos, level.getBlockState(pos), placer, new ItemStack(block));
    }

    /** Through the item, as a player would: the limit check runs. */
    private InteractionResult placeByItem(Item item, BlockPos pos, FakePlayer placer) {
        ItemStack stack = new ItemStack(item);
        placer.setItemInHand(InteractionHand.MAIN_HAND, stack);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos.below()), Direction.UP, pos.below(), false);
        return ((net.minecraft.world.item.BlockItem) item).place(new BlockPlaceContext(placer, InteractionHand.MAIN_HAND, stack, hit));
    }

    private ItemStack craft(int width, int height, List<ItemStack> items) {
        CraftingInput grid = CraftingInput.of(width, height, items);
        return server.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, level)
                .map(h -> h.value().assemble(grid)).orElse(ItemStack.EMPTY);
    }

    private static void setField(Object target, String name, int value) {
        try {
            java.lang.reflect.Field field = target.getClass().getDeclaredField(name);
            field.setAccessible(true);
            field.setInt(target, value);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private BlockPos platform() {
        if (slot == SLOTS) throw new IllegalStateException("more platforms than SLOTS");
        BlockPos pos = new BlockPos(32 * slot++ + 8, Y, 8);
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                level.setBlockAndUpdate(pos.offset(dx, -1, dz), Blocks.STONE.defaultBlockState());
                for (int dy = 0; dy < 4; dy++) level.removeBlock(pos.offset(dx, dy, dz), false);
            }
        }
        return pos;
    }

    private void check(String what, boolean ok, String detail) {
        checks++;
        if (!ok) failures++;
        lines.add((ok ? "ok   " : "FAIL ") + what + (detail.isEmpty() ? "" : " (" + detail + ")"));
    }
}
