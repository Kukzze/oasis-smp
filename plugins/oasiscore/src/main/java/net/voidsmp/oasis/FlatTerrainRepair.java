package net.voidsmp.oasis;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Queue;
import java.util.regex.Pattern;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

final class FlatTerrainRepair {
    private static final Pattern REGION = Pattern.compile("r\\.(-?\\d+)\\.(-?\\d+)\\.mca");
    private record ChunkPosition(int x, int z) {}

    static void run(JavaPlugin plugin, World world) {
        var marker = new NamespacedKey(plugin, "legacy_flat_floor_removed");
        if (world.getPersistentDataContainer().has(marker)) return;
        Queue<ChunkPosition> chunks = new ArrayDeque<>();
        Path regionFolder = world.getWorldFolder().toPath().resolve("region");
        if (!Files.isDirectory(regionFolder)) {
            World primary = Bukkit.getWorlds().getFirst();
            regionFolder = primary.getWorldFolder().toPath().getParent().getParent()
                    .resolve(world.getKey().getNamespace()).resolve(world.getKey().getKey()).resolve("region");
        }
        try (var files = Files.list(regionFolder)) {
            for (Path file : files.toList()) {
                var match = REGION.matcher(file.getFileName().toString());
                if (!match.matches()) continue;
                int baseX = Integer.parseInt(match.group(1)) * 32;
                int baseZ = Integer.parseInt(match.group(2)) * 32;
                try (var input = new RandomAccessFile(file.toFile(), "r")) {
                    for (int slot = 0; slot < 1024; slot++) {
                        if (input.readInt() != 0) chunks.add(new ChunkPosition(baseX + slot % 32, baseZ + slot / 32));
                    }
                }
            }
        } catch (IOException error) {
            plugin.getLogger().warning("Could not read existing regions for " + world.getName() + ": " + error);
            return;
        }
        repairNext(plugin, world, marker, chunks, 0, false);
    }

    private static void repairNext(JavaPlugin plugin, World world, NamespacedKey marker,
                                   Queue<ChunkPosition> pending, int removed, boolean failed) {
        ChunkPosition next = pending.poll();
        if (next == null) {
            if (!failed) world.getPersistentDataContainer().set(marker, PersistentDataType.BYTE, (byte) 1);
            plugin.getLogger().info("Removed " + removed + " legacy flat columns in " + world.getName()
                    + (failed ? " (some chunks could not be read)." : "."));
            return;
        }
        world.getChunkAtAsync(next.x, next.z, false).whenComplete((chunk, error) -> {
            if (!plugin.isEnabled()) return;
            Bukkit.getScheduler().runTask(plugin, () -> {
                int cleared = chunk == null ? 0 : clear(chunk);
                repairNext(plugin, world, marker, pending, removed + cleared, failed || error != null);
            });
        });
    }

    private static int clear(Chunk chunk) {
        int y = chunk.getWorld().getMinHeight();
        int cleared = 0;
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                if (chunk.getBlock(x, y, z).getType() != Material.BEDROCK
                        || chunk.getBlock(x, y + 1, z).getType() != Material.DIRT
                        || chunk.getBlock(x, y + 2, z).getType() != Material.DIRT
                        || chunk.getBlock(x, y + 3, z).getType() != Material.GRASS_BLOCK) continue;
                for (int h = 0; h < 4; h++) chunk.getBlock(x, y + h, z).setType(Material.AIR, false);
                cleared++;
            }
        }
        return cleared;
    }
}
