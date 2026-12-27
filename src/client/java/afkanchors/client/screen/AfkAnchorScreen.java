package afkanchors.client.screen;

import afkanchors.anchor.AfkAnchorEntry;
import afkanchors.net.AnchorNetwork;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;

/**
 * An AFK Anchor's clock: the statue's name as the title (a pencil beside it turns it into a text field), the owner,
 * the statue's skin (an Edit plaque turns the line into a text field), the statue's state as a plaque that wakes it or sends it to sleep, and the active time with an
 * hour more or less and four presets (1 h, 8 h, 24 h, for ever). Shown to others as it is, without the controls.
 */
public class AfkAnchorScreen extends Screen {
    private static final int WIDTH = 220, HEIGHT = 136, PAD = 8;
    private static final int BUTTON_H = 11, STATE_H = 15, EDIT_W = 36, ICON = 10;
    private static final int TITLE_X = 27, TITLE_Y = 10, TITLE_W = 104;
    private static final int OWNER_Y = 26, SKIN_Y = 40, STATE_Y = 56, DURATION_Y = 80, ROW_Y = 92, PRESETS_Y = 110;
    private static final int STEP_W = 30, VALUE_W = 60, PRESET_W = 46;
    private static final long[] PRESETS = {AfkAnchorEntry.TICKS_PER_HOUR, 8 * AfkAnchorEntry.TICKS_PER_HOUR,
            24 * AfkAnchorEntry.TICKS_PER_HOUR, AfkAnchorEntry.INFINITE};
    private static final long MAX = 720 * AfkAnchorEntry.TICKS_PER_HOUR;
    private enum Editing { NONE, NAME, SKIN }

    private final AnchorNetwork.OpenAfkAnchor open;
    private String name, skin;
    private long duration, remaining;
    private boolean running;
    private Editing editing = Editing.NONE;
    private EditBox field;
    private int left, top;

    public AfkAnchorScreen(AnchorNetwork.OpenAfkAnchor open) {
        super(Component.translatable("gui.afkanchors.afk.title"));
        this.open = open;
        name = open.name();
        skin = open.skin();
        duration = open.durationTicks();
        remaining = open.remainingTicks();
        running = open.running();
    }

    @Override
    protected void init() {
        left = (width - WIDTH) / 2;
        top = (height - HEIGHT) / 2;
        String typed = field == null ? null : field.getValue();
        field = addRenderableWidget(new EditBox(font, 0, 0, 10, 9, Component.empty()));
        field.setBordered(false);
        field.setTextColor(AnchorUi.TIDE_BRIGHT);
        field.setMaxLength(AfkAnchorEntry.NAME_LENGTH);
        place();
        if (typed != null) field.setValue(typed);
    }

    /** The text field takes the title's place, or sits on the skin line between its label and OK; hidden otherwise. */
    private void place() {
        field.visible = editing != Editing.NONE;
        if (editing == Editing.NAME) {
            field.setX(left + TITLE_X + 1);
            field.setY(top + TITLE_Y);
            field.setWidth(TITLE_W - 4);
            field.setHint(Component.empty());
        } else if (editing == Editing.SKIN) {
            int x = valueX();
            field.setX(x + 3);
            field.setY(top + SKIN_Y + 2);
            field.setWidth(editX() - 4 - x - 3);
            field.setHint(Component.translatable("gui.afkanchors.afk.skin.owner"));
        }
    }

    public void accept(AnchorNetwork.AfkAnchorUpdate update) {
        if (!update.pos().equals(open.pos())) return;
        name = update.name();
        skin = update.skin();
        duration = update.durationTicks();
        remaining = update.remainingTicks();
        running = update.running();
    }

    public boolean shows(GlobalPos pos) {
        return open.pos().equals(pos);
    }

    /** The clock runs on while the screen is open, so the time left counts down as on the server. */
    @Override
    public void tick() {
        super.tick();
        if (running && remaining > 0) remaining--;
    }

