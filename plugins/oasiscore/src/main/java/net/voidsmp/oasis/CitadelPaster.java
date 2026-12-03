package net.voidsmp.oasis;

import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.BufferedInputStream;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.zip.GZIPInputStream;

/**
 * Pastes a Sponge v2 schematic (citadel.schem in the plugin folder) into the lobby world,
 * replacing the procedurally built hub. Runs once; progress is marked in the world's PDC.
 */
final class CitadelPaster {

    static final String SCHEMATIC = "citadel.schem";
    /** World offset of the schematic's minimum corner is computed so that its X/Z centre sits on 0,0. */
    static final int ORIGIN_Y = -60;
    /** Courtyard floor height in schematic coordinates (spawn and gates are placed by ground scan). */
    static final int SPAWN_Y = 140;
    private static final int BLOCKS_PER_TICK = 20000;

    private CitadelPaster() {}

    static NamespacedKey marker(JavaPlugin plugin) {
        return new NamespacedKey(plugin, "citadel_pasted_v1");
    }

    static boolean isPasted(JavaPlugin plugin, World world) {
        return world.getPersistentDataContainer().has(marker(plugin));
    }

    static int spawnY() {
        return ORIGIN_Y + SPAWN_Y;
    }

    /** Starts the paste if the schematic exists. Returns false when there is nothing to paste. */
    static boolean paste(JavaPlugin plugin, World world, Runnable onDone) {
        File file = new File(plugin.getDataFolder(), SCHEMATIC);
        if (!file.isFile()) {
            plugin.getLogger().warning("Citadel schematic not found: " + file);
            return false;
        }
        Schematic schem;
        try {
            schem = Schematic.read(file);
        } catch (IOException | RuntimeException error) {
            plugin.getLogger().severe("Could not read citadel schematic: " + error);
            return false;
        }
        int ox = -schem.width / 2, oz = -schem.length / 2;
        plugin.getLogger().info("Pasting citadel " + schem.width + "x" + schem.height + "x" + schem.length
                + " at " + ox + " " + ORIGIN_Y + " " + oz);

        BlockData[] palette = new BlockData[schem.palette.length];
        int unknown = 0;
        for (int i = 0; i < palette.length; i++) {
            palette[i] = resolve(schem.palette[i]);
            if (palette[i] == null) unknown++;
        }
        if (unknown > 0) plugin.getLogger().warning(unknown + " schematic block states were not recognised and are skipped.");

        // Bucket non-air blocks by chunk so each chunk is loaded once.
        Map<Long, List<long[]>> byChunk = new LinkedHashMap<>();
        int w = schem.width, l = schem.length;
        for (int idx = 0; idx < schem.blocks.length; idx++) {
            int id = schem.blocks[idx];
            BlockData data = palette[id];
            if (data == null || data.getMaterial().isAir()) continue;
            int x = idx % w + ox, z = (idx / w) % l + oz, y = idx / (w * l) + ORIGIN_Y;
            long key = (((long) (x >> 4)) << 32) ^ ((z >> 4) & 0xffffffffL);
            byChunk.computeIfAbsent(key, k -> new ArrayList<>()).add(new long[]{x, y, z, id});
        }

        clearOldHub(world);
        Queue<List<long[]>> queue = new ArrayDeque<>(byChunk.values());
        int[] placed = {0};
        Bukkit.getScheduler().runTaskTimer(plugin, task -> {
            int budget = BLOCKS_PER_TICK;
            while (budget > 0 && !queue.isEmpty()) {
                List<long[]> chunkBlocks = queue.poll();
                for (long[] b : chunkBlocks) {
                    world.getBlockAt((int) b[0], (int) b[1], (int) b[2]).setBlockData(palette[(int) b[3]], false);
                }
                budget -= chunkBlocks.size();
                placed[0] += chunkBlocks.size();
            }
            if (!queue.isEmpty()) return;
            task.cancel();
            int signs = applySigns(world, schem, ox, oz);
            world.getPersistentDataContainer().set(marker(plugin), PersistentDataType.BYTE, (byte) 1);
            plugin.getLogger().info("Citadel pasted: " + placed[0] + " blocks, " + signs + " signs.");
            if (onDone != null) onDone.run();
        }, 1L, 1L);
        return true;
    }

