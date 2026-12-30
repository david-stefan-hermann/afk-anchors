package afkanchors.client;

import afkanchors.AFKAnchors;
import afkanchors.DevHooks;
import afkanchors.client.screen.AfkAnchorScreen;
import afkanchors.client.screen.ChunkAnchorScreen;
import afkanchors.client.screen.ScrollScreen;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * With -Dafkanchors.dev.screenshot=NAME the client hides the HUD after joining. Without actions it waits until the
 * server has put it on each view point of -Dafkanchors.dev.views and saves screenshots/NAME-1.png, NAME-2.png, ...;
 * with -Dafkanchors.dev.actions="tick:command;..." it runs those commands at those client ticks instead and quits
 * after the last one; a command and its argument are split by '=' or a space, '+' stands for a space. Commands:
 * {@code use x,y,z[,face]} (right-click a block), {@code item} (right-click the held item), {@code hotbar N},
 * {@code close}, {@code cmd text} (a chat command), {@code key letter}, {@code mouse x,y} (GUI pixels),
 * {@code click cell N | big | preset N | row N teleport|edit | x,y [right]} (a real click through mouseClicked)
 * and {@code shot name} (screenshots/name.png).
 */
public final class DevClientHooks {
    private static final int SETTLE_TICKS = 60;
    private static int ticks, view, still, after;
    private static boolean done;

    private record Action(int tick, String command, String argument) {
    }

    private DevClientHooks() {
    }

    public static void init() {
        String name = System.getProperty("afkanchors.dev.screenshot");
        double[][] views = DevHooks.parseViews();
        if (name == null || views == null) return;
        List<Action> actions = parseActions(System.getProperty("afkanchors.dev.actions", ""));
        AFKAnchors.LOGGER.info("Dev screenshot active: {} ({} view points, {} actions)", name, views.length, actions.size());
        int end = actions.isEmpty() ? DevHooks.FIRST_TICK + views.length * DevHooks.TICKS_PER_VIEW + 400
                : actions.get(actions.size() - 1).tick() + 30;
        ClientTickEvents.END_CLIENT_TICK.register(minecraft -> tick(minecraft, name, views, actions, end));
    }

    private static List<Action> parseActions(String raw) {
        List<Action> actions = new ArrayList<>();
        for (String part : raw.split(";")) {
            if (part.isBlank()) continue;
            int colon = part.indexOf(':');
            String body = part.substring(colon + 1).trim();
            int space = body.indexOf('=') >= 0 ? body.indexOf('=') : body.indexOf(' ');
            actions.add(new Action(Integer.parseInt(part.substring(0, colon).trim()),
                    space < 0 ? body : body.substring(0, space), space < 0 ? "" : body.substring(space + 1).trim()));
        }
        actions.sort((a, b) -> Integer.compare(a.tick(), b.tick()));
        return actions;
    }

    private static boolean showHud;

    private static void tick(Minecraft minecraft, String name, double[][] views, List<Action> actions, int end) {
        if (done || minecraft.level == null || minecraft.player == null) return;
        ticks++;
        if (!minecraft.gui.hud.isHidden() && !showHud) minecraft.gui.hud.toggle();
        minecraft.gui.toastManager().clear();
        if (!actions.isEmpty()) {
            for (Action action : actions) {
                if (action.tick() == ticks) run(minecraft, action);
            }
            if (ticks >= end) quit(minecraft);
            return;
        }
        if (view < views.length) {
            double[] v = views[view];
            boolean there = minecraft.player.position().distanceToSqr(v[0], v[1], v[2]) < 0.01;
            still = there ? still + 1 : 0;
            if (still == SETTLE_TICKS) {
                grab(minecraft, name + "-" + (view + 1) + ".png");
                view++;
                still = 0;
            }
        }
        if ((view >= views.length && ++after > 20) || ticks >= end) {
            if (view < views.length) AFKAnchors.LOGGER.warn("Dev screenshot: view {} never reached", view + 1);
            quit(minecraft);
        }
    }

    private static void quit(Minecraft minecraft) {
        done = true;
        minecraft.stop();
    }

