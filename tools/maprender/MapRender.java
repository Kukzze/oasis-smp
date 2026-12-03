import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.awt.image.BufferedImage;
import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.zip.GZIPInputStream;
import java.util.zip.InflaterInputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;

/**
 * Renders the overworld region files into web map layers:
 *  - terrain: real block colours with biome tints, water depth and hill shading (tiles at 2 blocks per pixel + overview)
 *  - biomes: seed-map style biome colours with contour lines and hill shading (tiles at 4 blocks per pixel + overview)
 *  - markers for structures, and a small height/colour grid around spawn for the 3D view.
 * Usage: java -cp gson.jar MapRender.java <region dir> <client jar> <out dir> <spawnX> <spawnZ>
 */
public class MapRender {
    static final int MIN_Y = -64;
    static ZipFile jar;
    static final Map<String, Integer> blockColor = new ConcurrentHashMap<>();
    static final Map<String, int[]> biomeTint = new ConcurrentHashMap<>(); // grass, foliage, water
    static final Map<String, Integer> biomeIds = new ConcurrentHashMap<>();
    static final List<String> biomeNames = new ArrayList<>();
    static BufferedImage grassMap;
    static BufferedImage foliageMap;

    record Region(int rx, int rz, int[] rgb2, short[] h2, byte[] biome4, short[] h4) {}
    record Start(String id, int x, int z) {}
    static final Map<Long, Region> regions = new ConcurrentHashMap<>();
    static final Map<String, Integer> misses = new ConcurrentHashMap<>();
    static final List<Start> starts = java.util.Collections.synchronizedList(new ArrayList<>());

    public static void main(String[] a) throws Exception {
        File regionDir = new File(a[0]);
        jar = new ZipFile(a[1]);
        File out = new File(a[2]);
        int spawnX = Integer.parseInt(a[3]);
        int spawnZ = Integer.parseInt(a[4]);
        grassMap = ImageIO.read(new ByteArrayInputStream(jarBytes("assets/minecraft/textures/colormap/grass.png")));
        foliageMap = ImageIO.read(new ByteArrayInputStream(jarBytes("assets/minecraft/textures/colormap/foliage.png")));
        long t0 = System.currentTimeMillis();
        ExecutorService pool = Executors.newFixedThreadPool(8, r -> {
            Thread t = new Thread(r);
            t.setPriority(Thread.MIN_PRIORITY);
            return t;
        });
        File[] files = regionDir.listFiles((d, n) -> n.matches("r\\.-?\\d+\\.-?\\d+\\.mca"));
        for (File f : files) {
            pool.submit(() -> {
                try {
                    region(f);
                } catch (Exception e) {
                    System.out.println("region " + f.getName() + ": " + e);
                }
            });
        }
        pool.shutdown();
        pool.awaitTermination(1, TimeUnit.HOURS);
        misses.entrySet().stream().sorted((p, q) -> q.getValue() - p.getValue()).limit(8).forEach(e -> System.out.println("miss " + e));
        System.out.println("parsed " + regions.size() + " regions in " + (System.currentTimeMillis() - t0) / 1000 + " s, " + starts.size() + " structure starts");
        assemble(out, spawnX, spawnZ);
        System.out.println("done in " + (System.currentTimeMillis() - t0) / 1000 + " s");
    }

    // ------------------------------------------------------------------ jar resources and colours

    static byte[] jarBytes(String path) throws IOException {
        ZipEntry e = jar.getEntry(path);
        return e == null ? null : jar.getInputStream(e).readAllBytes();
    }

    static int average(String texture) {
        try {
            byte[] b = jarBytes("assets/minecraft/textures/block/" + texture + ".png");
            if (b == null) return -1;
            BufferedImage img = ImageIO.read(new ByteArrayInputStream(b));
            int w = img.getWidth();
            long r = 0, g = 0, bl = 0, n = 0;
            for (int y = 0; y < Math.min(w, img.getHeight()); y++) {
                for (int x = 0; x < w; x++) {
                    int p = img.getRGB(x, y);
                    if ((p >>> 24) < 32) continue;
                    r += (p >> 16) & 255;
                    g += (p >> 8) & 255;
                    bl += p & 255;
                    n++;
                }
            }
            return n == 0 ? -1 : (int) (r / n) << 16 | (int) (g / n) << 8 | (int) (bl / n);
        } catch (IOException e) {
            return -1;
        }
    }

    static final String[] SUFFIXES = {"_stairs", "_slab", "_wall", "_fence_gate", "_fence", "_pressure_plate", "_button", "_carpet", "_pane", "_wall_sign", "_sign", "_wall_hanging_sign", "_hanging_sign"};

