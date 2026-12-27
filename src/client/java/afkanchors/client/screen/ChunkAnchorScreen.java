package afkanchors.client.screen;

import afkanchors.net.AnchorNetwork;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.ChunkPos;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * A Chunk Anchor's map: its square of chunks, each a picture of the land seen from above, the ones it loads outlined
 * and tinted in teal, the ones other anchors load outlined thinly in teal, the anchor's own chunk marked in the middle. A click loads or unloads
 * a chunk; All and None do it for the whole square. Opened from afar through the scroll, the pictures are missing
 * where the client has no chunk data and the cells are plain.
 */
public class ChunkAnchorScreen extends Screen {
    private static final int WIDTH = 300, HEIGHT = 226, PAD = 8, OWNER_Y = 26;
    private static final int GRID_X = PAD, GRID_Y = 40, GRID_SIZE = 176, CELL = 34, TILE = 32;
    private static final int SIDE_X = GRID_X + GRID_SIZE + 8, SIDE_W = WIDTH - PAD - SIDE_X, LINE = 11;
    private static final int BUTTON_H = 11;

    private final AnchorNetwork.OpenChunkAnchor open;
    private final int size;
    private final ChunkPos centre;
    private final Set<Long> enabled = new HashSet<>();
    private final Set<Long> others = new HashSet<>();
    private final List<ChunkTile> tiles = new ArrayList<>();
    private int left, top, gridLeft, gridTop;

    public ChunkAnchorScreen(AnchorNetwork.OpenChunkAnchor open) {
        super(Component.translatable("gui.afkanchors.chunk.title"));
        this.open = open;
        size = 2 * open.radius() + 1;
        centre = ChunkPos.containing(open.pos().pos());
        enabled.addAll(open.enabled());
        others.addAll(open.others());
    }

    @Override
    protected void init() {
        left = (width - WIDTH) / 2;
        top = (height - HEIGHT) / 2;
        int gridPixels = size * CELL - 2;
        gridLeft = left + GRID_X + (GRID_SIZE - gridPixels) / 2;
        gridTop = top + GRID_Y + (GRID_SIZE - gridPixels) / 2;
        closeTiles();
        boolean here = minecraft.level != null && minecraft.level.dimension() == open.pos().dimension();
        for (int i = 0; i < size * size; i++) {
            tiles.add(here ? ChunkTile.of(minecraft.level, chunkAt(i), open.pos().pos().getY()) : null);
        }
    }

    /** The server's answer to a toggle. */
    public void accept(AnchorNetwork.ChunkAnchorUpdate update) {
        if (!update.pos().equals(open.pos())) return;
        enabled.clear();
        enabled.addAll(update.enabled());
        others.clear();
        others.addAll(update.others());
    }

    public boolean shows(net.minecraft.core.GlobalPos pos) {
        return open.pos().equals(pos);
    }

    private ChunkPos chunkAt(int cell) {
        return new ChunkPos(centre.x() - open.radius() + cell % size, centre.z() - open.radius() + cell / size);
    }

    private int cellAt(double mouseX, double mouseY) {
        for (int i = 0; i < size * size; i++) {
            if (AnchorUi.over(mouseX, mouseY, cellX(i), cellY(i), TILE, TILE)) return i;
        }
        return -1;
    }

    private int cellX(int cell) {
        return gridLeft + (cell % size) * CELL;
    }

    private int cellY(int cell) {
        return gridTop + (cell / size) * CELL;
    }

    private void toggle(int cell) {
        if (!open.editable()) return;
        ClientPlayNetworking.send(new AnchorNetwork.ToggleChunk(open.pos(), chunkAt(cell), open.remote()));
    }

    private void setAll(boolean on) {
        if (!open.editable()) return;
        for (int i = 0; i < size * size; i++) {
            if (enabled.contains(chunkAt(i).pack()) != on) toggle(i);
        }
    }

