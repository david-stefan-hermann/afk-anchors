package afkanchors.client.screen;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** The anchors' screens in one look: dark stone panels, bone plaques, and the mod's teal where something is lit. */
public final class AnchorUi {
    public static final int PANEL = 0xFF2C2933, PANEL_LIGHT = 0xFF4B4655, PANEL_SHADOW = 0xFF16141B, EDGE = 0xFF0C0B0F;
    public static final int SLOT = 0xFF1A181F, SLOT_LIGHT = 0xFF57515F, SLOT_SHADOW = 0xFF0E0D12;
    public static final int TITLE = 0xFFE6DCC8, LABEL = 0xFFB9AEC8, SOFT = 0xFF8E859A, WARN = 0xFFFF8A7A;
    public static final int STONE = 0xFF1A181F, STONE_DARK = 0xFF121016, STONE_LINE = 0xFF3A3542, STONE_DEEP = 0xFF0A090C;
    public static final int BONE = 0xFFE6DCC8, BONE_DARK = 0xFFC9BDA3, BONE_EDGE = 0xFFA59C88, BONE_LIGHT = 0xFFF1ECDF;
    public static final int INK = 0xFF2C2933;
    /** The tide: the mod's teal, lit, dark and deep, and bright where it glints. */
    public static final int TIDE = 0xFF3FC9C2, TIDE_DARK = 0xFF177A78, TIDE_DEEP = 0xFF0E4A49, TIDE_BRIGHT = 0xFF8EF2EA;
    /** Chunks other anchors hold, and the amber of a statue that is awake. */
    public static final int OTHERS = 0xFF8A8596, AWAKE = 0xFFF2C23B, AWAKE_DARK = 0xFFB07A1C;
    public static final int HEADER_H = 20;

    private AnchorUi() {
    }