    private void send(int action, long ticks) {
        if (!open.editable()) return;
        ClientPlayNetworking.send(new AnchorNetwork.SetAfkAnchor(open.pos(), ticks, action, open.remote()));
    }

    private void setDuration(long ticks) {
        duration = ticks == AfkAnchorEntry.INFINITE ? ticks : Math.clamp(ticks, AfkAnchorEntry.TICKS_PER_HOUR, MAX);
        send(AnchorNetwork.ACTION_SET, duration);
    }

    private void startEditing(Editing what) {
        editing = what;
        place(); // its width first: the field scrolls its text to fit the width it has when the text is set
        field.setValue(what == Editing.NAME ? name : skin);
        field.moveCursorToEnd(false);
        field.setHighlightPos(0); // all of it selected: typing replaces it, an arrow key keeps it
        setFocused(field);
        field.setFocused(true);
    }

    /** OK or Enter: the name or skin goes to the server, which answers with what it made of it. */
    private void finishEditing(boolean keep) {
        if (keep && open.editable()) {
            String value = field.getValue();
            ClientPlayNetworking.send(new AnchorNetwork.SetAfkLook(open.pos(), editing == Editing.NAME ? value : name,
                    editing == Editing.SKIN ? value : skin, open.remote()));
        }
        editing = Editing.NONE;
        field.setFocused(false);
        setFocused(null);
        place();
    }

    // ---- layout --------------------------------------------------------------------------------------------------

    private int editX() {
        return left + WIDTH - PAD - EDIT_W;
    }

    /** Where a line's value starts: after the wider of the two labels, so the values line up. */
    private int valueX() {
        int labels = Math.max(font.width(Component.translatable("gui.afkanchors.afk.owner")), font.width(Component.translatable("gui.afkanchors.afk.skin")));
        return left + PAD + labels + 6;
    }

    /** The pencil (or, while the name is edited, the tick) right after the name, or after the text field. */
    private int iconX() {
        return left + TITLE_X + (editing == Editing.NAME ? TITLE_W + 2 : font.width(name) + 4);
    }

    private int iconY() {
        return top + TITLE_Y - 2;
    }

    private int rowX() {
        return left + (WIDTH - (STEP_W + 4 + VALUE_W + 4 + STEP_W)) / 2;
    }

    private int presetX(int i) {
        int total = 4 * PRESET_W + 3 * 4;
        return left + (WIDTH - total) / 2 + i * (PRESET_W + 4);
    }

