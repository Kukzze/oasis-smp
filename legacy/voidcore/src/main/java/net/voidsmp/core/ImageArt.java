package net.voidsmp.core;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.server.MapInitializeEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.MapMeta;
import org.bukkit.map.MapCanvas;
import org.bukkit.map.MapPalette;
import org.bukkit.map.MapRenderer;
import org.bukkit.map.MapView;
import org.bukkit.plugin.java.JavaPlugin;

/** Turns images from plugins/VoidCore/images into wall maps and giant sky pixel art. */
@SuppressWarnings("deprecation")
final class ImageArt implements Listener {

    private static final int SKY_SIZE = 96;
    private static final int SKY_Z = -80;
    private static final int SKY_BOTTOM = 100;

    private final JavaPlugin plugin;
    private final File folder;
    private final File registryFile;
    private final YamlConfiguration registry;

    ImageArt(JavaPlugin plugin) {
        this.plugin = plugin;
        this.folder = new File(plugin.getDataFolder(), "images");
        this.registryFile = new File(plugin.getDataFolder(), "image-maps.yml");
        this.registry = YamlConfiguration.loadConfiguration(registryFile);
    }

    /** Re-attaches renderers for maps created earlier (they are not persisted by the server). */
    void start() {
        ConfigurationSection maps = registry.getConfigurationSection("maps");
        if (maps == null) {
            return;
        }
        for (String key : maps.getKeys(false)) {
            MapView view = Bukkit.getMap(Integer.parseInt(key));
            if (view != null) {
                attach(view);
            }
        }
    }

    @EventHandler
    public void onMapInit(MapInitializeEvent event) {
        if (registry.contains("maps." + event.getMap().getId())) {
            attach(event.getMap());
        }
    }

    // ------------------------------------------------------------------ maps

