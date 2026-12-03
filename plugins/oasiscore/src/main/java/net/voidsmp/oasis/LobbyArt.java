package net.voidsmp.oasis;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Rotation;
import org.bukkit.World;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.MapMeta;
import org.bukkit.map.MapCanvas;
import org.bukkit.map.MapRenderer;
import org.bukkit.map.MapView;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

final class LobbyArt {
    private static final int WALL_Z = -13;

    private LobbyArt() {}

    static void install(JavaPlugin plugin, World world, int platformY) {
        Path file = plugin.getDataFolder().toPath().resolve("lobby-art.png");
        if (!Files.isRegularFile(file)) return;
        BufferedImage source;
        try {
            source = ImageIO.read(file.toFile());
            if (source == null) throw new IOException("Unsupported artwork format");
        } catch (IOException e) {
            plugin.getLogger().warning("Could not load lobby artwork: " + e.getMessage());
            return;
        }
        BufferedImage art = new BufferedImage(512, 256, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = art.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        graphics.drawImage(source, 0, 0, 512, 256, null);
        graphics.dispose();

        for (int panel = 0; panel < 2; panel++) {
            int left = panel == 0 ? -10 : 9;
            int base = platformY + 2;
            removeOriginalDisplay(plugin, world, panel, base);
            for (int dx = -1; dx <= 2; dx++) {
                for (int dy = -1; dy <= 2; dy++) {
                    boolean trim = dx < 0 || dx > 1 || dy < 0 || dy > 1;
                    world.getBlockAt(left + dx, base + dy, WALL_Z).setType(trim
                            ? Material.WAXED_OXIDIZED_CUT_COPPER : Material.POLISHED_DEEPSLATE, false);
                }
            }
            for (int row = 0; row < 2; row++) {
                for (int column = 0; column < 2; column++) {
                    var key = new NamespacedKey(plugin, "lobby_art_" + panel + "_" + row + "_" + column);
                    var tile = art.getSubimage((panel * 2 + column) * 128, row * 128, 128, 128);
                    int y = base + 1 - row;
                    ItemStack item = createTile(world, key, tile);
                    installFrame(world, key, item, left + column, y, WALL_Z + 1, BlockFace.SOUTH);
                    var backKey = new NamespacedKey(plugin, key.getKey() + "_back");
                    installFrame(world, backKey, item, left + 1 - column, y, WALL_Z - 1, BlockFace.NORTH);
                }
            }
        }
        plugin.getLogger().info("Installed two lobby artwork panels.");
    }

    private static void removeOriginalDisplay(JavaPlugin plugin, World world, int panel, int base) {
        var marker = new NamespacedKey(plugin, "relocated_lobby_art_" + panel);
        if (world.getPersistentDataContainer().has(marker)) return;
        int left = panel == 0 ? -12 : 11;
        world.getChunkAt(left >> 4, 0);
        var center = new Location(world, left + 1, base + 1, 4.25);
        for (ItemFrame frame : world.getNearbyEntitiesByType(ItemFrame.class, center, 2.0, 2.0, 0.5)) {
            if (frame.getPersistentDataContainer().getKeys().stream()
                    .anyMatch(key -> key.getNamespace().equals(marker.getNamespace())
                            && key.getKey().startsWith("lobby_art_" + panel + "_"))) {
                frame.remove();
            }
        }
        for (int dx = -1; dx <= 2; dx++) {
            for (int dy = -1; dy <= 2; dy++) {
                var block = world.getBlockAt(left + dx, base + dy, 3);
                boolean trim = dx < 0 || dx > 1 || dy < 0 || dy > 1;
                var expected = trim ? Material.WAXED_OXIDIZED_CUT_COPPER : Material.POLISHED_DEEPSLATE;
                if (block.getType() == expected) block.setType(Material.AIR, false);
            }
        }
        world.getPersistentDataContainer().set(marker, PersistentDataType.BYTE, (byte) 1);
    }

    private static ItemStack createTile(World world, NamespacedKey key, BufferedImage tile) {
        var data = world.getPersistentDataContainer();
        Integer mapId = data.get(key, PersistentDataType.INTEGER);
        MapView map = mapId == null ? null : Bukkit.getMap(mapId);
        if (map == null) {
            map = Bukkit.createMap(world);
            data.set(key, PersistentDataType.INTEGER, map.getId());
        }
        map.setTrackingPosition(false);
        map.setLocked(true);
        for (MapRenderer renderer : map.getRenderers()) map.removeRenderer(renderer);
        map.addRenderer(new MapRenderer() {
            private boolean drawn;

            @Override
            public void render(MapView view, MapCanvas canvas, Player viewer) {
                if (!drawn) {
                    canvas.drawImage(0, 0, tile);
                    drawn = true;
                }
            }
        });
        ItemStack item = new ItemStack(Material.FILLED_MAP);
        MapMeta meta = (MapMeta) item.getItemMeta();
        meta.setMapView(map);
        item.setItemMeta(meta);
        return item;
    }

    private static void installFrame(World world, NamespacedKey key, ItemStack item,
                                     int x, int y, int z, BlockFace facing) {
        Location position = new Location(world, x + 0.5, y + 0.5, z + 0.5);
        ItemFrame existing = world.getNearbyEntitiesByType(ItemFrame.class, position, 1.0).stream()
                .filter(frame -> frame.getPersistentDataContainer().has(key)).findFirst().orElse(null);
        if (existing == null) {
            existing = world.spawn(position, ItemFrame.class, frame -> {
                frame.setFacingDirection(facing, true);
                frame.setFixed(true);
                frame.setInvulnerable(true);
                frame.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) 1);
            });
        }
        existing.setFacingDirection(facing, true);
        existing.setRotation(Rotation.NONE);
        existing.setItem(item, false);
    }
}