    /** Puts the schematic's own blocks back inside the given world box (used to remove gates cleanly). */
    static void restore(JavaPlugin plugin, World world, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        Schematic schem;
        try {
            schem = Schematic.read(new File(plugin.getDataFolder(), SCHEMATIC));
        } catch (IOException | RuntimeException error) {
            plugin.getLogger().warning("Could not restore citadel blocks: " + error);
            return;
        }
        int ox = -schem.width / 2, oz = -schem.length / 2;
        Map<Integer, BlockData> cache = new HashMap<>();
        BlockData air = Material.AIR.createBlockData();
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                for (int y = minY; y <= maxY; y++) {
                    int sx = x - ox, sy = y - ORIGIN_Y, sz = z - oz;
                    BlockData data = air;
                    if (sx >= 0 && sy >= 0 && sz >= 0 && sx < schem.width && sy < schem.height && sz < schem.length) {
                        int id = schem.blocks[(sy * schem.length + sz) * schem.width + sx];
                        data = cache.computeIfAbsent(id, k -> resolve(schem.palette[k]));
                        if (data == null) data = air;
                    }
                    world.getBlockAt(x, y, z).setBlockData(data, false);
                }
            }
        }
    }

    /** Removes the procedural hub (platform, bridges, gates, holograms and map art). */
    private static void clearOldHub(World world) {
        int y0 = HubManager.HUB_Y - 45, y1 = HubManager.HUB_Y + 45;
        for (int cx = -5; cx <= 4; cx++) {
            for (int cz = -5; cz <= 4; cz++) {
                Chunk chunk = world.getChunkAt(cx, cz);
                for (Entity entity : chunk.getEntities()) {
                    if (!(entity instanceof Player)) entity.remove();
                }
                for (int x = 0; x < 16; x++) {
                    for (int z = 0; z < 16; z++) {
                        for (int y = y0; y <= y1; y++) {
                            var block = chunk.getBlock(x, y, z);
                            if (!block.getType().isAir()) block.setType(Material.AIR, false);
                        }
                    }
                }
            }
        }
    }

    private static BlockData resolve(String state) {
        String fixed = state.replace("minecraft:chain[", "minecraft:iron_chain[");
        if (fixed.equals("minecraft:chain")) fixed = "minecraft:iron_chain";
        try {
            return Bukkit.createBlockData(fixed);
        } catch (IllegalArgumentException first) {
            int bracket = fixed.indexOf('[');
            if (bracket < 0) return null;
            try {
                return Bukkit.createBlockData(fixed.substring(0, bracket));
            } catch (IllegalArgumentException second) {
                return null;
            }
        }
    }

    /** Restores sign text; container contents are intentionally not copied into the lobby. */
    private static int applySigns(World world, Schematic schem, int ox, int oz) {
        int count = 0;
        for (Map<String, Object> entity : schem.blockEntities) {
            String id = String.valueOf(entity.get("Id"));
            if (!id.endsWith("sign")) continue;
            int[] pos = (int[]) entity.get("Pos");
            Map<String, Object> copy = new LinkedHashMap<>(entity);
            copy.remove("Id");
            copy.remove("Pos");
            String cmd = "minecraft:data merge block " + (pos[0] + ox) + " " + (pos[1] + ORIGIN_Y) + " " + (pos[2] + oz)
                    + " " + Snbt.write(copy);
            String exec = "minecraft:execute in " + world.getKey() + " run " + cmd;
            try {
                if (Bukkit.dispatchCommand(Bukkit.getConsoleSender(), exec)) count++;
            } catch (RuntimeException ignored) {
                // A malformed sign is not worth failing the paste for.
            }
        }
        return count;
    }

    /** Minimal Sponge v2 reader. */
    static final class Schematic {
        int width, height, length;
        String[] palette;
        int[] blocks;
        List<Map<String, Object>> blockEntities = new ArrayList<>();

        @SuppressWarnings("unchecked")
        static Schematic read(File file) throws IOException {
            Map<String, Object> root;
            try (DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(new FileInputStream(file))))) {
                if (in.readByte() != 10) throw new IOException("Not an NBT compound");
                in.readUTF();
                root = (Map<String, Object>) Nbt.read(in, 10);
            }
            if (root.containsKey("Schematic")) root = (Map<String, Object>) root.get("Schematic");
            Schematic s = new Schematic();
            s.width = ((Number) root.get("Width")).intValue() & 0xffff;
            s.height = ((Number) root.get("Height")).intValue() & 0xffff;
            s.length = ((Number) root.get("Length")).intValue() & 0xffff;
            Map<String, Object> pal = (Map<String, Object>) root.get("Palette");
            s.palette = new String[pal.size()];
            for (var e : pal.entrySet()) s.palette[((Number) e.getValue()).intValue()] = e.getKey();
            byte[] data = (byte[]) root.get("BlockData");
            s.blocks = new int[s.width * s.height * s.length];
            int i = 0, idx = 0;
            while (i < data.length && idx < s.blocks.length) {
                int value = 0, shift = 0, b;
                do {
                    b = data[i++];
                    value |= (b & 0x7f) << shift;
                    shift += 7;
                } while ((b & 0x80) != 0);
                s.blocks[idx++] = value;
            }
            Object be = root.get("BlockEntities");
            if (be instanceof List<?> list) {
                for (Object o : list) s.blockEntities.add((Map<String, Object>) o);
            }
            return s;
        }
    }

    /** NBT values: Byte, Short, Integer, Long, Float, Double, byte[], String, List, Map, int[], long[]. */
    static final class Nbt {
        static Object read(DataInputStream in, int type) throws IOException {
            switch (type) {
                case 1: return in.readByte();
                case 2: return in.readShort();
                case 3: return in.readInt();
                case 4: return in.readLong();
                case 5: return in.readFloat();
                case 6: return in.readDouble();
                case 7: { byte[] a = new byte[in.readInt()]; in.readFully(a); return a; }
                case 8: return in.readUTF();
                case 9: {
                    int et = in.readByte(), n = in.readInt();
                    List<Object> list = new ArrayList<>(Math.max(n, 0));
                    for (int k = 0; k < n; k++) list.add(read(in, et));
                    return list;
                }
                case 10: {
                    Map<String, Object> map = new HashMap<>();
                    while (true) {
                        int t = in.readByte();
                        if (t == 0) return map;
                        String name = in.readUTF();
                        map.put(name, read(in, t));
                    }
                }
                case 11: { int[] a = new int[in.readInt()]; for (int k = 0; k < a.length; k++) a[k] = in.readInt(); return a; }
                case 12: { long[] a = new long[in.readInt()]; for (int k = 0; k < a.length; k++) a[k] = in.readLong(); return a; }
                default: throw new IOException("Bad NBT tag " + type);
            }
        }
    }

    static final class Snbt {
        static String write(Object v) {
            StringBuilder sb = new StringBuilder();
            append(sb, v);
            return sb.toString();
        }

        @SuppressWarnings("unchecked")
        private static void append(StringBuilder sb, Object v) {
            if (v instanceof Map<?, ?> map) {
                sb.append('{');
                boolean first = true;
                for (var e : ((Map<String, Object>) map).entrySet()) {
                    if (!first) sb.append(',');
                    first = false;
                    quote(sb, e.getKey());
                    sb.append(':');
                    append(sb, e.getValue());
                }
                sb.append('}');
            } else if (v instanceof List<?> list) {
                sb.append('[');
                for (int i = 0; i < list.size(); i++) {
                    if (i > 0) sb.append(',');
                    append(sb, list.get(i));
                }
                sb.append(']');
            } else if (v instanceof String s) {
                quote(sb, s);
            } else if (v instanceof Byte b) {
                sb.append(b).append('b');
            } else if (v instanceof Short s) {
                sb.append(s).append('s');
            } else if (v instanceof Long l) {
                sb.append(l).append('L');
            } else if (v instanceof Float f) {
                sb.append(f).append('f');
            } else if (v instanceof Double d) {
                sb.append(d).append('d');
            } else if (v instanceof byte[] a) {
                sb.append("[B;");
                for (int i = 0; i < a.length; i++) sb.append(i > 0 ? "," : "").append(a[i]).append('b');
                sb.append(']');
            } else if (v instanceof int[] a) {
                sb.append("[I;");
                for (int i = 0; i < a.length; i++) sb.append(i > 0 ? "," : "").append(a[i]);
                sb.append(']');
            } else if (v instanceof long[] a) {
                sb.append("[L;");
                for (int i = 0; i < a.length; i++) sb.append(i > 0 ? "," : "").append(a[i]).append('L');
                sb.append(']');
            } else {
                sb.append(v);
            }
        }

        private static void quote(StringBuilder sb, String s) {
            sb.append('"').append(s.replace("\\", "\\\\").replace("\"", "\\\"")).append('"');
        }
    }
}
