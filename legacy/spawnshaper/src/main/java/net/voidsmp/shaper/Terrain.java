package net.voidsmp.shaper;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.List;

import javax.imageio.ImageIO;

import org.bukkit.HeightMap;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.util.BoundingBox;

/** Column analysis, structure classification and image helpers shared by every job. */
final class Terrain {

    static final int NONE = Integer.MIN_VALUE;

    private Terrain() {
    }

    /** Liquids and blocks that sit in or on water; a column topped by these is a lake, river or sea. */
    static boolean fluidLike(Material m) {
        return m == Material.WATER || m == Material.LAVA || m == Material.BUBBLE_COLUMN || m == Material.ICE
                || m == Material.FROSTED_ICE || m == Material.KELP || m == Material.KELP_PLANT
                || m == Material.SEAGRASS || m == Material.TALL_SEAGRASS;
    }

    static boolean liquid(Material m) {
        return m == Material.WATER || m == Material.LAVA || m == Material.BUBBLE_COLUMN;
    }

    /** Wooden parts of trees and huge mushrooms (never decay on their own). */
    static boolean treeLike(Material m) {
        return Tag.LOGS.isTagged(m) || m == Material.MUSHROOM_STEM || m == Material.BROWN_MUSHROOM_BLOCK
                || m == Material.RED_MUSHROOM_BLOCK || m == Material.BEE_NEST || m == Material.COCOA
                || m == Material.MANGROVE_ROOTS;
    }

    static boolean leaves(Material m) {
        return Tag.LEAVES.isTagged(m);
    }

    /** Anything standing on the ground rather than being the ground. */
    static boolean vegetation(Material m) {
        return treeLike(m) || leaves(m) || !m.isSolid() || m == Material.PUMPKIN || m == Material.MELON
                || m == Material.BAMBOO || m == Material.CACTUS;
    }

    private static final int FLOAT_MIN_Y = 150;
    private static final int FLOAT_GAP = 20;

    /**
     * ground = highest real ground block, top = highest non-air block, fluid = surface of water on top (or NONE),
     * limit = highest y that belongs to this column (below any floating mass and the ceiling).
     */
    record Column(int ground, int top, int fluid, int limit) {
    }

    static Column column(World w, int x, int z, int ceiling) {
        int minY = w.getMinHeight() + 1;
        int limit = Math.min(w.getHighestBlockYAt(x, z, HeightMap.WORLD_SURFACE), ceiling);
        int y = limit;
        int top = NONE;
        int fluid = NONE;
        while (y > minY) {
            Material m = w.getBlockAt(x, y, z).getType();
            if (m.isAir()) {
                y--;
                continue;
            }
            if (top == NONE) {
                top = y;
            }
            if (fluidLike(m)) {
                if (fluid == NONE) {
                    fluid = y;
                }
                y--;
                continue;
            }
            if (vegetation(m)) {
                y--;
                continue;
            }
            if (y >= FLOAT_MIN_Y) {
                int below = y - 1;
                while (below > minY && !w.getBlockAt(x, below, z).getType().isAir()) {
                    below--;
                }
                int gap = 0;
                while (below - gap > minY && gap < FLOAT_GAP && w.getBlockAt(x, below - gap, z).getType().isAir()) {
                    gap++;
                }
                if (gap >= FLOAT_GAP) {
                    // a floating island or arch: nothing from here up belongs to this column
                    limit = below;
                    top = NONE;
                    fluid = NONE;
                    y = below;
                    continue;
                }
            }
            break;
        }
        return new Column(y, top == NONE ? y : top, fluid, limit);
    }

    static boolean inXZ(BoundingBox b, int x, int z) {
        return x >= Math.floor(b.getMinX()) && x <= Math.floor(b.getMaxX()) && z >= Math.floor(b.getMinZ()) && z <= Math.floor(b.getMaxZ());
    }

    /** Highest y that still belongs to the terrain under any floating structure covering the column. */
    static int ceilingAt(List<BoundingBox> floating, int x, int z) {
        int c = Integer.MAX_VALUE;
        for (BoundingBox b : floating) {
            if (inXZ(b, x, z)) {
                c = Math.min(c, (int) Math.floor(b.getMinY()) - 1);
            }
        }
        return c;
    }

    enum Kind { SURFACE, FLOATING, UNDERGROUND }

    static Kind classify(World w, BoundingBox b) {
        int x = (int) Math.floor(b.getCenterX());
        int z = (int) Math.floor(b.getCenterZ());
        int y = (int) Math.floor(b.getMinY()) - 1;
        int air = 0;
        while (y > w.getMinHeight() && air < 10 && w.getBlockAt(x, y, z).getType().isAir()) {
            air++;
            y--;
        }
        if (air >= 8) {
            return Kind.FLOATING;
        }
        Column c = column(w, x, z, Integer.MAX_VALUE);
        return b.getMaxY() < c.ground() - 4 ? Kind.UNDERGROUND : Kind.SURFACE;
    }

    static double smooth(double t) {
        t = Math.max(0, Math.min(1, t));
        return t * t * (3 - 2 * t);
    }

    // ------------------------------------------------------------ images

    private static final int[][] HEIGHT_STOPS = {
        {50, 0xc2b280}, {63, 0x8fbf6a}, {80, 0x6fa84f}, {95, 0x9cc25c}, {110, 0xc9c66a}, {125, 0xc9a46a},
        {145, 0xa07b55}, {170, 0x8a8a8a}, {200, 0xbdbdbd}, {240, 0xffffff},
    };

