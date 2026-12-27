import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * The mod logo: the AFK Anchor block drawn from its own textures (afk_anchor_front, _side, _top) as an orthographic
 * 3D view, 512x512 with a transparent background (the same renderer as World Radio's logo). Variants: "front" (front
 * on the left, turned towards the viewer) and "inventory" (the item's view, front on the right). Previews on dark and
 * light backgrounds and at launcher sizes go to art/logo/.
 * Run: java tools/MakeLogo.java [variant to install] (from the project folder); without an argument only the previews
 * are written.
 */
public class MakeLogo {
    static final Path TEXTURES = Path.of("src/main/resources/assets/afkanchors/textures/block");
    static final Path ICON = Path.of("src/main/resources/assets/afkanchors/icon.png");
    static final Path ART = Path.of("art/logo");
    static final int SIZE = 512;
    static final int MARGIN = 20;
    static final int SUPERSAMPLE = 4;

    /** Face order: down, up, north, south, west, east. */
    static final int DOWN = 0, UP = 1, NORTH = 2, SOUTH = 3, WEST = 4, EAST = 5;

    /** One face's texture: an image and the uv rectangle (in texels; u0 > u1 mirrors) the face maps onto. */
    record FaceTex(BufferedImage image, double u0, double v0, double u1, double v1) {
        int sample(double tu, double tv) {
            int u = (int) Math.floor(u0 + tu * (u1 - u0) - (u1 < u0 ? 1e-9 : -1e-9));
            int v = (int) Math.floor(v0 + tv * (v1 - v0) - (v1 < v0 ? 1e-9 : -1e-9));
            u = Math.clamp(u, 0, image.getWidth() - 1);
            v = Math.clamp(v, 0, image.getHeight() - 1);
            return image.getRGB(u, v);
        }
    }

    /** A model element in block pixels (0..16), faces in the order above (null = no face). */
    record Box(double x0, double y0, double z0, double x1, double y1, double z1, FaceTex[] faces) {
    }

    /** View: yaw around Y, then pitch around X (like an item's display rotation). */
    record View(String name, double yaw, double pitch, List<Box> boxes) {
    }

    public static void main(String[] args) throws IOException {
        BufferedImage front = read(TEXTURES.resolve("afk_anchor_front.png"));
        BufferedImage side = read(TEXTURES.resolve("afk_anchor_side.png"));
        BufferedImage top = read(TEXTURES.resolve("afk_anchor_top.png"));
        BufferedImage bottom = read(TEXTURES.resolve("afk_anchor_bottom.png"));

        Box anchor = new Box(0, 0, 0, 16, 16, 16, new FaceTex[]{
                full(bottom), full(top), full(front), full(side), full(side), full(side)});

        List<View> views = List.of(
                new View("front", 150, 24, List.of(anchor)),
                new View("inventory", 225, 30, List.of(anchor)));

        Files.createDirectories(ART);
        List<BufferedImage> logos = new ArrayList<>();
        for (View view : views) {
            BufferedImage logo = render(view);
            ImageIO.write(logo, "png", ART.resolve(view.name() + ".png").toFile());
            logos.add(logo);
        }
        ImageIO.write(sheet(views, logos), "png", ART.resolve("preview.png").toFile());

        if (args.length > 0 && args[0].equals("proposals")) {
            proposals(anchor);
            return;
        }
        if (args.length > 0) {
            int index = views.stream().map(View::name).toList().indexOf(args[0]);
            if (index < 0) throw new IllegalArgumentException("unknown variant " + args[0]);
            ImageIO.write(scaled(logos.get(index), 128), "png", ICON.toFile());
            System.out.println("installed " + args[0] + " as " + ICON);
        }
    }

    /**
     * Icon proposals into art/proposals/icon_<n>.png (128 x 128): 1 the front view, 2 the item's view, 3 the anchor
     * with a small golden statue on it, 4 the AFK Anchor beside a Grand Chunk Anchor. (5 is flat pixel art, from
     * tools/make_proposals.py.)
     */
    static void proposals(Box anchor) throws IOException {
        Path out = Path.of("art/proposals");
        Files.createDirectories(out);
        BufferedImage gold = gold();
        FaceTex g = full(gold);
        FaceTex[] all = {g, g, g, g, g, g};
        // a small statue, three quarters of a block tall, standing on the block
        List<Box> statue = List.of(
                new Box(6, 16, 7, 8, 20, 9, all), new Box(8, 16, 7, 10, 20, 9, all),   // legs
                new Box(6, 20, 7, 10, 24, 9, all),                                       // body
                new Box(5, 20, 7, 6, 24, 9, all), new Box(10, 20, 7, 11, 24, 9, all),   // arms
                new Box(6.5, 24, 6.5, 9.5, 27, 9.5, all));                               // head
        List<Box> withStatue = new ArrayList<>(List.of(anchor));
        withStatue.addAll(statue);
        BufferedImage top = read(TEXTURES.resolve("grand_chunk_anchor_top.png")), side = read(TEXTURES.resolve("grand_chunk_anchor_side.png"));
        BufferedImage under = read(TEXTURES.resolve("anchor_bottom.png"));
        Box afk = new Box(-9, 0, 0, 7, 16, 16, anchor.faces());
        Box grand = new Box(9, 0, 0, 25, 16, 16, new FaceTex[]{full(under), full(top), full(side), full(side), full(side), full(side)});
        List<View> views = List.of(
                new View("icon_1", 150, 24, List.of(anchor)),
                new View("icon_2", 225, 30, List.of(anchor)),
                new View("icon_3", 150, 22, withStatue),
                new View("icon_4", 165, 24, List.of(afk, grand)));
        for (View view : views) ImageIO.write(scaled(render(view), 128), "png", out.resolve(view.name() + ".png").toFile());
        System.out.println("proposals in " + out);
    }

    /** The statue's gold: amber with darker grains, like the figure on the anchor's face. */
    static BufferedImage gold() {
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        java.util.Random random = new java.util.Random(7);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int r = random.nextInt(10);
                img.setRGB(x, y, r == 0 ? 0xFFB07A1C : r == 1 ? 0xFFFFE08A : 0xFFF2C23B);
            }
        }
        return img;
    }

    static BufferedImage read(Path path) throws IOException {
        return ImageIO.read(path.toFile());
    }

    static FaceTex full(BufferedImage image) {
        return new FaceTex(image, 0, 0, 16, 16);
    }

    // ---------------------------------------------------------------- rendering

    /** Rotates a vector from model space (block centred at the origin) into view space: yaw around Y, then pitch. */
    static double[] toView(View view, double x, double y, double z) {
        double a = Math.toRadians(view.yaw()), b = Math.toRadians(view.pitch());
        double x1 = x * Math.cos(a) + z * Math.sin(a), z1 = -x * Math.sin(a) + z * Math.cos(a);
        return new double[]{x1, y * Math.cos(b) - z1 * Math.sin(b), y * Math.sin(b) + z1 * Math.cos(b)};
    }

    static double[] toModel(View view, double x, double y, double z) {
        double a = Math.toRadians(view.yaw()), b = Math.toRadians(view.pitch());
        double y1 = y * Math.cos(b) + z * Math.sin(b), z1 = -y * Math.sin(b) + z * Math.cos(b);
        return new double[]{x * Math.cos(a) - z1 * Math.sin(a), y1, x * Math.sin(a) + z1 * Math.cos(a)};
    }

    static BufferedImage render(View view) {
        // Fit every box corner into the square.
        double minX = 1e9, maxX = -1e9, minY = 1e9, maxY = -1e9;
        for (Box box : view.boxes()) {
            for (int c = 0; c < 8; c++) {
                double[] p = toView(view, ((c & 1) == 0 ? box.x0() : box.x1()) - 8,
                        ((c & 2) == 0 ? box.y0() : box.y1()) - 8, ((c & 4) == 0 ? box.z0() : box.z1()) - 8);
                minX = Math.min(minX, p[0]);
                maxX = Math.max(maxX, p[0]);
                minY = Math.min(minY, p[1]);
                maxY = Math.max(maxY, p[1]);
            }
        }
        double scale = Math.min((SIZE - 2 * MARGIN) / (maxX - minX), (SIZE - 2 * MARGIN) / (maxY - minY));
        double cx = SIZE / 2.0 - (minX + maxX) / 2 * scale, cy = SIZE / 2.0 + (minY + maxY) / 2 * scale;

        BufferedImage out = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        int n = SUPERSAMPLE;
        for (int py = 0; py < SIZE; py++) {
            for (int px = 0; px < SIZE; px++) {
                double r = 0, g = 0, bl = 0, a = 0;
                for (int sy = 0; sy < n; sy++) {
                    for (int sx = 0; sx < n; sx++) {
                        double vx = (px + (sx + 0.5) / n - cx) / scale, vy = (cy - py - (sy + 0.5) / n) / scale;
                        int argb = trace(view, vx, vy);
                        double alpha = (argb >>> 24) / 255.0;
                        r += ((argb >> 16) & 0xFF) * alpha;
                        g += ((argb >> 8) & 0xFF) * alpha;
                        bl += (argb & 0xFF) * alpha;
                        a += alpha;
                    }
                }
                if (a <= 0) continue;
                int alpha = (int) Math.round(a / (n * n) * 255);
                out.setRGB(px, py, alpha << 24 | (int) Math.round(r / a) << 16 | (int) Math.round(g / a) << 8
                        | (int) Math.round(bl / a));
            }
        }
        return out;
    }

    /** Colour where the view ray through (vx, vy) first hits a box, shaded by the face's direction; 0 = nothing. */
    static int trace(View view, double vx, double vy) {
        double[] o = toModel(view, vx, vy, 100);
        double[] d = toModel(view, 0, 0, -1);
        double best = Double.MAX_VALUE;
        int color = 0;
        for (Box box : view.boxes()) {
            double[] lo = {box.x0() - 8, box.y0() - 8, box.z0() - 8}, hi = {box.x1() - 8, box.y1() - 8, box.z1() - 8};
            double tMin = -Double.MAX_VALUE, tMax = Double.MAX_VALUE;
            int axis = -1;
            boolean miss = false;
            for (int i = 0; i < 3; i++) {
                if (Math.abs(d[i]) < 1e-12) {
                    if (o[i] < lo[i] || o[i] > hi[i]) miss = true;
                    continue;
                }
                double t0 = (lo[i] - o[i]) / d[i], t1 = (hi[i] - o[i]) / d[i];
                if (t0 > t1) {
                    double t = t0;
                    t0 = t1;
                    t1 = t;
                }
                if (t0 > tMin) {
                    tMin = t0;
                    axis = i;
                }
                tMax = Math.min(tMax, t1);
            }
            if (miss || axis < 0 || tMin > tMax || tMin >= best) continue;
            int face = switch (axis) {
                case 0 -> d[0] > 0 ? WEST : EAST;
                case 1 -> d[1] > 0 ? DOWN : UP;
                default -> d[2] > 0 ? NORTH : SOUTH;
            };
            FaceTex tex = box.faces()[face];
            if (tex == null) continue;
            double x = o[0] + d[0] * tMin + 8, y = o[1] + d[1] * tMin + 8, z = o[2] + d[2] * tMin + 8;
            double w = box.x1() - box.x0(), h = box.y1() - box.y0(), dz = box.z1() - box.z0();
            double tu, tv;
            switch (face) {
                case UP -> {
                    tu = (x - box.x0()) / w;
                    tv = (z - box.z0()) / dz;
                }
                case DOWN -> {
                    tu = (x - box.x0()) / w;
                    tv = (box.z1() - z) / dz;
                }
                case NORTH -> {
                    tu = (box.x1() - x) / w;
                    tv = (box.y1() - y) / h;
                }
                case SOUTH -> {
                    tu = (x - box.x0()) / w;
                    tv = (box.y1() - y) / h;
                }
                case WEST -> {
                    tu = (z - box.z0()) / dz;
                    tv = (box.y1() - y) / h;
                }
                default -> {
                    tu = (box.z1() - z) / dz;
                    tv = (box.y1() - y) / h;
                }
            }
            int argb = tex.sample(Math.clamp(tu, 0, 1), Math.clamp(tv, 0, 1));
            if ((argb >>> 24) < 128) continue;
            best = tMin;
            color = shade(argb, shadeOf(view, face));
        }
        return color;
    }

    /** Light from the top left: top faces full, faces turned left a bit darker, faces turned right darker still. */
    static double shadeOf(View view, int face) {
        double[] n = switch (face) {
            case DOWN -> new double[]{0, -1, 0};
            case UP -> new double[]{0, 1, 0};
            case NORTH -> new double[]{0, 0, -1};
            case SOUTH -> new double[]{0, 0, 1};
            case WEST -> new double[]{-1, 0, 0};
            default -> new double[]{1, 0, 0};
        };
        double[] v = toView(view, n[0], n[1], n[2]);
        if (v[1] > 0.5) return 1.0;
        if (v[1] < -0.5) return 0.5;
        return v[0] < 0 ? 0.86 : 0.66;
    }

    static int shade(int argb, double f) {
        int r = (int) Math.round(((argb >> 16) & 0xFF) * f), g = (int) Math.round(((argb >> 8) & 0xFF) * f);
        int b = (int) Math.round((argb & 0xFF) * f);
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    /** Source-over blend of two ARGB colours (not premultiplied). */
    static int over(int src, int dst) {
        double sa = (src >>> 24) / 255.0, da = (dst >>> 24) / 255.0;
        double a = sa + da * (1 - sa);
        if (a <= 0) return 0;
        int[] c = new int[3];
        for (int i = 0; i < 3; i++) {
            int shift = 16 - 8 * i;
            double s = (src >> shift) & 0xFF, d = (dst >> shift) & 0xFF;
            c[i] = (int) Math.round((s * sa + d * da * (1 - sa)) / a);
        }
        return (int) Math.round(a * 255) << 24 | c[0] << 16 | c[1] << 8 | c[2];
    }

    // ---------------------------------------------------------------- preview

    /** Each variant on a dark and a light background, plus at 64 and 32 px as launchers show it. */
    static BufferedImage sheet(List<View> views, List<BufferedImage> logos) {
        int cellW = 2 * 256 + 3 * 16 + 64 + 16 + 32 + 16;
        int cellH = 256 + 2 * 16;
        BufferedImage out = new BufferedImage(cellW, cellH * views.size(), BufferedImage.TYPE_INT_ARGB);
        int[] backgrounds = {0xFF1E1F22, 0xFFEDEDED};
        for (int i = 0; i < views.size(); i++) {
            int y = i * cellH;
            fill(out, 0, y, cellW, cellH, 0xFF3A3A3A);
            for (int b = 0; b < 2; b++) {
                int x = 16 + b * (256 + 16);
                fill(out, x, y + 16, 256, 256, backgrounds[b]);
                blit(out, scaled(logos.get(i), 256), x, y + 16);
            }
            int x = 16 + 2 * (256 + 16);
            fill(out, x, y + 16, 64, 64, backgrounds[0]);
            blit(out, scaled(logos.get(i), 64), x, y + 16);
            fill(out, x, y + 96, 64, 64, backgrounds[1]);
            blit(out, scaled(logos.get(i), 64), x, y + 96);
            fill(out, x + 80, y + 16, 32, 32, backgrounds[0]);
            blit(out, scaled(logos.get(i), 32), x + 80, y + 16);
            fill(out, x + 80, y + 96, 32, 32, backgrounds[1]);
            blit(out, scaled(logos.get(i), 32), x + 80, y + 96);
        }
        return out;
    }

    /** Box-filter downscale by an integer factor. */
    static BufferedImage scaled(BufferedImage image, int size) {
        int f = image.getWidth() / size;
        BufferedImage out = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                double r = 0, g = 0, b = 0, a = 0;
                for (int j = 0; j < f; j++) {
                    for (int i = 0; i < f; i++) {
                        int c = image.getRGB(x * f + i, y * f + j);
                        double al = (c >>> 24) / 255.0;
                        r += ((c >> 16) & 0xFF) * al;
                        g += ((c >> 8) & 0xFF) * al;
                        b += (c & 0xFF) * al;
                        a += al;
                    }
                }
                if (a <= 0) continue;
                out.setRGB(x, y, (int) Math.round(a / (f * f) * 255) << 24 | (int) Math.round(r / a) << 16
                        | (int) Math.round(g / a) << 8 | (int) Math.round(b / a));
            }
        }
        return out;
    }

    static void fill(BufferedImage out, int x0, int y0, int w, int h, int argb) {
        for (int y = y0; y < y0 + h; y++) for (int x = x0; x < x0 + w; x++) out.setRGB(x, y, argb);
    }

    static void blit(BufferedImage out, BufferedImage image, int x0, int y0) {
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                out.setRGB(x0 + x, y0 + y, over(image.getRGB(x, y), out.getRGB(x0 + x, y0 + y)));
            }
        }
    }
}