    String giveMaps(String name, int cols, int rows, Player target) throws IOException {
        BufferedImage source = load(name);
        World world = target.getWorld();
        List<ItemStack> items = new ArrayList<>();
        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < cols; col++) {
                MapView view = Bukkit.createMap(world);
                view.setTrackingPosition(false);
                view.setUnlimitedTracking(false);
                view.setLocked(true);
                String path = "maps." + view.getId();
                registry.set(path + ".image", name);
                registry.set(path + ".col", col);
                registry.set(path + ".row", row);
                registry.set(path + ".cols", cols);
                registry.set(path + ".rows", rows);
                attach(view, source);
                ItemStack map = new ItemStack(Material.FILLED_MAP);
                String label = name + " " + (row * cols + col + 1) + "/" + (cols * rows)
                        + " (row " + (row + 1) + ", col " + (col + 1) + ")";
                map.editMeta(MapMeta.class, meta -> {
                    meta.setMapView(view);
                    meta.displayName(Component.text(label, NamedTextColor.AQUA));
                });
                items.add(map);
            }
        }
        registry.save(registryFile);
        items.add(new ItemStack(Material.GLOW_ITEM_FRAME, cols * rows));
        target.getInventory().addItem(items.toArray(ItemStack[]::new)).values()
                .forEach(left -> target.getWorld().dropItem(target.getLocation(), left));
        return "Gave " + target.getName() + " " + (cols * rows) + " image maps of '" + name + "' plus glow item frames.";
    }

    private void attach(MapView view) {
        try {
            attach(view, load(registry.getString("maps." + view.getId() + ".image")));
        } catch (IOException e) {
            plugin.getLogger().warning("Image map " + view.getId() + ": " + e.getMessage());
        }
    }

    private void attach(MapView view, BufferedImage source) {
        String path = "maps." + view.getId();
        int cols = registry.getInt(path + ".cols", 1);
        int rows = registry.getInt(path + ".rows", 1);
        int col = registry.getInt(path + ".col");
        int row = registry.getInt(path + ".row");
        BufferedImage full = dither(scale(source, cols * 128, rows * 128));
        BufferedImage tile = full.getSubimage(col * 128, row * 128, 128, 128);
        view.getRenderers().forEach(view::removeRenderer);
        view.addRenderer(new MapRenderer(false) {
            private boolean drawn;

            @Override
            public void render(MapView map, MapCanvas canvas, Player player) {
                if (!drawn) {
                    canvas.drawImage(0, 0, tile);
                    drawn = true;
                }
            }
        });
    }

    // ------------------------------------------------------------------ sky art

    String skyArt(String name, World world) throws IOException {
        BufferedImage image = scale(load(name), SKY_SIZE, SKY_SIZE);
        int x0 = -SKY_SIZE / 2;
        int top = SKY_BOTTOM + SKY_SIZE - 1;
        for (int py = 0; py < SKY_SIZE; py++) {
            for (int px = 0; px < SKY_SIZE; px++) {
                Color color = new Color(image.getRGB(px, py));
                world.getBlockAt(x0 + px, top - py, SKY_Z).setType(nearestBlock(color), false);
            }
        }
        text(world, "MOD MADE BY", top + 34, Material.PEARLESCENT_FROGLIGHT);
        text(world, "KUKZZE", top + 17, Material.OCHRE_FROGLIGHT);
        return "Sky art of '" + name + "' built at z=" + SKY_Z + ", y " + SKY_BOTTOM + "-" + (top + 34) + ".";
    }

    private static void text(World world, String text, int topY, Material material) {
        int scale = 2;
        int width = text.length() * 6 * scale - scale;
        int x = -width / 2;
        for (char c : text.toCharArray()) {
            String[] glyph = GLYPHS.getOrDefault(c, GLYPHS.get(' '));
            for (int row = 0; row < 7; row++) {
                for (int column = 0; column < 5; column++) {
                    if (glyph[row].charAt(column) != '1') {
                        continue;
                    }
                    for (int sx = 0; sx < scale; sx++) {
                        for (int sy = 0; sy < scale; sy++) {
                            world.getBlockAt(x + column * scale + sx, topY - row * scale - sy, SKY_Z).setType(material, false);
                        }
                    }
                }
            }
            x += 6 * scale;
        }
    }

    private static final java.util.Map<Character, String[]> GLYPHS = java.util.Map.ofEntries(
            java.util.Map.entry(' ', new String[] {"00000", "00000", "00000", "00000", "00000", "00000", "00000"}),
            java.util.Map.entry('M', new String[] {"10001", "11011", "10101", "10101", "10001", "10001", "10001"}),
            java.util.Map.entry('O', new String[] {"01110", "10001", "10001", "10001", "10001", "10001", "01110"}),
            java.util.Map.entry('D', new String[] {"11110", "10001", "10001", "10001", "10001", "10001", "11110"}),
            java.util.Map.entry('A', new String[] {"01110", "10001", "10001", "11111", "10001", "10001", "10001"}),
            java.util.Map.entry('E', new String[] {"11111", "10000", "10000", "11110", "10000", "10000", "11111"}),
            java.util.Map.entry('B', new String[] {"11110", "10001", "10001", "11110", "10001", "10001", "11110"}),
            java.util.Map.entry('Y', new String[] {"10001", "10001", "01010", "00100", "00100", "00100", "00100"}),
            java.util.Map.entry('K', new String[] {"10001", "10010", "10100", "11000", "10100", "10010", "10001"}),
            java.util.Map.entry('U', new String[] {"10001", "10001", "10001", "10001", "10001", "10001", "01110"}),
            java.util.Map.entry('Z', new String[] {"11111", "00001", "00010", "00100", "01000", "10000", "11111"}));

    private record Swatch(Material material, int r, int g, int b) { }

    private static final List<Swatch> SWATCHES = List.of(
            new Swatch(Material.WHITE_CONCRETE, 207, 213, 214), new Swatch(Material.CALCITE, 223, 224, 220),
            new Swatch(Material.SNOW_BLOCK, 249, 254, 254), new Swatch(Material.LIGHT_GRAY_CONCRETE, 125, 125, 115),
            new Swatch(Material.SMOOTH_STONE, 158, 158, 158), new Swatch(Material.ANDESITE, 136, 136, 136),
            new Swatch(Material.STONE, 125, 125, 125), new Swatch(Material.TUFF, 108, 109, 102),
            new Swatch(Material.GRAY_CONCRETE, 54, 57, 61), new Swatch(Material.DEEPSLATE, 80, 80, 82),
            new Swatch(Material.COBBLED_DEEPSLATE, 77, 77, 80), new Swatch(Material.POLISHED_BLACKSTONE, 53, 48, 56),
            new Swatch(Material.BLACKSTONE, 42, 36, 41), new Swatch(Material.BLACK_CONCRETE, 8, 10, 15),
            new Swatch(Material.CYAN_CONCRETE, 21, 119, 136), new Swatch(Material.LIGHT_BLUE_CONCRETE, 35, 137, 198),
            new Swatch(Material.DIAMOND_BLOCK, 98, 237, 228), new Swatch(Material.TERRACOTTA, 152, 94, 67),
            new Swatch(Material.WHITE_TERRACOTTA, 209, 178, 161), new Swatch(Material.LIGHT_GRAY_TERRACOTTA, 135, 106, 97),
            new Swatch(Material.BROWN_CONCRETE, 96, 59, 31), new Swatch(Material.ORANGE_CONCRETE, 224, 97, 0),
            new Swatch(Material.YELLOW_CONCRETE, 240, 175, 21), new Swatch(Material.RED_CONCRETE, 142, 32, 32),
            new Swatch(Material.BLUE_CONCRETE, 44, 46, 143), new Swatch(Material.GREEN_CONCRETE, 73, 91, 36),
            new Swatch(Material.PINK_CONCRETE, 213, 101, 142), new Swatch(Material.PURPLE_CONCRETE, 100, 31, 156));

    private static Material nearestBlock(Color color) {
        Swatch best = SWATCHES.getFirst();
        double bestDistance = Double.MAX_VALUE;
        for (Swatch swatch : SWATCHES) {
            double dr = color.getRed() - swatch.r();
            double dg = color.getGreen() - swatch.g();
            double db = color.getBlue() - swatch.b();
            double distance = 0.3 * dr * dr + 0.59 * dg * dg + 0.11 * db * db;
            if (distance < bestDistance) {
                bestDistance = distance;
                best = swatch;
            }
        }
        return best.material();
    }

    // ------------------------------------------------------------------ image helpers

    private BufferedImage load(String name) throws IOException {
        for (String extension : new String[] {".png", ".jpg", ".jpeg"}) {
            File file = new File(folder, name + extension);
            if (file.isFile()) {
                BufferedImage image = ImageIO.read(file);
                if (image != null) {
                    return image;
                }
            }
        }
        throw new IOException("No image named '" + name + "' in " + folder.getPath());
    }

    private static BufferedImage scale(BufferedImage source, int width, int height) {
        BufferedImage scaled = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = scaled.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        graphics.drawImage(source, 0, 0, width, height, null);
        graphics.dispose();
        return scaled;
    }

    /** Floyd-Steinberg dithering onto the map palette so photos keep their shading. */
    private static BufferedImage dither(BufferedImage image) {
        int width = image.getWidth();
        int height = image.getHeight();
        float[][][] buffer = new float[height][width][3];
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int rgb = image.getRGB(x, y);
                buffer[y][x][0] = (rgb >> 16) & 0xFF;
                buffer[y][x][1] = (rgb >> 8) & 0xFF;
                buffer[y][x][2] = rgb & 0xFF;
            }
        }
        BufferedImage out = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int r = clamp(buffer[y][x][0]);
                int g = clamp(buffer[y][x][1]);
                int b = clamp(buffer[y][x][2]);
                Color matched = MapPalette.getColor(MapPalette.matchColor(r, g, b));
                out.setRGB(x, y, matched.getRGB());
                float[] error = {r - matched.getRed(), g - matched.getGreen(), b - matched.getBlue()};
                spread(buffer, x + 1, y, error, 7 / 16f);
                spread(buffer, x - 1, y + 1, error, 3 / 16f);
                spread(buffer, x, y + 1, error, 5 / 16f);
                spread(buffer, x + 1, y + 1, error, 1 / 16f);
            }
        }
        return out;
    }

    private static void spread(float[][][] buffer, int x, int y, float[] error, float weight) {
        if (y < buffer.length && x >= 0 && x < buffer[0].length) {
            for (int c = 0; c < 3; c++) {
                buffer[y][x][c] += error[c] * weight;
            }
        }
    }

    private static int clamp(float value) {
        return Math.max(0, Math.min(255, Math.round(value)));
    }
}
