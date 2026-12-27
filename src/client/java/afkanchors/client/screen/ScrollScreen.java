package afkanchors.client.screen;

import afkanchors.AFKAnchors;
import afkanchors.net.AnchorNetwork;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.Level;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The Overview Scroll: every anchor the server lets the reader see, one line each with the anchor's item, its owner's
 * face (the name shows under the mouse), the anchor's name (the one it was given, else its block's), its position (in
 * its dimension's colour: green, red, purple) and what it is doing, and at the end of the line Teleport and Edit, as
 * far as the server allows them. Text cut short shows in full under the mouse. Teleport puts the reader onto the
 * anchor; Edit opens the anchor's own screen from wherever the reader stands.
 */
public class ScrollScreen extends Screen {
    private static final int WIDTH = 420, HEIGHT = 204, PAD = 8;
    private static final int ROWS = 11, ROW_H = 14, LIST_TOP = 24, ICON = 12, FACE = 8;
    /** Inside the list: 5 pixels in from its edges, columns 4 apart. */
    private static final int ICON_X = PAD + 6, FACE_X = ICON_X + ICON + 5, NAME_X = FACE_X + FACE + 6, NAME_W = 104,
            POS_X = NAME_X + NAME_W + 4, POS_W = 84, STATE_X = POS_X + POS_W + 4;
    private static final int TELEPORT_W = 50, EDIT_W = 38, BUTTON_H = 11, PAGER_Y = LIST_TOP + ROWS * ROW_H + 6, PAGER_BUTTON_W = 15;
    /** The coordinates' colour by dimension: grass, netherrack, the End's purple; anything else in the labels' grey. */
    private static final int OVERWORLD = 0xFF7FCB5B, NETHER = 0xFFE5604A, END = 0xFFC79AF2;

    /** One profile per owner's name, so the skin cache sees the same key every frame. */
    private final Map<String, ResolvableProfile> profiles = new HashMap<>();
    private List<AnchorNetwork.ScrollEntry> entries;
    private boolean canTeleport, canEdit;
    private int page;
    private int left, top;

    public ScrollScreen(AnchorNetwork.OpenScroll open) {
        super(Component.translatable("gui.afkanchors.scroll.title"));
        accept(open);
    }

    @Override
    protected void init() {
        left = (width - WIDTH) / 2;
        top = (height - HEIGHT) / 2;
    }

    public void accept(AnchorNetwork.OpenScroll open) {
        entries = open.entries();
        canTeleport = open.canTeleport();
        canEdit = open.canEdit();
        page = Math.min(page, pages() - 1);
    }

    private int pages() {
        return Math.max(1, (entries.size() + ROWS - 1) / ROWS);
    }

    private int editX() {
        return left + WIDTH - PAD - 6 - EDIT_W;
    }

    private int teleportX() {
        return (canEdit ? editX() - 4 : left + WIDTH - PAD - 6) - TELEPORT_W;
    }

    /** The end of the state column: before the first button. */
    private int stateEnd() {
        return canTeleport ? teleportX() - 4 : canEdit ? editX() - 4 : left + WIDTH - PAD - 6;
    }

    private int rowY(int row) {
        return top + LIST_TOP + 1 + row * ROW_H;
    }

    private AnchorNetwork.ScrollEntry entryAt(int row) {
        int index = page * ROWS + row;
        return index < entries.size() ? entries.get(index) : null;
    }

    // ---- input ---------------------------------------------------------------------------------------------------

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            double x = event.x(), y = event.y();
            for (int row = 0; row < ROWS; row++) {
                AnchorNetwork.ScrollEntry entry = entryAt(row);
                if (entry == null) break;
                if (canTeleport && AnchorUi.over(x, y, teleportX(), rowY(row) + 1, TELEPORT_W, BUTTON_H)) {
                    ClientPlayNetworking.send(new AnchorNetwork.ScrollTeleport(entry.pos()));
                    onClose();
                    return true;
                }
                if (canEdit && AnchorUi.over(x, y, editX(), rowY(row) + 1, EDIT_W, BUTTON_H)) {
                    ClientPlayNetworking.send(new AnchorNetwork.ScrollEdit(entry.pos()));
                    return true;
                }
            }
            if (AnchorUi.over(x, y, left + PAD, top + PAGER_Y, PAGER_BUTTON_W, BUTTON_H)) {
                turn(-1);
                return true;
            }
            if (AnchorUi.over(x, y, left + WIDTH - PAD - PAGER_BUTTON_W, top + PAGER_Y, PAGER_BUTTON_W, BUTTON_H)) {
                turn(1);
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    private void turn(int by) {
        page = Math.clamp(page + by, 0, pages() - 1);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        turn(scrollY > 0 ? -1 : 1);
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (minecraft.options.keyInventory.matches(event)) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ---- drawing -------------------------------------------------------------------------------------------------

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(g, mouseX, mouseY, partialTick);
        AnchorUi.stone(g, left, top, WIDTH, HEIGHT);
        AnchorUi.recess(g, left + PAD, top + LIST_TOP, WIDTH - 2 * PAD, ROWS * ROW_H + 2);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(g, mouseX, mouseY, partialTick);
        AnchorUi.header(g, font, left, top, title);
        if (entries.isEmpty()) {
            AnchorUi.centred(g, font, Component.translatable("gui.afkanchors.scroll.empty"), left + WIDTH / 2, top + LIST_TOP + 5 * ROW_H, AnchorUi.SOFT);
        }
        Component tooltip = null;
        for (int row = 0; row < ROWS; row++) {
            AnchorNetwork.ScrollEntry entry = entryAt(row);
            if (entry == null) break;
            int y = rowY(row), textY = y + 3;
            if (row % 2 == 1) g.fill(left + PAD + 1, y, left + WIDTH - PAD - 1, y + ROW_H, 0x14FFFFFF);
            g.pose().pushMatrix();
            g.pose().translate(left + ICON_X, y + 1);
            g.pose().scale(ICON / 16f, ICON / 16f);
            g.item(icon(entry), 0, 0);
            g.pose().popMatrix();
            if (AnchorUi.over(mouseX, mouseY, left + ICON_X, y + 1, ICON, ICON)) tooltip = icon(entry).getHoverName();
            int faceY = y + (ROW_H - FACE) / 2;
            face(g, entry, left + FACE_X, faceY);
            if (AnchorUi.over(mouseX, mouseY, left + FACE_X, faceY, FACE, FACE)) {
                tooltip = entry.ownerName().isEmpty() ? Component.translatable("gui.afkanchors.scroll.nobody") : Component.literal(entry.ownerName());
            }
            Component name = entry.name().isEmpty() ? icon(entry).getHoverName() : Component.literal(entry.name());
            tooltip = cell(g, name, NAME_X, NAME_W, textY, entry.mine() ? AnchorUi.TIDE_BRIGHT : AnchorUi.TITLE, mouseX, mouseY, tooltip, null);
            BlockPos pos = entry.pos().pos();
            Component where = Component.literal(pos.getX() + " " + pos.getY() + " " + pos.getZ());
            tooltip = cell(g, where, POS_X, POS_W, textY, dimensionColour(entry.pos().dimension()), mouseX, mouseY, tooltip,
                    dimension(entry.pos().dimension()));
            Component state;
            int stateColour;
            if (entry.kind() == AnchorNetwork.KIND_CHUNK) {
                int side = 2 * entry.radius() + 1;
                state = Component.translatable("gui.afkanchors.scroll.chunks", entry.enabledCount(), side * side);
                stateColour = AnchorUi.TIDE;
            } else if (entry.running()) {
                state = Component.translatable("gui.afkanchors.scroll.awake", entry.remainingTicks() < 0
                        ? Component.translatable("gui.afkanchors.afk.infinite") : AnchorUi.shortTime(entry.remainingTicks()));
                stateColour = AnchorUi.AWAKE;
            } else {
                state = Component.translatable("gui.afkanchors.scroll.asleep");
                stateColour = AnchorUi.SOFT;
            }
            tooltip = cell(g, state, STATE_X, stateEnd() - left - STATE_X, textY, stateColour, mouseX, mouseY, tooltip, null);
            if (canTeleport) {
                AnchorUi.button(g, font, teleportX(), y + 1, TELEPORT_W, BUTTON_H, Component.translatable("gui.afkanchors.scroll.teleport"), false,
                        AnchorUi.over(mouseX, mouseY, teleportX(), y + 1, TELEPORT_W, BUTTON_H), true);
            }
            if (canEdit) {
                AnchorUi.button(g, font, editX(), y + 1, EDIT_W, BUTTON_H, Component.translatable("gui.afkanchors.scroll.edit"), false,
                        AnchorUi.over(mouseX, mouseY, editX(), y + 1, EDIT_W, BUTTON_H), true);
            }
        }
        if (tooltip != null) g.setTooltipForNextFrame(font, tooltip, mouseX, mouseY);
        // the pages
        int py = top + PAGER_Y;
        AnchorUi.button(g, font, left + PAD, py, PAGER_BUTTON_W, BUTTON_H, Component.literal("<"), false,
                AnchorUi.over(mouseX, mouseY, left + PAD, py, PAGER_BUTTON_W, BUTTON_H), page > 0);
        int nx = left + WIDTH - PAD - PAGER_BUTTON_W;
        AnchorUi.button(g, font, nx, py, PAGER_BUTTON_W, BUTTON_H, Component.literal(">"), false,
                AnchorUi.over(mouseX, mouseY, nx, py, PAGER_BUTTON_W, BUTTON_H), page < pages() - 1);
        AnchorUi.centred(g, font, Component.translatable("gui.afkanchors.scroll.page", page + 1, pages()), left + WIDTH / 2, py + 2, AnchorUi.SOFT);
    }

    /**
     * The owner's face: from the player list while they are online, else looked up by name (as a player head
     * would be, so it works on offline servers too); an anchor nobody owns shows the default face.
     */
    private void face(GuiGraphicsExtractor g, AnchorNetwork.ScrollEntry entry, int x, int y) {
        PlayerInfo online = minecraft.getConnection() == null ? null : minecraft.getConnection().getPlayerInfo(entry.owner());
        if (online != null) {
            PlayerFaceExtractor.extractRenderState(g, online.getSkin(), x, y, FACE);
        } else if (!entry.ownerName().isEmpty()) {
            PlayerFaceExtractor.extractRenderState(g, profiles.computeIfAbsent(entry.ownerName(), ResolvableProfile::createUnresolved), x, y, FACE);
        } else {
            PlayerFaceExtractor.extractRenderState(g, DefaultPlayerSkin.get(entry.owner()), x, y, FACE);
        }
    }

    private static ItemStack icon(AnchorNetwork.ScrollEntry entry) {
        if (entry.kind() == AnchorNetwork.KIND_AFK) return new ItemStack(AFKAnchors.AFK_ANCHOR_ITEM);
        return new ItemStack(switch (entry.radius()) {
            case 0 -> AFKAnchors.CHUNK_ANCHOR_ITEM;
            case 1 -> AFKAnchors.GREATER_CHUNK_ANCHOR_ITEM;
            default -> AFKAnchors.GRAND_CHUNK_ANCHOR_ITEM;
        });
    }

    private static Component dimension(net.minecraft.resources.ResourceKey<Level> dimension) {
        String path = dimension.identifier().getPath();
        if (dimension.identifier().getNamespace().equals("minecraft")) return Component.translatable("gui.afkanchors.dim." + path);
        return Component.literal(path);
    }

    /**
     * One column of a line, cut to its width; under the mouse its full text (and the dimension, for the position)
     * becomes the tooltip when it was cut or has more to say.
     */
    private Component cell(GuiGraphicsExtractor g, Component text, int x, int w, int y, int colour, int mouseX, int mouseY,
                           Component tooltip, Component more) {
        Component shown = clip(text, w);
        g.text(font, shown, left + x, y, colour, false);
        if (!AnchorUi.over(mouseX, mouseY, left + x, y - 3, w, ROW_H)) return tooltip;
        if (more != null) return text.copy().append(" · ").append(more);
        return shown == text ? tooltip : text;
    }

    private static int dimensionColour(net.minecraft.resources.ResourceKey<Level> dimension) {
        if (dimension == Level.OVERWORLD) return OVERWORLD;
        if (dimension == Level.NETHER) return NETHER;
        if (dimension == Level.END) return END;
        return AnchorUi.LABEL;
    }

    private Component clip(Component text, int width) {
        if (font.width(text) <= width) return text;
        String s = text.getString();
        while (!s.isEmpty() && font.width(s + "…") > width) s = s.substring(0, s.length() - 1);
        return Component.literal(s + "…");
    }

    // ---- for the dev screenshots ---------------------------------------------------------------------------------

    public double[] devButtonCentre(int row, boolean edit) {
        return new double[]{(edit ? editX() : teleportX()) + (edit ? EDIT_W : TELEPORT_W) / 2.0, rowY(row) + 1 + BUTTON_H / 2.0};
    }
}
