package afkanchors;

import bcf.guidebook.Book;
import bcf.guidebook.BookTheme;
import bcf.guidebook.Chapter;
import bcf.guidebook.Section;
import bcf.guidebook.Section.Break;
import bcf.guidebook.Section.Heading;
import bcf.guidebook.Section.ItemLine;
import bcf.guidebook.Section.Note;
import bcf.guidebook.Section.Quote;
import bcf.guidebook.Section.Text;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;

/**
 * The content of the guide book, as data: chapters of sections, which the screen of bcf-guide-book-lib wraps and
 * breaks into pages. Texts are translation keys {@code afkanchors.book.<key>} in the language files; the self-test
 * checks every key the book uses against both of them. Numbers come from the server's settings (Config.shown).
 */
public final class GuideBook {
    /** The anchors' dark stone with the tide's teal, the page a warm bone. */
    public static final Book BOOK = Book.of(AFKAnchors.MOD_ID, BookTheme.builder()
            .panel(0xFF2C2933, 0xFF4B4655, 0xFF16141B).tabs(0xFF221F28, 0xFF177A78)
            .page(0xFFF1ECDF, 0xFFC4BBA6).ink(0xFF2C2933, 0xFF177A78, 0xFF26222B, 0xFF6B6474)
            .slots(0xFFE6DFCF, 0xFFA59C88, 0xFF3FC9C2)
            .buttons(0xFF177A78, 0xFF3FC9C2, 0xFF77727D, 0xFF0C0B0F, 0xFF8EF2EA, 0xFF0E4A49, 0xFFFFFFFF, 0xFFC9C3CF)
            .build(), GuideBook::chapters);

    private GuideBook() {
    }

    public static String key(String name) {
        return BOOK.key(name);
    }

    /** A limit as the book says it: the number, or "no limit". */
    private static Object limit(int limit) {
        return limit > 0 ? String.valueOf(limit) : Component.translatable(key("config.unlimited"));
    }

    /** Built when the book opens: item stacks need the registries. */
    public static List<Chapter> chapters() {
        Config.Shown shown = Config.shown();
        ItemStack chunk = new ItemStack(AFKAnchors.CHUNK_ANCHOR_ITEM), greater = new ItemStack(AFKAnchors.GREATER_CHUNK_ANCHOR_ITEM);
        ItemStack grand = new ItemStack(AFKAnchors.GRAND_CHUNK_ANCHOR_ITEM), afk = new ItemStack(AFKAnchors.AFK_ANCHOR_ITEM);
        ItemStack scroll = new ItemStack(AFKAnchors.OVERVIEW_SCROLL);
        Object hours = shown.defaultActiveHours() > 0 ? String.valueOf(shown.defaultActiveHours()) : Component.translatable(key("config.forever"));
        List<Section> scrollUse = new java.util.ArrayList<>(List.of(new Heading(key("heading.use")), new Text(key("scroll.use"))));
        scrollUse.add(new ItemLine(List.of(new ItemStack(Items.ENDER_PEARL)), key(shown.scrollTeleport() ? "scroll.teleport" : "scroll.teleport_off")));
        scrollUse.add(new ItemLine(List.of(new ItemStack(Items.WRITABLE_BOOK)), key(shown.scrollEdit() ? "scroll.edit" : "scroll.edit_off")));
        scrollUse.add(new Note(key(shown.scrollShowsAll() ? "scroll.all" : "scroll.own")));
        List<Section> scrollChapter = new java.util.ArrayList<>(List.of(new Text(key("scroll.text")), new Quote(key("scroll.motto")),
                new Heading(key("heading.crafting")), BOOK.recipe("overview_scroll"), new Text(key("scroll.recipe")), new Break()));
        scrollChapter.addAll(scrollUse);
        return List.of(
                new Chapter(key("start"), new ItemStack(AFKAnchors.GUIDE_BOOK), Chapter.Side.RIGHT, List.of(
                        new Text(key("start.text")), new Quote(key("start.motto")),
                        new Heading(key("heading.steps")),
                        new ItemLine(List.of(chunk), key("start.step1")),
                        new ItemLine(List.of(afk), key("start.step2")),
                        new ItemLine(List.of(scroll), key("start.step3")),
                        new Heading(key("heading.crafting")), BOOK.recipe("guide_book"),
                        new Text(key("start.recipe")))),
                new Chapter(key("chunk"), greater, Chapter.Side.LEFT, List.of(
                        new Text(key("chunk.text")), new Quote(key("chunk.motto")),
                        new Heading(key("heading.crafting")), BOOK.recipe("chunk_anchor"),
                        new Text(key("chunk.recipe")),
                        new Break(),
                        new Heading(key("heading.sizes")),
                        new ItemLine(List.of(chunk), key("chunk.small"), 1, 1),
                        new ItemLine(List.of(greater), key("chunk.greater"), 3, 3),
                        new ItemLine(List.of(grand), key("chunk.grand"), 5, 5),
                        new Break(),
                        BOOK.recipe("greater_chunk_anchor"), new Text(key("chunk.greater_recipe")),
                        BOOK.recipe("grand_chunk_anchor"), new Text(key("chunk.grand_recipe")),
                        new Break(),
                        new Heading(key("heading.use")),
                        new Text(key("chunk.use")),
                        new Text(key("chunk.ticks")),
                        new Note(key("chunk.limit"), limit(shown.maxChunkAnchors())))),
                new Chapter(key("afk"), afk, Chapter.Side.LEFT, List.of(
                        new Text(key("afk.text")), new Quote(key("afk.motto")),
                        new Heading(key("heading.crafting")), BOOK.recipe("afk_anchor"),
                        new Text(key("afk.recipe")),
                        new Break(),
                        new Heading(key("heading.use")),
                        new Text(key("afk.use")),
                        new ItemLine(List.of(new ItemStack(Items.ZOMBIE_HEAD)), key("afk.spawning")),
                        new ItemLine(List.of(new ItemStack(Items.TOTEM_OF_UNDYING)), key("afk.safe")),
                        new Break(),
                        new Heading(key("heading.time")),
                        new Text(key("afk.time"), hours),
                        new ItemLine(List.of(new ItemStack(Items.CLOCK)), key("afk.presets")),
                        new ItemLine(List.of(new ItemStack(Items.ARMOR_STAND)), key("afk.asleep")),
                        new ItemLine(List.of(new ItemStack(Items.NAME_TAG)), key("afk.look")),
                        new ItemLine(List.of(new ItemStack(Items.STRAW_BED)), key("afk.sleep")),
                        new Note(key("afk.limit"), limit(shown.maxAfkAnchors())))),
                new Chapter(key("scroll"), scroll, Chapter.Side.LEFT, scrollChapter),
                new Chapter(key("config"), new ItemStack(Items.COMPARATOR), Chapter.Side.RIGHT, List.of(
                        new Text(key("config.text")),
                        new ItemLine(List.of(chunk), key("config.max_chunk"), limit(shown.maxChunkAnchors())),
                        new ItemLine(List.of(afk), key("config.max_afk"), limit(shown.maxAfkAnchors())),
                        new ItemLine(List.of(new ItemStack(Items.CLOCK)), key("config.hours"), hours),
                        new ItemLine(List.of(scroll), key("config.scroll")))));
    }
}
