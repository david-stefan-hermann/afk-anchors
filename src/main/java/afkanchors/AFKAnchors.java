package afkanchors;

import afkanchors.anchor.AfkAnchorBlock;
import afkanchors.anchor.AfkAnchorBlockEntity;
import afkanchors.anchor.AnchorBlockItem;
import afkanchors.anchor.AnchorKind;
import afkanchors.anchor.ChunkAnchorBlock;
import afkanchors.anchor.ChunkAnchorBlockEntity;
import afkanchors.chunk.ChunkTickets;
import afkanchors.scroll.OverviewScrollItem;
import afkanchors.net.AnchorNetwork;
import bcf.guidebook.GuideBookItem;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.function.Function;

/**
 * AFK Anchors: Chunk Anchors keep chunks loaded and ticking without a player (no mobs spawn there), AFK Anchors
 * put a statue of the owner into the world that counts as a player (mobs spawn and despawn around it, chunks load
 * around it), and the Overview Scroll lists every anchor on the server.
 */
public final class AFKAnchors implements ModInitializer {
    public static final String MOD_ID = "afkanchors";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    /** Loads a chunk: the one it stands in, or any of a square around it chosen on its map. Three sizes. */
    public static final Block CHUNK_ANCHOR = block("chunk_anchor", props -> new ChunkAnchorBlock(anchorProps(props), 0));
    public static final Block GREATER_CHUNK_ANCHOR = block("greater_chunk_anchor", props -> new ChunkAnchorBlock(anchorProps(props), 1));
    public static final Block GRAND_CHUNK_ANCHOR = block("grand_chunk_anchor", props -> new ChunkAnchorBlock(anchorProps(props), 2));

    /** Stands a statue of its owner into the world, which counts as a player. */
    public static final Block AFK_ANCHOR = block("afk_anchor", props -> new AfkAnchorBlock(anchorProps(props).mapColor(MapColor.COLOR_ORANGE)));

    public static final BlockEntityType<ChunkAnchorBlockEntity> CHUNK_ANCHOR_ENTITY = Registry.register(
            BuiltInRegistries.BLOCK_ENTITY_TYPE, id("chunk_anchor"),
            FabricBlockEntityTypeBuilder.create(ChunkAnchorBlockEntity::new, CHUNK_ANCHOR, GREATER_CHUNK_ANCHOR, GRAND_CHUNK_ANCHOR).build());
    public static final BlockEntityType<AfkAnchorBlockEntity> AFK_ANCHOR_ENTITY = Registry.register(
            BuiltInRegistries.BLOCK_ENTITY_TYPE, id("afk_anchor"),
            FabricBlockEntityTypeBuilder.create(AfkAnchorBlockEntity::new, AFK_ANCHOR).build());

    /** Everything the mod adds in one book. */
    public static final Item GUIDE_BOOK = item("guide_book", props -> new GuideBookItem(props.stacksTo(1), GuideBook.BOOK));
    public static final Item CHUNK_ANCHOR_ITEM = item("chunk_anchor",
            props -> new AnchorBlockItem(CHUNK_ANCHOR, props.useBlockDescriptionPrefix(), AnchorKind.CHUNK));
    public static final Item GREATER_CHUNK_ANCHOR_ITEM = item("greater_chunk_anchor",
            props -> new AnchorBlockItem(GREATER_CHUNK_ANCHOR, props.useBlockDescriptionPrefix(), AnchorKind.CHUNK));
    public static final Item GRAND_CHUNK_ANCHOR_ITEM = item("grand_chunk_anchor",
            props -> new AnchorBlockItem(GRAND_CHUNK_ANCHOR, props.useBlockDescriptionPrefix(), AnchorKind.CHUNK));
    public static final Item AFK_ANCHOR_ITEM = item("afk_anchor",
            props -> new AnchorBlockItem(AFK_ANCHOR, props.useBlockDescriptionPrefix(), AnchorKind.AFK));
    /** Lists every anchor on the server, with a way there and to its settings. */
    public static final Item OVERVIEW_SCROLL = item("overview_scroll", props -> new OverviewScrollItem(props.stacksTo(1)));

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }

    @Override
    public void onInitialize() {
        Config.load();
        ChunkTickets.register();
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, id("main"), FabricCreativeModeTab.builder()
                .icon(() -> new ItemStack(GREATER_CHUNK_ANCHOR_ITEM))
                .title(Component.translatable("itemGroup." + MOD_ID))
                .displayItems((params, out) -> {
                    out.accept(GUIDE_BOOK);
                    out.accept(CHUNK_ANCHOR_ITEM);
                    out.accept(GREATER_CHUNK_ANCHOR_ITEM);
                    out.accept(GRAND_CHUNK_ANCHOR_ITEM);
                    out.accept(AFK_ANCHOR_ITEM);
                    out.accept(OVERVIEW_SCROLL);
                })
                .build());
        AnchorNetwork.register();
        AnchorEvents.register();
        DevHooks.initServer();
        DevSelfTest.register();
    }

    /** Heavy, needs a pickaxe, pistons leave it alone: an anchor is not something to shove around. */
    private static BlockBehaviour.Properties anchorProps(BlockBehaviour.Properties props) {
        return props.mapColor(MapColor.COLOR_BLUE).strength(3.5f, 1200.0f).sound(BlockSoundSets.LODESTONE)
                .requiresCorrectToolForDrops().pushReaction(PushReaction.IMMOVEABLE);
    }

    private static Block block(String name, Function<BlockBehaviour.Properties, Block> factory) {
        Identifier id = id(name);
        return Registry.register(BuiltInRegistries.BLOCK, id,
                factory.apply(BlockBehaviour.Properties.of().setId(ResourceKey.create(Registries.BLOCK, id))));
    }

    private static Item item(String name, Function<Item.Properties, Item> factory) {
        Identifier id = id(name);
        return Registry.register(BuiltInRegistries.ITEM, id, factory.apply(new Item.Properties().setId(ResourceKey.create(Registries.ITEM, id))));
    }
}