    static int baseColor(String name) {
        return blockColor.computeIfAbsent(name, n -> {
            String id = n.substring(n.indexOf(':') + 1);
            switch (id) {
                case "water", "bubble_column": return average("water_still");
                case "lava": return average("lava_still");
                case "grass_block": return average("grass_block_top");
                case "snow": return average("snow");
                case "air", "cave_air", "void_air", "barrier", "light": return -1;
                default: break;
            }
            for (String t : new String[] {id + "_top", id, id + "_side", id + "_still"}) {
                int c = average(t);
                if (c != -1) return c;
            }
            String base = id;
            for (String s : SUFFIXES) {
                if (base.endsWith(s)) {
                    base = base.substring(0, base.length() - s.length());
                    break;
                }
            }
            base = base.replace("_brick", "_bricks").replace("bricks_bricks", "bricks");
            for (String t : new String[] {base + "_top", base, base + "s", base + "_planks", base + "_block", base + "_wool", base.replace("_bricks", "_brick") + "s"}) {
                int c = average(t);
                if (c != -1) return c;
            }
            return 0x8a8a8a;
        });
    }

    static int tintKind(String name) {
        String id = name.substring(name.indexOf(':') + 1);
        return switch (id) {
            case "grass_block", "short_grass", "tall_grass", "fern", "large_fern", "sugar_cane", "bush" -> 1;
            case "oak_leaves", "jungle_leaves", "acacia_leaves", "dark_oak_leaves", "mangrove_leaves", "vine" -> 2;
            case "birch_leaves" -> 4;
            case "spruce_leaves" -> 5;
            case "water", "bubble_column" -> 3;
            case "lily_pad" -> 6;
            default -> 0;
        };
    }

    static int hex(JsonObject o, String key, int fallback) {
        if (o == null || !o.has(key)) return fallback;
        var v = o.get(key);
        if (v.isJsonPrimitive() && v.getAsJsonPrimitive().isString()) return Integer.parseInt(v.getAsString().replace("#", ""), 16);
        return v.getAsInt() & 0xffffff;
    }

    static int colormap(BufferedImage map, double temp, double down) {
        double t = Math.max(0, Math.min(1, temp));
        double d = Math.max(0, Math.min(1, down)) * t;
        int x = (int) ((1 - t) * 255);
        int y = (int) ((1 - d) * 255);
        return map.getRGB(x, y) & 0xffffff;
    }

    static int[] tints(String biome) {
        return biomeTint.computeIfAbsent(biome, b -> {
            int grass = 0x91bd59, foliage = 0x77ab2f, water = 0x3f76e4;
            try {
                String ns = b.substring(0, b.indexOf(':'));
                byte[] raw = jarBytes("data/" + ns + "/worldgen/biome/" + b.substring(b.indexOf(':') + 1) + ".json");
                if (raw != null) {
                    JsonObject j = JsonParser.parseString(new String(raw, StandardCharsets.UTF_8)).getAsJsonObject();
                    double temp = j.has("temperature") ? j.get("temperature").getAsDouble() : 0.8;
                    double down = j.has("downfall") ? j.get("downfall").getAsDouble() : 0.4;
                    JsonObject fx = j.has("effects") ? j.getAsJsonObject("effects") : null;
                    grass = hex(fx, "grass_color", colormap(grassMap, temp, down));
                    foliage = hex(fx, "foliage_color", colormap(foliageMap, temp, down));
                    water = hex(fx, "water_color", water);
                    String mod = fx != null && fx.has("grass_color_modifier") ? fx.get("grass_color_modifier").getAsString() : "";
                    if (mod.equals("dark_forest")) grass = ((grass & 0xfefefe) + 0x28340a) >> 1;
                    if (mod.equals("swamp")) grass = 0x6a7039;
                }
            } catch (Exception ignored) {
                // keep defaults
            }
            return new int[] {grass, foliage, water};
        });
    }

    static int multiply(int c, int tint) {
        int r = ((c >> 16) & 255) * ((tint >> 16) & 255) / 255;
        int g = ((c >> 8) & 255) * ((tint >> 8) & 255) / 255;
        int b = (c & 255) * (tint & 255) / 255;
        return r << 16 | g << 8 | b;
    }