    private static void run(Minecraft minecraft, Action action) {
        AFKAnchors.LOGGER.info("Dev action at {}: {} {} (screen {})", ticks, action.command(), action.argument(),
                minecraft.gui.screen() == null ? "none" : minecraft.gui.screen().getClass().getSimpleName());
        String[] args = action.argument().isEmpty() ? new String[0] : action.argument().split("[ ,+]+");
        switch (action.command()) {
            case "use" -> {
                if (minecraft.gui.screen() != null) minecraft.gui.setScreen(null);
                BlockPos pos = new BlockPos(Integer.parseInt(args[0]), Integer.parseInt(args[1]), Integer.parseInt(args[2]));
                Direction face = args.length > 3 ? Direction.byName(args[3]) : Direction.UP;
                var hit = new BlockHitResult(Vec3.atCenterOf(pos).relative(face, 0.5), face, pos, false);
                var result = minecraft.gameMode.useItemOn(minecraft.player, InteractionHand.MAIN_HAND, hit);
                AFKAnchors.LOGGER.info("Dev: right-click on {} face {} -> {}", pos.toShortString(), face, result);
            }
            case "item" -> {
                if (minecraft.gui.screen() != null) minecraft.gui.setScreen(null);
                var result = minecraft.gameMode.useItem(minecraft.player, InteractionHand.MAIN_HAND);
                AFKAnchors.LOGGER.info("Dev: use item -> {}", result);
            }
            case "entity" -> {
                if (minecraft.gui.screen() != null) minecraft.gui.setScreen(null);
                var target = minecraft.level.getEntities(minecraft.player, minecraft.player.getBoundingBox().inflate(8),
                        e -> e instanceof net.minecraft.world.entity.Avatar).stream()
                        .min(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(minecraft.player))).orElse(null);
                if (target == null) {
                    AFKAnchors.LOGGER.warn("Dev: no statue near");
                    return;
                }
                var hit = new net.minecraft.world.phys.EntityHitResult(target, target.getBoundingBox().getCenter());
                var result = minecraft.gameMode.interact(minecraft.player, target, hit, InteractionHand.MAIN_HAND);
                AFKAnchors.LOGGER.info("Dev: right-click on {} -> {}", target.getName().getString(), result);
            }
            case "hud" -> { // the HUD, and with it the name tags
                showHud = true;
                if (minecraft.gui.hud.isHidden()) minecraft.gui.hud.toggle();
            }
            case "hotbar" -> minecraft.player.getInventory().setSelectedSlot(Integer.parseInt(args[0]));
            case "close" -> minecraft.player.closeContainer();
            case "cmd" -> minecraft.player.connection.sendCommand(action.argument().replace('+', ' '));
            case "key" -> {
                int key = InputConstants.getKey("key.keyboard." + Character.toLowerCase(args[0].charAt(0))).getValue();
                if (minecraft.gui.screen() != null) minecraft.gui.screen().keyPressed(new KeyEvent(key, key, 0, false));
            }
            case "type" -> { // characters into the focused text field, then Enter
                var screen = minecraft.gui.screen();
                if (screen == null) return;
                action.argument().codePoints().forEach(c -> screen.charTyped(new net.minecraft.client.input.CharacterEvent(c)));
                screen.keyPressed(new KeyEvent(InputConstants.KEY_RETURN, 0, 0, false));
            }
            case "skins" -> { // what the client knows of each player's skin
                for (var p : minecraft.level.players()) {
                    var props = p.getGameProfile().properties().get("textures");
                    AFKAnchors.LOGGER.info("Dev: skin of {} ({}): textures {} signed {} -> {}", p.getGameProfile().name(), p.getUUID(),
                            props.size(), props.stream().anyMatch(t -> t.signature() != null),
                            p instanceof net.minecraft.client.player.AbstractClientPlayer c ? c.getSkin() : "?");
                }
            }
            case "click" -> click(minecraft, args);
            case "mouse" -> moveMouse(minecraft, Double.parseDouble(args[0]), Double.parseDouble(args[1]));
            case "shot" -> grab(minecraft, action.argument() + ".png");
            default -> AFKAnchors.LOGGER.warn("Dev: unknown action {}", action.command());
        }
    }

    private static void click(Minecraft minecraft, String[] args) {
        var screen = minecraft.gui.screen();
        double[] at;
        if (screen instanceof ChunkAnchorScreen map && args[0].equals("cell")) at = map.devCellCentre(Integer.parseInt(args[1]));
        else if (screen instanceof AfkAnchorScreen clock && args[0].equals("big")) at = clock.devBigCentre();
        else if (screen instanceof AfkAnchorScreen clock && args[0].equals("preset")) at = clock.devPresetCentre(Integer.parseInt(args[1]));
        else if (screen instanceof AfkAnchorScreen clock && args[0].equals("pencil")) at = clock.devPencilCentre();
        else if (screen instanceof AfkAnchorScreen clock && args[0].equals("skin")) at = clock.devSkinEditCentre();
        else if (screen instanceof ScrollScreen scroll && args[0].equals("row")) at = scroll.devButtonCentre(Integer.parseInt(args[1]), args[2].equals("edit"));
        else if (screen != null && args.length >= 2 && args[0].matches("-?[0-9.]+")) at = new double[]{Double.parseDouble(args[0]), Double.parseDouble(args[1])};
        else {
            AFKAnchors.LOGGER.warn("Dev: nothing to click for {}", String.join(" ", args));
            return;
        }
        int button = args[args.length - 1].equals("right") ? InputConstants.MOUSE_BUTTON_RIGHT : InputConstants.MOUSE_BUTTON_LEFT;
        var event = new MouseButtonEvent(at[0], at[1], new MouseButtonInfo(button, 0));
        boolean handled = screen.mouseClicked(event, false);
        screen.mouseReleased(event);
        AFKAnchors.LOGGER.info("Dev: click {} at {}, {} -> {}", String.join(" ", args), at[0], at[1], handled);
    }

    /** Puts the mouse on GUI pixel x, y (the window's pixels are the GUI's times its scale). */
    private static void moveMouse(Minecraft minecraft, double x, double y) {
        double scale = minecraft.getWindow().getGuiScale();
        try {
            var fx = net.minecraft.client.MouseHandler.class.getDeclaredField("xpos");
            var fy = net.minecraft.client.MouseHandler.class.getDeclaredField("ypos");
            fx.setAccessible(true);
            fy.setAccessible(true);
            fx.setDouble(minecraft.mouseHandler, x * scale);
            fy.setDouble(minecraft.mouseHandler, y * scale);
        } catch (ReflectiveOperationException e) {
            AFKAnchors.LOGGER.warn("Dev: cannot move the mouse: {}", e.toString());
        }
    }

    private static void grab(Minecraft minecraft, String file) {
        Screenshot.grab(minecraft.gameDirectory, file, minecraft.gameRenderer.mainRenderTarget(), 1, message ->
                AFKAnchors.LOGGER.info("Screenshot: {}", message.getString()));
    }
}