    static int lerp(int a, int b, double t) {
        int r = (int) Math.round(((a >> 16) & 255) + (((b >> 16) & 255) - ((a >> 16) & 255)) * t);
        int g = (int) Math.round(((a >> 8) & 255) + (((b >> 8) & 255) - ((a >> 8) & 255)) * t);
        int bl = (int) Math.round((a & 255) + ((b & 255) - (a & 255)) * t);
        return (r << 16) | (g << 8) | bl;
    }

    static int heightColor(int y) {
        if (y <= HEIGHT_STOPS[0][0]) {
            return HEIGHT_STOPS[0][1];
        }
        for (int i = 1; i < HEIGHT_STOPS.length; i++) {
            if (y <= HEIGHT_STOPS[i][0]) {
                double t = (y - HEIGHT_STOPS[i - 1][0]) / (double) (HEIGHT_STOPS[i][0] - HEIGHT_STOPS[i - 1][0]);
                return lerp(HEIGHT_STOPS[i - 1][1], HEIGHT_STOPS[i][1], t);
            }
        }
        return HEIGHT_STOPS[HEIGHT_STOPS.length - 1][1];
    }

    static int waterColor(int depth) {
        return lerp(0x5f9be0, 0x1f3f7a, Math.min(1, depth / 20.0));
    }

    static int shade(int rgb, double f) {
        int r = (int) Math.max(0, Math.min(255, ((rgb >> 16) & 255) * f));
        int g = (int) Math.max(0, Math.min(255, ((rgb >> 8) & 255) * f));
        int b = (int) Math.max(0, Math.min(255, (rgb & 255) * f));
        return (r << 16) | (g << 8) | b;
    }

    /** Relief map: hypsometric tint, hillshade, 10-block contours and water depth. */
    static BufferedImage relief(int n, int[] height, int[] fluid) {
        BufferedImage img = new BufferedImage(n, n, BufferedImage.TYPE_INT_RGB);
        for (int px = 0; px < n; px++) {
            for (int pz = 0; pz < n; pz++) {
                int i = px * n + pz;
                int h = height[i];
                if (h == NONE) {
                    continue;
                }
                int rgb;
                if (fluid != null && fluid[i] != NONE) {
                    rgb = waterColor(fluid[i] - h);
                } else {
                    rgb = heightColor(h);
                    int ul = px > 0 && pz > 0 ? height[(px - 1) * n + pz - 1] : h;
                    if (ul != NONE) {
                        rgb = shade(rgb, 1 + Math.max(-0.35, Math.min(0.35, (h - ul) * 0.07)));
                    }
                    int right = px + 1 < n ? height[(px + 1) * n + pz] : h;
                    int down = pz + 1 < n ? height[px * n + pz + 1] : h;
                    if ((right != NONE && Math.floorDiv(right, 10) != Math.floorDiv(h, 10)) || (down != NONE && Math.floorDiv(down, 10) != Math.floorDiv(h, 10))) {
                        rgb = shade(rgb, 0.72);
                    }
                }
                img.setRGB(px, pz, rgb);
            }
        }
        return img;
    }

    /** Grid every 100 blocks with coordinate labels every 200. */
    static void grid(BufferedImage img, int minX, int minZ, int scale) {
        Graphics2D g = img.createGraphics();
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 11));
        int n = img.getWidth();
        for (int p = 0; p < n; p++) {
            int wx = minX + p * scale;
            if (Math.floorMod(wx, 100) < scale) {
                g.setColor(Math.floorMod(wx, 500) < scale ? new Color(0, 0, 0, 120) : new Color(0, 0, 0, 50));
                g.drawLine(p, 0, p, img.getHeight());
                if (Math.floorMod(wx, 200) < scale) {
                    g.setColor(Color.BLACK);
                    g.drawString("x" + (wx - Math.floorMod(wx, 100)), p + 2, 12);
                }
            }
        }
        for (int p = 0; p < img.getHeight(); p++) {
            int wz = minZ + p * scale;
            if (Math.floorMod(wz, 100) < scale) {
                g.setColor(Math.floorMod(wz, 500) < scale ? new Color(0, 0, 0, 120) : new Color(0, 0, 0, 50));
                g.drawLine(0, p, n, p);
                if (Math.floorMod(wz, 200) < scale) {
                    g.setColor(Color.BLACK);
                    g.drawString("z" + (wz - Math.floorMod(wz, 100)), 2, p - 2);
                }
            }
        }
        g.dispose();
    }

    static void box(BufferedImage img, BoundingBox b, int minX, int minZ, int scale, Color color, String label) {
        Graphics2D g = img.createGraphics();
        g.setColor(color);
        int x1 = (int) ((b.getMinX() - minX) / scale);
        int z1 = (int) ((b.getMinZ() - minZ) / scale);
        int x2 = (int) ((b.getMaxX() - minX) / scale);
        int z2 = (int) ((b.getMaxZ() - minZ) / scale);
        g.drawRect(x1, z1, Math.max(1, x2 - x1), Math.max(1, z2 - z1));
        if (label != null) {
            g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 10));
            g.drawString(label, x1 + 2, z1 + 10);
        }
        g.dispose();
    }

    static void marker(BufferedImage img, int px, int pz, Color color, String label) {
        Graphics2D g = img.createGraphics();
        g.setColor(color);
        g.drawOval(px - 5, pz - 5, 10, 10);
        g.drawLine(px - 8, pz, px + 8, pz);
        g.drawLine(px, pz - 8, px, pz + 8);
        if (label != null) {
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 11));
            g.drawString(label, px + 8, pz - 8);
        }
        g.dispose();
    }

    static void save(BufferedImage img, File file) {
        try {
            file.getParentFile().mkdirs();
            ImageIO.write(img, "png", file);
        } catch (IOException e) {
            throw new IllegalStateException("could not write " + file, e);
        }
    }
}