    static int mix(int a, int b, double t) {
        int r = (int) (((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = (int) (((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = (int) ((a & 255) * (1 - t) + (b & 255) * t);
        return r << 16 | g << 8 | bl;
    }

    static int scale(int c, double f) {
        int r = Math.min(255, (int) (((c >> 16) & 255) * f));
        int g = Math.min(255, (int) (((c >> 8) & 255) * f));
        int b = Math.min(255, (int) ((c & 255) * f));
        return r << 16 | g << 8 | b;
    }

    static int colorOf(String block, String biome) {
        int c = baseColor(block);
        if (c == -1) return -1;
        int[] t = tints(biome);
        return switch (tintKind(block)) {
            case 1 -> multiply(c, t[0]);
            case 2 -> multiply(c, t[1]);
            case 3 -> multiply(c, t[2]);
            case 4 -> multiply(c, 0x80a755);
            case 5 -> multiply(c, 0x619961);
            case 6 -> multiply(c, 0x208030);
            default -> c;
        };
    }

    static int biomeId(String biome) {
        return biomeIds.computeIfAbsent(biome, b -> {
            synchronized (biomeNames) {
                biomeNames.add(b);
                return biomeNames.size() - 1;
            }
        });
    }

    // ------------------------------------------------------------------ NBT

    static Object tag(DataInputStream in, int type) throws IOException {
        switch (type) {
            case 1: return in.readByte();
            case 2: return in.readShort();
            case 3: return in.readInt();
            case 4: return in.readLong();
            case 5: return in.readFloat();
            case 6: return in.readDouble();
            case 7: { byte[] b = new byte[in.readInt()]; in.readFully(b); return b; }
            case 8: return in.readUTF();
            case 9: {
                int t = in.readByte();
                int n = in.readInt();
                List<Object> l = new ArrayList<>(Math.max(0, n));
                for (int i = 0; i < n; i++) l.add(tag(in, t));
                return l;
            }
            case 10: {
                Map<String, Object> m = new HashMap<>();
                for (int t = in.readByte(); t != 0; t = in.readByte()) m.put(in.readUTF(), tag(in, t));
                return m;
            }
            case 11: { int[] v = new int[in.readInt()]; for (int i = 0; i < v.length; i++) v[i] = in.readInt(); return v; }
            case 12: { long[] v = new long[in.readInt()]; for (int i = 0; i < v.length; i++) v[i] = in.readLong(); return v; }
            default: throw new IOException("bad tag " + type);
        }
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> map(Object o) { return (Map<String, Object>) o; }

    @SuppressWarnings("unchecked")
    static List<Object> list(Object o) { return o == null ? List.of() : (List<Object>) o; }

    // ------------------------------------------------------------------ region parsing

    static int heightAt(long[] hm, int i) {
        int vpl = (int) Math.ceil(256.0 / hm.length);
        int bits = 64 / vpl;
        return (int) ((hm[i / vpl] >>> ((i % vpl) * bits)) & ((1L << bits) - 1));
    }

    static Object firstName(Map<String, Object> m) {
        Object n = m.get("id");
        if (n == null) n = m.get("");
        return n != null ? n : m.get("Name");
    }

    static int paletteIndex(long[] data, int size, int minBits, int count, int i) {
        if (data == null || size <= 1) return 0;
        int bits = Math.max(minBits, 32 - Integer.numberOfLeadingZeros(size - 1));
        int vpl = 64 / bits;
        int v = (int) ((data[i / vpl] >>> ((i % vpl) * bits)) & ((1L << bits) - 1));
        return v < size ? v : 0;
    }

    static final class Chunk {
        final Map<String, Object>[] sections;
        @SuppressWarnings("unchecked")
        Chunk(List<Object> list) {
            sections = new Map[32];
            for (Object o : list) {
                Map<String, Object> s = map(o);
                int y = ((Number) s.get("Y")).intValue() + 8;
                if (y >= 0 && y < 32) sections[y] = s;
            }
        }
        Map<String, Object> section(int y) {
            int i = Math.floorDiv(y, 16) + 8;
            return i >= 0 && i < 32 ? sections[i] : null;
        }
        String block(int x, int y, int z) {
            Map<String, Object> s = section(y);
            if (s == null || !s.containsKey("block_states")) return "minecraft:air";
            Map<String, Object> bs = map(s.get("block_states"));
            List<Object> pal = list(bs.get("palette"));
            int idx = paletteIndex((long[]) bs.get("data"), pal.size(), 4, 4096, ((y & 15) << 8) | (z << 4) | x);
            if (pal.isEmpty()) return "minecraft:air";
            // 26.x stores mixed lists as compounds: {"": name} for plain states, {id, properties} otherwise
            Object entry = pal.get(idx);
            Object name = entry instanceof String ? entry : firstName(map(entry));
            return name == null ? "minecraft:air" : name.toString();
        }
        String biome(int x, int y, int z) {
            Map<String, Object> s = section(y);
            if (s == null || !s.containsKey("biomes")) return "minecraft:plains";
            Map<String, Object> b = map(s.get("biomes"));
            List<Object> pal = list(b.get("palette"));
            int idx = paletteIndex((long[]) b.get("data"), pal.size(), 1, 64, (((y & 15) >> 2) << 4) | ((z >> 2) << 2) | (x >> 2));
            if (pal.isEmpty()) return "minecraft:plains";
            Object e = pal.get(idx);
            return String.valueOf(e instanceof String ? e : firstName(map(e)));
        }
    }

    static void region(File f) throws IOException {
        String[] p = f.getName().split("\\.");
        int rx = Integer.parseInt(p[1]);
        int rz = Integer.parseInt(p[2]);
        int[] rgb = new int[512 * 512];
        short[] h = new short[512 * 512];
        boolean[] water = new boolean[512 * 512];
        byte[] biome4 = new byte[128 * 128];
        short[] h4 = new short[128 * 128];
        java.util.Arrays.fill(biome4, (byte) -1);
        int chunks = 0;
        try (RandomAccessFile raf = new RandomAccessFile(f, "r")) {
            if (raf.length() < 8192) return;
            byte[] header = new byte[4096];
            raf.readFully(header);
            for (int i = 0; i < 1024; i++) {
                int off = ((header[i * 4] & 255) << 16) | ((header[i * 4 + 1] & 255) << 8) | (header[i * 4 + 2] & 255);
                if (off == 0) continue;
                raf.seek((long) off * 4096);
                int len = raf.readInt();
                int comp = raf.readByte();
                if (len <= 1 || len > 1 << 24 || (comp & 128) != 0) continue;
                byte[] data = new byte[len - 1];
                raf.readFully(data);
                InputStream in = new ByteArrayInputStream(data);
                in = switch (comp) {
                    case 1 -> new GZIPInputStream(in);
                    case 2 -> new InflaterInputStream(in);
                    case 3 -> in;
                    default -> null;
                };
                if (in == null) continue;
                Map<String, Object> root;
                try (DataInputStream din = new DataInputStream(new BufferedInputStream(in, 1 << 16))) {
                    if (din.readByte() != 10) continue;
                    din.readUTF();
                    root = map(tag(din, 10));
                } catch (Exception e) {
                    continue;
                }
                Object status = root.get("Status");
                if (status == null || !status.toString().endsWith("full")) continue;
                Map<String, Object> hms = root.containsKey("Heightmaps") ? map(root.get("Heightmaps")) : null;
                if (hms == null || !hms.containsKey("WORLD_SURFACE")) continue;
                long[] ws = (long[]) hms.get("WORLD_SURFACE");
                long[] floor = (long[]) hms.getOrDefault("OCEAN_FLOOR", ws);
                long[] ground = (long[]) hms.getOrDefault("MOTION_BLOCKING_NO_LEAVES", ws);
                int cx = ((Number) root.get("xPos")).intValue();
                int cz = ((Number) root.get("zPos")).intValue();
                Chunk chunk = new Chunk(list(root.get("sections")));
                int lx0 = (cx - rx * 32) * 16;
                int lz0 = (cz - rz * 32) * 16;
                if (lx0 < 0 || lz0 < 0 || lx0 > 496 || lz0 > 496) continue;
                chunks++;
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        int col = z * 16 + x;
                        int top = heightAt(ws, col) - 1 + MIN_Y;
                        String block = chunk.block(x, top, z);
                        for (int k = 0; k < 6 && baseColor(block) == -1 && top > MIN_Y; k++) block = chunk.block(x, --top, z);
                        String bio = chunk.biome(x, top, z);
                        int c = colorOf(block, bio);
                        if (c == -1) {
                            if (misses.merge(block + " @" + top, 1, Integer::sum) == 1 && System.getenv("MR_DEBUG") != null) {
                                int t0 = heightAt(ws, col) - 1 + MIN_Y;
                                Map<String, Object> sec = chunk.section(t0);
                                Object bs = sec == null ? null : sec.get("block_states");
                                System.err.println("debug " + cx + "," + cz + " x" + x + " z" + z + " top0=" + t0
                                    + " sec=" + (sec == null ? "null" : sec.keySet())
                                    + " pal=" + (bs == null ? "null" : map(bs).get("palette"))
                                    + " data=" + (bs == null || map(bs).get("data") == null ? "null" : map(bs).get("data").getClass().getSimpleName())
                                    + " b=" + chunk.block(x, t0, z) + " water=" + baseColor("minecraft:water"));
                            }
                            c = 0x202020;
                        }
                        int idx = (lz0 + z) * 512 + lx0 + x;
                        if (tintKind(block) == 3) {
                            int fy = heightAt(floor, col) - 1 + MIN_Y;
                            int depth = Math.max(0, top - fy);
                            int fc = colorOf(chunk.block(x, fy, z), bio);
                            if (depth <= 2 && fc != -1) c = mix(c, fc, 0.35);
                            c = scale(c, Math.max(0.5, 1.0 - depth * 0.022));
                            water[idx] = true;
                        }
                        rgb[idx] = 0xff000000 | c;
                        h[idx] = (short) (heightAt(ground, col) - 1 + MIN_Y);
                        if ((x & 3) == 2 && (z & 3) == 2) {
                            int b4 = ((lz0 + z) >> 2) * 128 + ((lx0 + x) >> 2);
                            biome4[b4] = (byte) biomeId(bio);
                            h4[b4] = (short) (tintKind(block) == 3 ? 62 : h[idx]);
                        }
                    }
                }
                Object structures = root.get("structures");
                if (structures != null && map(structures).get("starts") != null) {
                    for (var e : map(map(structures).get("starts")).entrySet()) {
                        Object id = map(e.getValue()).get("id");
                        if (id != null && !"INVALID".equals(id)) starts.add(new Start(e.getKey(), cx * 16 + 8, cz * 16 + 8));
                    }
                }
            }
        }
        if (chunks == 0) return;
        // hill shading from the north-west, then 2x2 downscale
        int[] rgb2 = new int[256 * 256];
        short[] h2 = new short[256 * 256];
        for (int z = 0; z < 512; z++) {
            for (int x = 0; x < 512; x++) {
                int i = z * 512 + x;
                if (rgb[i] == 0 || water[i]) continue;
                int hn = z > 0 && rgb[i - 512] != 0 ? h[i - 512] : h[i];
                int hw = x > 0 && rgb[i - 1] != 0 ? h[i - 1] : h[i];
                double d = (h[i] - hn) + (h[i] - hw) * 0.5;
                rgb[i] = 0xff000000 | scale(rgb[i], 1 + Math.max(-0.28, Math.min(0.22, d * 0.045)));
            }
        }
        for (int z = 0; z < 256; z++) {
            for (int x = 0; x < 256; x++) {
                long r = 0, g = 0, b = 0, hh = 0;
                int n = 0;
                for (int dz = 0; dz < 2; dz++) {
                    for (int dx = 0; dx < 2; dx++) {
                        int i = (z * 2 + dz) * 512 + x * 2 + dx;
                        if (rgb[i] == 0) continue;
                        r += (rgb[i] >> 16) & 255;
                        g += (rgb[i] >> 8) & 255;
                        b += rgb[i] & 255;
                        hh += h[i];
                        n++;
                    }
                }
                if (n > 0) {
                    rgb2[z * 256 + x] = 0xff000000 | (int) (r / n) << 16 | (int) (g / n) << 8 | (int) (b / n);
                    h2[z * 256 + x] = (short) (hh / n);
                }
            }
        }
        regions.put(key(rx, rz), new Region(rx, rz, rgb2, h2, biome4, h4));
    }

    static long key(int x, int z) { return ((long) x << 32) ^ (z & 0xffffffffL); }

    // ------------------------------------------------------------------ biome palette (seed-map style)

    static final Map<String, Integer> PALETTE = new HashMap<>();
    static {
        Object[][] p = {
            {"ocean", 0x000070}, {"plains", 0x8db360}, {"desert", 0xfa9418}, {"windswept_hills", 0x606060}, {"forest", 0x056621},
            {"taiga", 0x0b6659}, {"swamp", 0x07f9b2}, {"river", 0x0000ff}, {"frozen_ocean", 0x7070d6}, {"frozen_river", 0xa0a0ff},
            {"snowy_plains", 0xffffff}, {"mushroom_fields", 0xff00ff}, {"beach", 0xfade55}, {"jungle", 0x537b09}, {"sparse_jungle", 0x628b17},
            {"deep_ocean", 0x000030}, {"stony_shore", 0xa2a284}, {"snowy_beach", 0xfaf0c0}, {"birch_forest", 0x307444}, {"dark_forest", 0x40511a},
            {"snowy_taiga", 0x31554a}, {"old_growth_pine_taiga", 0x596651}, {"windswept_forest", 0x507050}, {"savanna", 0xbdb25f},
            {"savanna_plateau", 0xa79d64}, {"badlands", 0xd94515}, {"wooded_badlands", 0xb09765}, {"warm_ocean", 0x0000ac},
            {"lukewarm_ocean", 0x000090}, {"cold_ocean", 0x202070}, {"deep_lukewarm_ocean", 0x000040}, {"deep_cold_ocean", 0x202038},
            {"deep_frozen_ocean", 0x404090}, {"sunflower_plains", 0xb5db88}, {"windswept_gravelly_hills", 0x888888}, {"flower_forest", 0x2d8e49},
            {"ice_spikes", 0xb4dcdc}, {"old_growth_birch_forest", 0x589c6c}, {"old_growth_spruce_taiga", 0x818e79}, {"windswept_savanna", 0xe5da87},
            {"eroded_badlands", 0xff6d3d}, {"bamboo_jungle", 0x768e14}, {"meadow", 0x60a445}, {"grove", 0x47726c}, {"snowy_slopes", 0xc4c4c4},
            {"jagged_peaks", 0xdcdcc8}, {"frozen_peaks", 0xb0b3ce}, {"stony_peaks", 0x7b8f74}, {"cherry_grove", 0xff91c8},
            {"mangrove_swamp", 0x2ccc8e}, {"deep_dark", 0x031f29}, {"dripstone_caves", 0x4e3012}, {"lush_caves", 0x283c00},
            {"pale_garden", 0x696d95},
        };
        for (Object[] e : p) PALETTE.put("minecraft:" + e[0], (Integer) e[1]);
    }

    static int paletteColor(String biome) {
        Integer c = PALETTE.get(biome);
        if (c != null) return c;
        int hsh = biome.hashCode();
        return 0x404040 | (hsh & 0x7f7f7f);
    }

    static String pretty(String biome) {
        String s = biome.substring(biome.indexOf(':') + 1).replace('_', ' ');
        StringBuilder b = new StringBuilder();
        for (String w : s.split(" ")) b.append(b.length() > 0 ? " " : "").append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        return b.toString();
    }

    // ------------------------------------------------------------------ output

    static void writeJpg(BufferedImage img, File f) throws IOException {
        ImageWriter w = ImageIO.getImageWritersByFormatName("jpg").next();
        ImageWriteParam p = w.getDefaultWriteParam();
        p.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
        p.setCompressionQuality(0.86f);
        try (ImageOutputStream o = ImageIO.createImageOutputStream(f)) {
            w.setOutput(o);
            w.write(null, new IIOImage(img, null, null), p);
        }
        w.dispose();
    }

    static void assemble(File out, int spawnX, int spawnZ) throws IOException {
        int minRX = Integer.MAX_VALUE, maxRX = Integer.MIN_VALUE, minRZ = Integer.MAX_VALUE, maxRZ = Integer.MIN_VALUE;
        int srx = Math.floorDiv(spawnX, 512), srz = Math.floorDiv(spawnZ, 512);
        regions.values().removeIf(r -> Math.abs(r.rx() - srx) > 8 || Math.abs(r.rz() - srz) > 8);
        for (Region r : regions.values()) {
            minRX = Math.min(minRX, r.rx());
            maxRX = Math.max(maxRX, r.rx());
            minRZ = Math.min(minRZ, r.rz());
            maxRZ = Math.max(maxRZ, r.rz());
        }
        int nrx = maxRX - minRX + 1, nrz = maxRZ - minRZ + 1;
        int x0 = minRX * 512, z0 = minRZ * 512;
        new File(out, "s").mkdirs();
        new File(out, "b").mkdirs();

        // terrain: global 2-blocks-per-pixel canvas, cut into 512px tiles, plus an 8-blocks-per-pixel overview
        int W2 = nrx * 256, H2 = nrz * 256;
        int[] terrain = new int[W2 * H2];
        short[] height2 = new short[W2 * H2];
        for (Region r : regions.values()) {
            int ox = (r.rx() - minRX) * 256, oz = (r.rz() - minRZ) * 256;
            for (int z = 0; z < 256; z++) {
                System.arraycopy(r.rgb2(), z * 256, terrain, (oz + z) * W2 + ox, 256);
                System.arraycopy(r.h2(), z * 256, height2, (oz + z) * W2 + ox, 256);
            }
        }
        List<String> sList = new ArrayList<>();
        for (int tj = 0; tj * 512 < H2; tj++) {
            for (int ti = 0; ti * 512 < W2; ti++) {
                BufferedImage img = new BufferedImage(512, 512, BufferedImage.TYPE_INT_RGB);
                boolean any = false;
                for (int z = 0; z < 512; z++) {
                    for (int x = 0; x < 512; x++) {
                        int gx = ti * 512 + x, gz = tj * 512 + z;
                        int c = gx < W2 && gz < H2 ? terrain[gz * W2 + gx] : 0;
                        if (c != 0) any = true;
                        img.setRGB(x, z, c == 0 ? 0x0d0b0a : c);
                    }
                }
                if (!any) continue;
                writeJpg(img, new File(out, "s/" + ti + "_" + tj + ".jpg"));
                sList.add(ti + "_" + tj);
            }
        }
        BufferedImage overview = new BufferedImage(W2 / 4, H2 / 4, BufferedImage.TYPE_INT_RGB);
        for (int z = 0; z < H2 / 4; z++) {
            for (int x = 0; x < W2 / 4; x++) {
                long r = 0, g = 0, b = 0;
                int n = 0;
                for (int dz = 0; dz < 4; dz++) {
                    for (int dx = 0; dx < 4; dx++) {
                        int c = terrain[(z * 4 + dz) * W2 + x * 4 + dx];
                        if (c == 0) continue;
                        r += (c >> 16) & 255;
                        g += (c >> 8) & 255;
                        b += c & 255;
                        n++;
                    }
                }
                overview.setRGB(x, z, n == 0 ? 0x0d0b0a : (int) (r / n) << 16 | (int) (g / n) << 8 | (int) (b / n));
            }
        }
        writeJpg(overview, new File(out, "surface.jpg"));

        // biomes: 4 blocks per pixel with contour lines and hill shading
        int W4 = nrx * 128, H4 = nrz * 128;
        int[] bio = new int[W4 * H4];
        short[] hb = new short[W4 * H4];
        java.util.Arrays.fill(bio, -1);
        for (Region r : regions.values()) {
            int ox = (r.rx() - minRX) * 128, oz = (r.rz() - minRZ) * 128;
            for (int z = 0; z < 128; z++) {
                for (int x = 0; x < 128; x++) {
                    int b = r.biome4()[z * 128 + x];
                    bio[(oz + z) * W4 + ox + x] = b;
                    hb[(oz + z) * W4 + ox + x] = r.h4()[z * 128 + x];
                }
            }
        }
        Map<Integer, Integer> area = new HashMap<>();
        BufferedImage biomeImg = new BufferedImage(W4, H4, BufferedImage.TYPE_INT_ARGB);
        for (int z = 0; z < H4; z++) {
            for (int x = 0; x < W4; x++) {
                int i = z * W4 + x;
                if (bio[i] < 0) continue;
                area.merge(bio[i], 1, Integer::sum);
                int c = paletteColor(biomeNames.get(bio[i]));
                int h = hb[i];
                int hn = z > 0 && bio[i - W4] >= 0 ? hb[i - W4] : h;
                int hw = x > 0 && bio[i - 1] >= 0 ? hb[i - 1] : h;
                int he = x < W4 - 1 && bio[i + 1] >= 0 ? hb[i + 1] : h;
                int hs = z < H4 - 1 && bio[i + W4] >= 0 ? hb[i + W4] : h;
                double shade = 1 + Math.max(-0.3, Math.min(0.25, ((h - hn) + (h - hw)) * 0.025));
                c = scale(c, shade);
                int band = Math.floorDiv(h, 8);
                boolean contour = band != Math.floorDiv(he, 8) || band != Math.floorDiv(hs, 8);
                if (contour && h > 62) c = scale(c, Math.floorMod(Math.max(h, Math.max(he, hs)), 32) < 8 ? 0.55 : 0.72);
                biomeImg.setRGB(x, z, 0xff000000 | c);
            }
        }
        List<String> bList = new ArrayList<>();
        for (int tj = 0; tj * 512 < H4; tj++) {
            for (int ti = 0; ti * 512 < W4; ti++) {
                int w = Math.min(512, W4 - ti * 512), hgt = Math.min(512, H4 - tj * 512);
                BufferedImage tile = new BufferedImage(512, 512, BufferedImage.TYPE_INT_ARGB);
                tile.getGraphics().drawImage(biomeImg.getSubimage(ti * 512, tj * 512, w, hgt), 0, 0, null);
                ImageIO.write(tile, "png", new File(out, "b/" + ti + "_" + tj + ".png"));
                bList.add(ti + "_" + tj);
            }
        }
        BufferedImage bOver = new BufferedImage(W4 / 4, H4 / 4, BufferedImage.TYPE_INT_ARGB);
        for (int z = 0; z < H4 / 4; z++) for (int x = 0; x < W4 / 4; x++) bOver.setRGB(x, z, biomeImg.getRGB(x * 4 + 1, z * 4 + 1));
        ImageIO.write(bOver, "png", new File(out, "biome.png"));

        // 3D spawn grid: 160x160 columns, 4 blocks each, around spawn
        int n3 = 160, step = 4;
        int sx0 = spawnX - n3 * step / 2, sz0 = spawnZ - n3 * step / 2;
        BufferedImage col3 = new BufferedImage(n3, n3, BufferedImage.TYPE_INT_RGB);
        BufferedImage hgt3 = new BufferedImage(n3, n3, BufferedImage.TYPE_INT_RGB);
        int minH = Integer.MAX_VALUE;
        int[] hs3 = new int[n3 * n3];
        for (int z = 0; z < n3; z++) {
            for (int x = 0; x < n3; x++) {
                int gx = (sx0 + x * step + 1 - x0) / 2, gz = (sz0 + z * step + 1 - z0) / 2;
                int c = gx >= 0 && gz >= 0 && gx < W2 && gz < H2 ? terrain[gz * W2 + gx] : 0;
                int h = c == 0 ? 0 : height2[gz * W2 + gx];
                col3.setRGB(x, z, c & 0xffffff);
                hs3[z * n3 + x] = h;
                if (c != 0) minH = Math.min(minH, h);
            }
        }
        for (int i = 0; i < hs3.length; i++) {
            int v = Math.max(0, Math.min(255, hs3[i] - minH));
            hgt3.setRGB(i % n3, i / n3, v << 16 | v << 8 | v);
        }
        ImageIO.write(col3, "png", new File(out, "spawn-c.png"));
        ImageIO.write(hgt3, "png", new File(out, "spawn-h.png"));

        // markers
        StringBuilder markers = new StringBuilder("[");
        markers.append(String.format(Locale.ROOT, "{\"x\":%d,\"z\":%d,\"label\":\"Spawn\",\"type\":\"spawn\"}", spawnX, spawnZ));
        markers.append(",{\"x\":-722,\"z\":-210,\"label\":\"Way down to the cavern\",\"type\":\"cave\"}");
        Map<String, Integer> kinds = new LinkedHashMap<>();
        for (Start s : new ArrayList<>(starts)) {
            String type = kind(s.id());
            if (type == null) continue;
            kinds.merge(type, 1, Integer::sum);
            markers.append(String.format(Locale.ROOT, ",{\"x\":%d,\"z\":%d,\"label\":\"%s\",\"type\":\"%s\"}", s.x(), s.z(), label(type), type));
        }
        markers.append(']');

        StringBuilder legend = new StringBuilder("[");
        area.entrySet().stream().sorted((p, q) -> q.getValue() - p.getValue()).forEach(e -> {
            if (legend.length() > 1) legend.append(',');
            legend.append(String.format(Locale.ROOT, "[\"%s\",\"#%06x\"]", pretty(biomeNames.get(e.getKey())), paletteColor(biomeNames.get(e.getKey()))));
        });
        legend.append(']');

        String meta = String.format(Locale.ROOT, """
            {"spawn":[%d,%d],"startScale":0.35,"minScale":0.04,"maxScale":6,
             "bounds":[%d,%d,%d,%d],
             "layers":{
              "surface":{"overview":{"src":"map/surface.jpg","x0":%d,"z0":%d,"bpp":8},
                         "tiles":{"bpp":2,"size":512,"x0":%d,"z0":%d,"minScale":0.2,"path":"map/s/{key}.jpg","list":%s}},
              "biome":{"overview":{"src":"map/biome.png","x0":%d,"z0":%d,"bpp":16},
                       "tiles":{"bpp":4,"size":512,"x0":%d,"z0":%d,"minScale":0.1,"path":"map/b/{key}.png","list":%s}}},
             "three":{"colors":"map/spawn-c.png","heights":"map/spawn-h.png","size":%d,"step":%d,"minH":%d,"x0":%d,"z0":%d},
             "biomes":%s,
             "markers":%s}
            """, spawnX, spawnZ, x0, z0, x0 + nrx * 512, z0 + nrz * 512, x0, z0, x0, z0, json(sList), x0, z0, x0, z0, json(bList),
            n3, step, minH, sx0, sz0, legend, markers);
        Files.writeString(new File(out, "meta.json").toPath(), meta);
        System.out.println("tiles: terrain " + sList.size() + ", biome " + bList.size() + "; structures " + kinds);
    }

    static String json(List<String> l) {
        StringBuilder b = new StringBuilder("[");
        for (String s : l) b.append(b.length() > 1 ? "," : "").append('"').append(s).append('"');
        return b.append(']').toString();
    }

    static String kind(String id) {
        String s = id.toLowerCase(Locale.ROOT);
        if (s.contains("village") || s.contains(":town") || s.contains("_town")) return "village";
        if (s.contains("outpost")) return "outpost";
        if (s.contains("mansion")) return "mansion";
        if (s.contains("monument")) return "monument";
        if (s.contains("desert_pyramid") || s.contains("jungle_pyramid") || s.contains("jungle_temple")) return "temple";
        if (s.contains("swamp_hut") || s.contains("witch")) return "witch";
        if (s.contains("igloo")) return "igloo";
        if (s.contains("trial_chambers")) return "trial";
        if (s.contains("ancient_city")) return "city";
        if (s.contains("stronghold")) return "stronghold";
        if (s.contains("tavern")) return "tavern";
        if (s.contains("tower")) return "tower";
        return null;
    }

    static String label(String kind) {
        return switch (kind) {
            case "village" -> "Village";
            case "outpost" -> "Pillager outpost";
            case "mansion" -> "Woodland mansion";
            case "monument" -> "Ocean monument";
            case "temple" -> "Temple";
            case "witch" -> "Witch hut";
            case "igloo" -> "Igloo";
            case "trial" -> "Trial chambers";
            case "city" -> "Ancient city";
            case "stronghold" -> "Stronghold";
            case "tavern" -> "Tavern";
            default -> "Tower";
        };
    }
}