    // ---- input ---------------------------------------------------------------------------------------------------

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && open.editable()) {
            double x = event.x(), y = event.y();
            if (AnchorUi.over(x, y, iconX(), iconY(), ICON, ICON)
                    || editing != Editing.NAME && AnchorUi.over(x, y, left + TITLE_X, iconY(), font.width(name), ICON)) {
                toggle(Editing.NAME);
                return true;
            }
            if (AnchorUi.over(x, y, editX(), top + SKIN_Y, EDIT_W, BUTTON_H)) {
                toggle(Editing.SKIN);
                return true;
            }
            if (editing != Editing.NONE && !field.isMouseOver(x, y)) finishEditing(true);
            if (AnchorUi.over(x, y, rowX(), top + ROW_Y, STEP_W, BUTTON_H)) {
                setDuration(duration == AfkAnchorEntry.INFINITE ? MAX : duration - AfkAnchorEntry.TICKS_PER_HOUR);
                return true;
            }
            if (AnchorUi.over(x, y, rowX() + STEP_W + 4 + VALUE_W + 4, top + ROW_Y, STEP_W, BUTTON_H)) {
                setDuration(duration == AfkAnchorEntry.INFINITE ? duration : duration + AfkAnchorEntry.TICKS_PER_HOUR);
                return true;
            }
            for (int i = 0; i < PRESETS.length; i++) {
                if (AnchorUi.over(x, y, presetX(i), top + PRESETS_Y, PRESET_W, BUTTON_H)) {
                    setDuration(PRESETS[i]);
                    return true;
                }
            }
            if (AnchorUi.over(x, y, left + PAD, top + STATE_Y, WIDTH - 2 * PAD, STATE_H)) {
                send(running ? AnchorNetwork.ACTION_STOP : AnchorNetwork.ACTION_START, duration);
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    /** Edit or OK: starts editing this, or confirms it (another field being edited is confirmed first). */
    private void toggle(Editing what) {
        if (editing == what) {
            finishEditing(true);
            return;
        }
        if (editing != Editing.NONE) finishEditing(true);
        startEditing(what);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (editing != Editing.NONE) {
            if (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER) {
                finishEditing(true);
                return true;
            }
            if (event.key() == InputConstants.KEY_ESCAPE) {
                finishEditing(false);
                return true;
            }
            return super.keyPressed(event);
        }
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
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        boolean editable = open.editable();
        // the statue's name is the title; the pencil beside it renames the statue
        if (editing == Editing.NAME) {
            AnchorUi.anchor(g, left + 10, top + 8);
            AnchorUi.recess(g, left + TITLE_X - 2, top + TITLE_Y - 2, TITLE_W, BUTTON_H + 1);
        } else {
            AnchorUi.header(g, font, left, top, Component.literal(name));
        }
        if (editable) {
            boolean overIcon = AnchorUi.over(mouseX, mouseY, iconX(), iconY(), ICON, ICON);
            if (editing == Editing.NAME) AnchorUi.tick(g, iconX() + 1, iconY() + 1, overIcon);
            else AnchorUi.pencil(g, iconX() + 1, iconY() + 1, overIcon);
            if (overIcon) {
                g.setTooltipForNextFrame(font, Component.translatable(editing == Editing.NAME ? "gui.afkanchors.afk.ok" : "gui.afkanchors.afk.rename"), mouseX, mouseY);
            }
        }
        if (!editable) {
            Component readonly = Component.translatable("gui.afkanchors.readonly");
            g.text(font, readonly, left + WIDTH - PAD - 2 - font.width(readonly), top + 10, AnchorUi.WARN, false);
        }
        // owner and skin: labels in a column, values lined up after them
        Component owner = open.ownerName().isEmpty() ? Component.translatable("gui.afkanchors.scroll.nobody") : Component.literal(open.ownerName());
        Component skinValue = skin.isEmpty() ? Component.translatable("gui.afkanchors.afk.skin.owner") : Component.literal(skin);
        g.text(font, Component.translatable("gui.afkanchors.afk.owner"), left + PAD, top + OWNER_Y + 2, AnchorUi.LABEL, false);
        g.text(font, owner, valueX() + 3, top + OWNER_Y + 2, AnchorUi.TITLE, false);
        skinLine(g, mouseX, mouseY, skinValue, editable);
        // the state, which is also the switch
        int sx = left + PAD, sw = WIDTH - 2 * PAD, sy = top + STATE_Y;
        Component state = running
                ? Component.translatable("gui.afkanchors.afk.awake").append(" · ").append(duration == AfkAnchorEntry.INFINITE
                ? Component.translatable("gui.afkanchors.afk.unlimited") : Component.translatable("gui.afkanchors.afk.remaining", AnchorUi.time(remaining)))
                : Component.translatable("gui.afkanchors.afk.asleep");
        boolean overState = AnchorUi.over(mouseX, mouseY, sx, sy, sw, STATE_H);
        AnchorUi.state(g, font, sx, sy, sw, STATE_H, state, running, overState, editable);
        if (overState && editable) {
            g.setTooltipForNextFrame(font, Component.translatable(running ? "gui.afkanchors.afk.stop" : "gui.afkanchors.afk.start"), mouseX, mouseY);
        }
        // the active time
        AnchorUi.centred(g, font, Component.translatable("gui.afkanchors.afk.duration"), left + WIDTH / 2, top + DURATION_Y, AnchorUi.LABEL);
        int rx = rowX(), ry = top + ROW_Y;
        AnchorUi.button(g, font, rx, ry, STEP_W, BUTTON_H, Component.literal("-1 h"), false, AnchorUi.over(mouseX, mouseY, rx, ry, STEP_W, BUTTON_H), editable);
        AnchorUi.recess(g, rx + STEP_W + 4, ry, VALUE_W, BUTTON_H + 1);
        Component value = duration == AfkAnchorEntry.INFINITE ? Component.translatable("gui.afkanchors.afk.infinite")
                : Component.translatable("gui.afkanchors.afk.hours", duration / AfkAnchorEntry.TICKS_PER_HOUR);
        AnchorUi.centred(g, font, value, rx + STEP_W + 4 + VALUE_W / 2, ry + 2, AnchorUi.TIDE_BRIGHT);
        int px = rx + STEP_W + 4 + VALUE_W + 4;
        AnchorUi.button(g, font, px, ry, STEP_W, BUTTON_H, Component.literal("+1 h"), false, AnchorUi.over(mouseX, mouseY, px, ry, STEP_W, BUTTON_H), editable);
        for (int i = 0; i < PRESETS.length; i++) {
            int x = presetX(i), y = top + PRESETS_Y;
            Component label = PRESETS[i] == AfkAnchorEntry.INFINITE ? Component.translatable("gui.afkanchors.afk.infinite")
                    : Component.translatable("gui.afkanchors.afk.hours", PRESETS[i] / AfkAnchorEntry.TICKS_PER_HOUR);
            AnchorUi.button(g, font, x, y, PRESET_W, BUTTON_H, label, duration == PRESETS[i], AnchorUi.over(mouseX, mouseY, x, y, PRESET_W, BUTTON_H), editable);
        }
        super.extractRenderState(g, mouseX, mouseY, partialTick);
    }

    /** The skin line: its label, the skin (or the text field while it is edited) in a recess, and Edit or OK. */
    private void skinLine(GuiGraphicsExtractor g, int mouseX, int mouseY, Component value, boolean editable) {
        int y = top + SKIN_Y, vx = valueX();
        boolean editingSkin = editing == Editing.SKIN;
        g.text(font, Component.translatable("gui.afkanchors.afk.skin"), left + PAD, y + 2, AnchorUi.LABEL, false);
        int end = editable ? editX() - 4 : left + WIDTH - PAD;
        if (editingSkin) AnchorUi.recess(g, vx, y, end - vx, BUTTON_H + 1);
        else g.text(font, value, vx + 3, y + 2, skin.isEmpty() ? AnchorUi.SOFT : AnchorUi.TITLE, false);
        if (editable) {
            AnchorUi.button(g, font, editX(), y, EDIT_W, BUTTON_H, Component.translatable(editingSkin ? "gui.afkanchors.afk.ok" : "gui.afkanchors.afk.edit"),
                    editingSkin, AnchorUi.over(mouseX, mouseY, editX(), y, EDIT_W, BUTTON_H), true);
        }
    }

    // ---- for the dev screenshots ---------------------------------------------------------------------------------

    public double[] devBigCentre() {
        return new double[]{left + WIDTH / 2.0, top + STATE_Y + STATE_H / 2.0};
    }

    public double[] devPencilCentre() {
        return new double[]{iconX() + ICON / 2.0, iconY() + ICON / 2.0};
    }

    public double[] devSkinEditCentre() {
        return new double[]{editX() + EDIT_W / 2.0, top + SKIN_Y + BUTTON_H / 2.0};
    }

    public double[] devPresetCentre(int i) {
        return new double[]{presetX(i) + PRESET_W / 2.0, top + PRESETS_Y + BUTTON_H / 2.0};
    }
}
