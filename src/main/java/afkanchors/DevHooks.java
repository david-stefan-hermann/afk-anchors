package afkanchors;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Relative;

import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Development helper, only active with -Dafkanchors.dev.views=x,y,z,yaw,pitch;... (set by `-PdevScreenshot`): the
 * server moves every joining player to the first view point after one second and to the next one every five seconds,
 * so the client can take one screenshot at each (afkanchors.client.DevClientHooks).
 */
public final class DevHooks {
    public static final String VIEWS_PROPERTY = "afkanchors.dev.views";
    public static final int FIRST_TICK = 20, TICKS_PER_VIEW = 100;

    private DevHooks() {
    }

    public static void initServer() {
        double[][] views = parseViews();
        if (views == null) return;
        AFKAnchors.LOGGER.info("Dev view points active: {}", System.getProperty(VIEWS_PROPERTY));
        Map<ServerPlayer, Integer> seen = new WeakHashMap<>();
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                if (afkanchors.statue.StatueManager.isStatue(player)) continue;
                int age = seen.merge(player, 1, Integer::sum) - FIRST_TICK;
                if (age < 0 || age % TICKS_PER_VIEW != 0 || age / TICKS_PER_VIEW >= views.length) continue;
                double[] view = views[age / TICKS_PER_VIEW];
                player.teleportTo(server.overworld(), view[0], view[1], view[2], Set.<Relative>of(),
                        (float) view[3], (float) view[4], false);
                AFKAnchors.LOGGER.info("Dev view {}: teleported {}", age / TICKS_PER_VIEW + 1, player.getName().getString());
            }
        });
    }

    public static double[][] parseViews() {
        String raw = System.getProperty(VIEWS_PROPERTY);
        if (raw == null) return null;
        String[] entries = raw.split(";");
        double[][] views = new double[entries.length][];
        for (int v = 0; v < entries.length; v++) {
            String[] parts = entries[v].split(",");
            if (parts.length != 5) throw new IllegalArgumentException("view point needs x,y,z,yaw,pitch: " + entries[v]);
            views[v] = new double[5];
            for (int i = 0; i < 5; i++) views[v][i] = Double.parseDouble(parts[i].trim());
        }
        return views;
    }
}