    // ---- input ---------------------------------------------------------------------------------------------------

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            int cell = cellAt(event.x(), event.y());
            if (cell >= 0) {
                toggle(cell);
                return true;
            }
            if (open.editable()) {
                if (AnchorUi.over(event.x(), event.y(), left + SIDE_X, allY(), SIDE_W, BUTTON_H)) {
                    setAll(true);
                    return true;
                }
                if (AnchorUi.over(event.x(), event.y(), left + SIDE_X, noneY(), SIDE_W, BUTTON_H)) {
                    setAll(false);
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    /** The inventory key (E) closes the map, as it closes a chest. */
    @Override
    public boolean keyPressed(KeyEvent event) {
        if (minecraft.options.keyInventory.matches(event)) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void onClose() {
        closeTiles();
        super.onClose();
    }

    @Override
    public void removed() {
        closeTiles();
        super.removed();
    }

    private void closeTiles() {
        for (ChunkTile tile : tiles) if (tile != null) tile.close();
        tiles.clear();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ---- drawing -------------------------------------------------------------------------------------------------

    private int allY() {
        return top + GRID_Y + 5 * LINE + 2;
    }

    private int noneY() {
        return allY() + BUTTON_H + 4;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(g, mouseX, mouseY, partialTick);
        AnchorUi.stone(g, left, top, WIDTH, HEIGHT);
        AnchorUi.recess(g, left + GRID_X, top + GRID_Y, GRID_SIZE, GRID_SIZE);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(g, mouseX, mouseY, partialTick);
        AnchorUi.header(g, font, left, top, title);
        int hovered = cellAt(mouseX, mouseY);
        boolean anyMissing = false;
        for (int i = 0; i < size * size; i++) {
            int x = cellX(i), y = cellY(i);
            ChunkTile tile = tiles.get(i);
            if (tile != null) tile.draw(g, x, y, TILE);
            else {
                g.fill(x, y, x + TILE, y + TILE, AnchorUi.STONE_LINE);
                AnchorUi.centred(g, font, Component.literal("?"), x + TILE / 2, y + TILE / 2 - 4, AnchorUi.SOFT);
                anyMissing = true;
            }
            long key = chunkAt(i).pack();
            if (enabled.contains(key)) {
                g.fill(x, y, x + TILE, y + TILE, 0x403FC9C2);
                outline(g, x, y, TILE, 2, AnchorUi.TIDE);
            } else if (others.contains(key)) {
                outline(g, x, y, TILE, 1, AnchorUi.TIDE);
            }
            if (i == size * size / 2) g.fill(x + TILE / 2 - 2, y + TILE / 2 - 2, x + TILE / 2 + 2, y + TILE / 2 + 2, AnchorUi.TIDE_BRIGHT);
            if (i == hovered) outline(g, x - 1, y - 1, TILE + 2, 1, AnchorUi.BONE_LIGHT);
        }
        if (hovered >= 0) {
            ChunkPos chunk = chunkAt(hovered);
            g.setTooltipForNextFrame(font, Component.literal(chunk.x() + ", " + chunk.z()), mouseX, mouseY);
        }
        // the owner, where the AFK Anchor shows it
        g.text(font, Component.translatable("gui.afkanchors.chunk.owner"), left + PAD, top + OWNER_Y + 2, AnchorUi.LABEL, false);
        g.text(font, open.ownerName().isEmpty() ? Component.translatable("gui.afkanchors.scroll.nobody") : Component.literal(open.ownerName()),
                left + PAD + font.width(Component.translatable("gui.afkanchors.chunk.owner")) + 9, top + OWNER_Y + 2, AnchorUi.TITLE, false);
        if (!open.editable()) {
            Component readonly = Component.translatable("gui.afkanchors.readonly");
            g.text(font, readonly, left + WIDTH - PAD - 2 - font.width(readonly), top + 10, AnchorUi.WARN, false);
        }
        // the side: how big, how many, the legend, the buttons
        int x = left + SIDE_X, y = top + GRID_Y;
        g.text(font, Component.translatable("gui.afkanchors.chunk.size", size, size), x, y, AnchorUi.LABEL, false);
        g.text(font, Component.translatable("gui.afkanchors.chunk.loaded", enabled.size(), size * size), x, y + LINE, AnchorUi.TITLE, false);
        int ly = y + 2 * LINE + 6;
        g.fill(x, ly, x + 9, ly + 9, 0x403FC9C2);
        outline(g, x, ly, 9, 2, AnchorUi.TIDE);
        g.text(font, Component.translatable("gui.afkanchors.chunk.legend.mine"), x + 13, ly + 1, AnchorUi.SOFT, false);
        outline(g, x, ly + LINE + 2, 9, 1, AnchorUi.TIDE);
        g.text(font, Component.translatable("gui.afkanchors.chunk.legend.others"), x + 13, ly + LINE + 3, AnchorUi.SOFT, false);
        if (open.editable()) {
            AnchorUi.button(g, font, x, allY(), SIDE_W, BUTTON_H, Component.translatable("gui.afkanchors.chunk.all"), false,
                    AnchorUi.over(mouseX, mouseY, x, allY(), SIDE_W, BUTTON_H), true);
            AnchorUi.button(g, font, x, noneY(), SIDE_W, BUTTON_H, Component.translatable("gui.afkanchors.chunk.none"), false,
                    AnchorUi.over(mouseX, mouseY, x, noneY(), SIDE_W, BUTTON_H), true);
        }
        if (anyMissing) {
            g.textWithWordWrap(font, Component.translatable("gui.afkanchors.chunk.far"), x, top + GRID_Y + GRID_SIZE - 3 * LINE, SIDE_W, AnchorUi.SOFT);
        }
    }

    private static void outline(GuiGraphicsExtractor g, int x, int y, int size, int thickness, int colour) {
        g.fill(x, y, x + size, y + thickness, colour);
        g.fill(x, y + size - thickness, x + size, y + size, colour);
        g.fill(x, y, x + thickness, y + size, colour);
        g.fill(x + size - thickness, y, x + size, y + size, colour);
    }

    // ---- for the dev screenshots ---------------------------------------------------------------------------------

    public double[] devCellCentre(int cell) {
        return new double[]{cellX(cell) + TILE / 2.0, cellY(cell) + TILE / 2.0};
    }
}