    /** A wall of dark stone bricks (courses every 10, joints every 20, offset course by course) in a chiselled frame. */
    public static void stone(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, EDGE);
        g.fill(x + 3, y + 3, x + w - 3, y + h - 3, STONE);
        for (int row = 0; (row + 1) * 10 < h - 3; row++) {
            int top = y + 3 + row * 10;
            g.fill(x + 3, top + 9, x + w - 3, top + 10, STONE_DARK);
            for (int joint = (row % 2) * 10; joint < w - 6; joint += 20) {
                g.fill(x + 3 + joint, top, x + 4 + joint, top + 9, STONE_DARK);
            }
        }
        frame(g, x, y, w, h);
    }

    private static void ring(GuiGraphicsExtractor g, int x, int y, int w, int h, int inset, int colour) {
        g.fill(x + inset, y + inset, x + w - inset, y + inset + 1, colour);
        g.fill(x + inset, y + h - inset - 1, x + w - inset, y + h - inset, colour);
        g.fill(x + inset, y + inset, x + inset + 1, y + h - inset, colour);
        g.fill(x + w - inset - 1, y + inset, x + w - inset, y + h - inset, colour);
    }

    /** The chiselled frame of a stone wall: a bevel lit from the top left, a groove inside it, carved corner blocks. */
    public static void frame(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        ring(g, x, y, w, h, 1, PANEL_LIGHT);
        ring(g, x, y, w, h, 2, PANEL);
        g.fill(x + 1, y + h - 3, x + w - 1, y + h - 1, PANEL_SHADOW);
        g.fill(x + w - 3, y + 1, x + w - 1, y + h - 1, PANEL_SHADOW);
        ring(g, x, y, w, h, 3, STONE_DEEP);
        ring(g, x, y, w, h, 4, PANEL_LIGHT);
        for (int[] c : new int[][]{{x, y}, {x + w - 9, y}, {x, y + h - 9}, {x + w - 9, y + h - 9}}) {
            g.fill(c[0], c[1], c[0] + 9, c[1] + 9, EDGE);
            g.fill(c[0] + 1, c[1] + 1, c[0] + 8, c[1] + 8, PANEL_LIGHT);
            g.fill(c[0] + 2, c[1] + 2, c[0] + 8, c[1] + 8, PANEL);
            g.fill(c[0] + 3, c[1] + 3, c[0] + 6, c[1] + 6, STONE_DEEP);
            g.fill(c[0] + 4, c[1] + 4, c[0] + 5, c[1] + 5, TIDE_DARK);
        }
    }

    /** A sunken box whose inside starts at {@code x + 1, y + 1}. */
    public static void sunken(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, SLOT);
        g.fill(x, y, x + w, y + 1, SLOT_SHADOW);
        g.fill(x, y, x + 1, y + h, SLOT_SHADOW);
        g.fill(x, y + h - 1, x + w, y + h, SLOT_LIGHT);
        g.fill(x + w - 1, y, x + w, y + h, SLOT_LIGHT);
    }

    /** A dark box let into the stone, outlined in lighter stone. */
    public static void recess(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, STONE_LINE);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, SLOT_SHADOW);
    }

    /** A bone plaque (teal when selected, greyed when off) with a shadow below. */
    public static void plaque(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean selected, boolean hovered, boolean enabled) {
        int top, bottom, edge;
        if (!enabled) {
            top = PANEL_LIGHT;
            bottom = PANEL;
            edge = PANEL_SHADOW;
        } else if (selected) {
            top = hovered ? TIDE_BRIGHT : TIDE;
            bottom = TIDE_DARK;
            edge = TIDE_DEEP;
        } else {
            top = hovered ? BONE_LIGHT : BONE;
            bottom = hovered ? BONE : BONE_DARK;
            edge = BONE_EDGE;
        }
        g.fill(x, y + h, x + w, y + h + 1, EDGE);
        g.fill(x, y, x + w, y + h / 2, top);
        g.fill(x, y + h / 2, x + w, y + h - 1, bottom);
        g.fill(x, y + h - 1, x + w, y + h, edge);
    }

    /** A plaque with a word on it, centred, in ink without a shadow (a shadow smears dark letters on a light plaque). */
    public static void button(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h, Component text, boolean selected, boolean hovered, boolean enabled) {
        plaque(g, x, y, w, h, selected, hovered, enabled);
        int colour = !enabled ? 0xFF8E8798 : selected ? 0xFF062222 : INK;
        centred(g, font, text, x + w / 2, y + (h - 7) / 2, colour);
    }

    /** Text centred on {@code centreX}, without a shadow. */
    public static void centred(GuiGraphicsExtractor g, Font font, Component text, int centreX, int y, int colour) {
        g.text(font, text, centreX - font.width(text) / 2, y, colour, false);
    }

    /**
     * The statue's state as a plaque that is also its switch: amber while awake, dark stone while asleep; lighter
     * under the mouse.
     */
    public static void state(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h, Component text, boolean awake, boolean hovered, boolean enabled) {
        int top = awake ? (hovered && enabled ? 0xFFF7D46A : AWAKE) : (hovered && enabled ? 0xFF5A5466 : PANEL_LIGHT);
        int bottom = awake ? AWAKE_DARK : PANEL;
        int edge = awake ? 0xFF6E4A10 : PANEL_SHADOW;
        g.fill(x, y + h, x + w, y + h + 1, EDGE);
        g.fill(x, y, x + w, y + h / 2, top);
        g.fill(x, y + h / 2, x + w, y + h - 1, bottom);
        g.fill(x, y + h - 1, x + w, y + h, edge);
        // the lamp: lit while awake
        int lamp = awake ? 0xFFFFF4C8 : STONE_DEEP;
        g.fill(x + 4, y + (h - 6) / 2, x + 10, y + (h - 6) / 2 + 6, awake ? 0xFF6E4A10 : EDGE);
        g.fill(x + 5, y + (h - 6) / 2 + 1, x + 9, y + (h - 6) / 2 + 5, lamp);
        g.text(font, text, x + 14, y + (h - 7) / 2, awake ? 0xFF2A1C04 : BONE, false);
    }

    /** The mod's anchor, 12 × 12 pixels: a ring, a shank with its stock, two flukes. */
    public static void anchor(GuiGraphicsExtractor g, int x, int y) {
        g.fill(x + 5, y, x + 7, y + 1, TIDE_BRIGHT);        // the ring
        g.fill(x + 4, y + 1, x + 5, y + 2, TIDE_BRIGHT);
        g.fill(x + 7, y + 1, x + 8, y + 2, TIDE_BRIGHT);
        g.fill(x + 5, y + 2, x + 7, y + 3, TIDE);
        g.fill(x + 3, y + 4, x + 9, y + 5, TIDE);           // the stock
        g.fill(x + 5, y + 3, x + 7, y + 11, TIDE);          // the shank
        g.fill(x + 1, y + 7, x + 2, y + 9, TIDE);           // the arms
        g.fill(x + 10, y + 7, x + 11, y + 9, TIDE);
        g.fill(x + 2, y + 9, x + 4, y + 10, TIDE);
        g.fill(x + 8, y + 9, x + 10, y + 10, TIDE);
        g.fill(x + 3, y + 10, x + 5, y + 11, TIDE);
        g.fill(x + 7, y + 10, x + 9, y + 11, TIDE);
        g.fill(x + 1, y + 6, x + 2, y + 7, TIDE_BRIGHT);    // the flukes' tips
        g.fill(x + 10, y + 6, x + 11, y + 7, TIDE_BRIGHT);
        g.fill(x + 5, y + 11, x + 7, y + 12, TIDE_DARK);    // the crown
    }

    /** A pencil, 8 × 8 pixels, for renaming: bone body, teal end, dark point; lighter under the mouse. */
    public static void pencil(GuiGraphicsExtractor g, int x, int y, boolean hovered) {
        int body = hovered ? BONE_LIGHT : BONE, end = hovered ? TIDE_BRIGHT : TIDE;
        String[] rows = {
                "......ee",
                ".....bbe",
                "....bbb.",
                "...bbb..",
                "..bbb...",
                ".wbb....",
                ".ww.....",
                "k.......",
        };
        pixels(g, x, y, rows, ch -> switch (ch) {
            case 'b' -> body;
            case 'e' -> end;
            case 'w' -> BONE_EDGE;
            default -> STONE_DEEP;
        });
    }

    /** A tick, 8 × 8 pixels, for OK. */
    public static void tick(GuiGraphicsExtractor g, int x, int y, boolean hovered) {
        int colour = hovered ? TIDE_BRIGHT : TIDE;
        String[] rows = {
                ".......t",
                "......tt",
                ".....tt.",
                "t...tt..",
                "tt.tt...",
                ".ttt....",
                "..t.....",
                "........",
        };
        pixels(g, x, y, rows, ch -> colour);
    }

    private static void pixels(GuiGraphicsExtractor g, int x, int y, String[] rows, java.util.function.IntUnaryOperator colour) {
        for (int row = 0; row < rows.length; row++) {
            for (int col = 0; col < rows[row].length(); col++) {
                char ch = rows[row].charAt(col);
                if (ch != '.') g.fill(x + col, y + row, x + col + 1, y + row + 1, colour.applyAsInt(ch));
            }
        }
    }

    /** The title of an anchor screen: the anchor and the title at the top of its panel. */
    public static void header(GuiGraphicsExtractor g, Font font, int x, int y, Component title) {
        anchor(g, x + 10, y + 8);
        g.text(font, title, x + 27, y + 10, TITLE, false);
    }

    public static boolean over(double mouseX, double mouseY, int x, int y, int w, int h) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }

    /** Ticks as "7h 59m", for the scroll's narrow column. */
    public static Component shortTime(long ticks) {
        long hours = ticks / (20L * 3600), minutes = (ticks / (20L * 60)) % 60;
        return Component.translatable("gui.afkanchors.scroll.time", hours, minutes);
    }

    /** Ticks as "7 h 59 min", or "no time limit" for the infinite. */
    public static Component time(long ticks) {
        if (ticks < 0) return Component.translatable("gui.afkanchors.afk.unlimited");
        long hours = ticks / (20L * 3600), minutes = (ticks / (20L * 60)) % 60;
        return Component.translatable("gui.afkanchors.afk.time", hours, minutes);
    }
}
