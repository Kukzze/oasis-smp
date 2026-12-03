package net.voidsmp.shaper;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.logging.Logger;

import org.bukkit.Bukkit;
import org.bukkit.ChunkSnapshot;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Chest;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.EntityType;
import org.bukkit.loot.LootTables;
import org.bukkit.plugin.Plugin;

/**
 * Places a stronghold under the spawn town, opens a great cavern around it (the stronghold stands on brick
 * foundations, nothing hangs in the air), builds dungeons along the cavern floor and digs a lit spiral tunnel down
 * from the surface.
 */
final class Cave implements SpawnShaperPlugin.Job {

    private static final int SPAN = 8;
    private static final int SCAN_MIN_Y = -64;
    private static final int SCAN_MAX_Y = 80;
    private static final int DUNGEONS = 8;
    private static final EntityType[] SPAWNS = {EntityType.ZOMBIE, EntityType.SKELETON, EntityType.SPIDER,
        EntityType.ZOMBIE, EntityType.SKELETON, EntityType.CAVE_SPIDER};
    private static final int[][] FACES = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
    private static final Material[] ORES = {Material.COAL_ORE, Material.COAL_ORE, Material.COAL_ORE, Material.IRON_ORE,
        Material.IRON_ORE, Material.IRON_ORE, Material.COPPER_ORE, Material.COPPER_ORE, Material.GOLD_ORE,
        Material.REDSTONE_ORE, Material.LAPIS_ORE, Material.DIAMOND_ORE};
    private static final Material[] DEEP_ORES = {Material.DEEPSLATE_COAL_ORE, Material.DEEPSLATE_IRON_ORE,
        Material.DEEPSLATE_IRON_ORE, Material.DEEPSLATE_COPPER_ORE, Material.DEEPSLATE_GOLD_ORE,
        Material.DEEPSLATE_REDSTONE_ORE, Material.DEEPSLATE_REDSTONE_ORE, Material.DEEPSLATE_LAPIS_ORE,
        Material.DEEPSLATE_DIAMOND_ORE};

    private final Plugin plugin;
    private final Logger log;
    private final World world;
    private final int cx;
    private final int cz;
    private final Random random = new Random(1129L);
    private final List<int[]> scanChunks = new ArrayList<>();
    private final Map<Long, ChunkSnapshot> before = new HashMap<>();
    private final Set<Long> structure = new HashSet<>();
    private final List<Long> tube = new ArrayList<>();
    private final BlockData lichenUp = Bukkit.createBlockData("minecraft:glow_lichen[up=true]");
    private final BlockData lichenDown = Bukkit.createBlockData("minecraft:glow_lichen[down=true]");
    private final BlockData dripDown = Bukkit.createBlockData("minecraft:pointed_dripstone[vertical_direction=down,thickness=tip]");
    private final BlockData dripUp = Bukkit.createBlockData("minecraft:pointed_dripstone[vertical_direction=up,thickness=tip]");
    private final BlockData lantern = Bukkit.createBlockData("minecraft:lantern[hanging=true]");
    private int sMinX = Integer.MAX_VALUE;
    private int sMinY = Integer.MAX_VALUE;
    private int sMinZ = Integer.MAX_VALUE;
    private int sMaxX = Integer.MIN_VALUE;
    private int sMaxY = Integer.MIN_VALUE;
    private int sMaxZ = Integer.MIN_VALUE;
    private int portalX = Integer.MIN_VALUE;
    private int portalY;
    private int portalZ;
    private double ox;
    private double oy;
    private double oz;
    private double rx;
    private double ry;
    private double rz;
    private int bx;
    private int by;
    private int bz;
    private int sx;
    private int sy;
    private int sz;
    private BitSet carved;
    private int phase;
    private int index;
    private int dungeons;
    private long changed;
    private long hollow;
    private long lastReport;
    private String mouth = "none";

    Cave(Plugin plugin, World world, int cx, int cz) {
        this.plugin = plugin;
        this.log = plugin.getLogger();
        this.world = world;
        this.cx = cx;
        this.cz = cz;
        for (int x = (cx >> 4) - SPAN; x <= (cx >> 4) + SPAN; x++) {
            for (int z = (cz >> 4) - SPAN; z <= (cz >> 4) + SPAN; z++) {
                scanChunks.add(new int[] {x, z});
            }
        }
    }

    @Override
    public boolean step(long deadline) {
        while (System.nanoTime() < deadline) {
            switch (phase) {
                case 0 -> {
                    if (index < scanChunks.size()) {
                        load(scanChunks.get(index++));
                    } else {
                        next();
                    }
                }
                case 1 -> {
                    String cmd = String.format("minecraft:place structure minecraft:stronghold %d 0 %d", cx, cz);
                    log.info("Running: " + cmd + " -> " + Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd));
                    next();
                }
                case 2 -> {
                    if (index < scanChunks.size()) {
                        diff(scanChunks.get(index++));
                    } else {
                        next();
                    }
                }
                case 3 -> {
                    if (!plan()) {
                        world.removePluginChunkTickets(plugin);
                        return true;
                    }
                    next();
                }
                case 4 -> columns(this::carveColumn);
                case 5 -> columns(this::sealColumn);
                case 6 -> columns(this::foundationColumn);
                case 7 -> columns(this::decorateColumn);
                case 8 -> {
                    if (index < DUNGEONS) {
                        dungeon(index++);
                    } else {
                        next();
                    }
                }
                case 9 -> {
                    entrance();
                    next();
                }
                case 10 -> {
                    if (index < tube.size()) {
                        long k = tube.get(index++);
                        seal((int) (k >> 38), (int) (k << 52 >> 52), (int) (k << 26 >> 38));
                    } else {
                        next();
                    }
                }
                default -> {
                    world.removePluginChunkTickets(plugin);
                    log.info(String.format("Cave done: %d blocks hollowed, %d blocks changed, %d dungeons. Way down starts at %s."
                            + " End portal frame at %d %d %d.", hollow, changed, dungeons, mouth, portalX, portalY, portalZ));
                    return true;
                }
            }
        }
        if (System.currentTimeMillis() - lastReport > 10_000) {
            lastReport = System.currentTimeMillis();
            log.info(String.format("Cave phase %d, step %d, %d blocks changed", phase, index, changed));
        }
        return false;
    }

    private interface ColumnOp {
        void apply(int x, int z);
    }

    private void columns(ColumnOp op) {
        if (index >= sx * sz) {
            next();
            return;
        }
        op.apply(bx + index / sz, bz + index % sz);
        index++;
    }

    private void next() {
        phase++;
        index = 0;
    }

    private static long key(int x, int y, int z) {
        return ((long) x & 0x3FFFFFFL) << 38 | ((long) z & 0x3FFFFFFL) << 12 | (y & 0xFFFL);
    }

    private static long chunkKey(int x, int z) {
        return (long) x << 32 | (z & 0xFFFFFFFFL);
    }

    private boolean inBox(int x, int y, int z) {
        return x >= bx && x < bx + sx && y >= by && y < by + sy && z >= bz && z < bz + sz;
    }

    private int bit(int x, int y, int z) {
        return ((x - bx) * sz + (z - bz)) * sy + (y - by);
    }

    private boolean isCarved(int x, int y, int z) {
        return inBox(x, y, z) && carved.get(bit(x, y, z));
    }

    private static boolean natural(Material m) {
        return Tag.BASE_STONE_OVERWORLD.isTagged(m) || Tag.DIRT.isTagged(m) || Tag.COAL_ORES.isTagged(m)
                || Tag.IRON_ORES.isTagged(m) || Tag.COPPER_ORES.isTagged(m) || Tag.GOLD_ORES.isTagged(m)
                || Tag.REDSTONE_ORES.isTagged(m) || Tag.LAPIS_ORES.isTagged(m) || Tag.DIAMOND_ORES.isTagged(m)
                || Tag.EMERALD_ORES.isTagged(m) || m == Material.GRAVEL || m == Material.SAND || m == Material.RED_SAND
                || m == Material.CLAY || m == Material.CALCITE || m == Material.DRIPSTONE_BLOCK || m == Material.SMOOTH_BASALT
                || m == Material.AMETHYST_BLOCK || m == Material.BUDDING_AMETHYST || m == Material.INFESTED_STONE
                || m == Material.INFESTED_DEEPSLATE || m == Material.RAW_IRON_BLOCK || m == Material.RAW_COPPER_BLOCK
                || m == Material.SCULK || m == Material.SNOW_BLOCK || m == Material.PACKED_ICE || m == Material.ICE
                || m == Material.WATER || m == Material.LAVA || m == Material.BUBBLE_COLUMN
                || !m.isSolid() && !m.isAir();
    }

    private static boolean falls(Material m) {
        return m == Material.GRAVEL || m == Material.SAND || m == Material.RED_SAND || m == Material.SUSPICIOUS_GRAVEL
                || m == Material.SUSPICIOUS_SAND || m == Material.POINTED_DRIPSTONE;
    }

    private static Material rock(int y) {
        return y < 0 ? Material.DEEPSLATE : Material.STONE;
    }

    // ------------------------------------------------------------ stronghold

    private void load(int[] c) {
        world.addPluginChunkTicket(c[0], c[1], plugin);
        before.put(chunkKey(c[0], c[1]), world.getChunkAt(c[0], c[1]).getChunkSnapshot(false, false, false));
    }

    private void diff(int[] c) {
        ChunkSnapshot a = before.remove(chunkKey(c[0], c[1]));
        ChunkSnapshot b = world.getChunkAt(c[0], c[1]).getChunkSnapshot(false, false, false);
        for (int lx = 0; lx < 16; lx++) {
            for (int lz = 0; lz < 16; lz++) {
                for (int y = SCAN_MIN_Y; y <= SCAN_MAX_Y; y++) {
                    Material now = b.getBlockType(lx, y, lz);
                    if (a.getBlockType(lx, y, lz) == now) {
                        continue;
                    }
                    int x = (c[0] << 4) + lx;
                    int z = (c[1] << 4) + lz;
                    structure.add(key(x, y, z));
                    if (now.isSolid() && !natural(now)) {
                        sMinX = Math.min(sMinX, x);
                        sMinY = Math.min(sMinY, y);
                        sMinZ = Math.min(sMinZ, z);
                        sMaxX = Math.max(sMaxX, x);
                        sMaxY = Math.max(sMaxY, y);
                        sMaxZ = Math.max(sMaxZ, z);
                    }
                    if (now == Material.END_PORTAL_FRAME && portalX == Integer.MIN_VALUE) {
                        portalX = x;
                        portalY = y;
                        portalZ = z;
                    }
                }
            }
        }
    }

    private boolean plan() {
        if (sMinX == Integer.MAX_VALUE) {
            log.warning("No stronghold blocks appeared; nothing was carved.");
            return false;
        }
        log.info(String.format("Stronghold: %d positions changed, box %d %d %d -> %d %d %d", structure.size(),
                sMinX, sMinY, sMinZ, sMaxX, sMaxY, sMaxZ));
        ox = (sMinX + sMaxX) / 2.0;
        oz = (sMinZ + sMaxZ) / 2.0;
        rx = Math.min(95, (sMaxX - sMinX) / 2.0 + 22);
        rz = Math.min(95, (sMaxZ - sMinZ) / 2.0 + 22);
        double floor = sMinY - 3;
        double ceiling = sMaxY + 18;
        oy = (floor + ceiling) / 2;
        ry = (ceiling - floor) / 2;
        bx = (int) Math.floor(ox - rx * 1.2);
        bz = (int) Math.floor(oz - rz * 1.2);
        by = (int) Math.floor(oy - ry * 1.2);
        sx = (int) Math.ceil(rx * 2.4) + 1;
        sz = (int) Math.ceil(rz * 2.4) + 1;
        sy = (int) Math.ceil(ry * 2.4) + 1;
        carved = new BitSet(sx * sy * sz);
        log.info(String.format("Cavern centre %.0f %.0f %.0f, radii %.0f %.0f %.0f", ox, oy, oz, rx, ry, rz));
        return true;
    }

    // ------------------------------------------------------------ cavern

    private boolean inside(int x, int y, int z) {
        double dx = (x - ox) / rx;
        double dz = (z - oz) / rz;
        double dy = (y - oy) / (y < oy ? ry * 0.9 : ry);
        double noise = 0.16 * Math.sin(x / 9.0 + y / 7.0) * Math.cos(z / 11.0 - y / 13.0)
                + 0.09 * Math.sin((x - z) / 6.0 + y / 5.0);
        return dx * dx + dy * dy + dz * dz < 1 + noise;
    }

    private void carveColumn(int x, int z) {
        double dx = (x - ox) / rx;
        double dz = (z - oz) / rz;
        if (dx * dx + dz * dz > 1.45) {
            return;
        }
        int cap = Terrain.column(world, x, z, Integer.MAX_VALUE).ground() - 14;
        int minY = Math.max(by, world.getMinHeight() + 6);
        for (int y = minY; y < by + sy && y <= cap; y++) {
            if (!inside(x, y, z) || structure.contains(key(x, y, z))) {
                continue;
            }
            Block block = world.getBlockAt(x, y, z);
            Material m = block.getType();
            if (!m.isAir()) {
                if (!natural(m)) {
                    continue;
                }
                block.setType(Material.AIR, false);
                changed++;
                hollow++;
            }
            carved.set(bit(x, y, z));
        }
    }

    /** Water and lava next to the new space turn to rock, and sand or gravel overhead is made firm. */
    private void seal(int x, int y, int z) {
        for (int[] f : FACES) {
            int nx = x + f[0];
            int ny = y + f[1];
            int nz = z + f[2];
            if (structure.contains(key(nx, ny, nz))) {
                continue;
            }
            Block block = world.getBlockAt(nx, ny, nz);
            Material m = block.getType();
            if (Terrain.liquid(m) || f[1] == 1 && falls(m)) {
                block.setType(rock(ny), false);
                changed++;
            }
        }
    }

    private void sealColumn(int x, int z) {
        for (int y = by; y < by + sy; y++) {
            if (isCarved(x, y, z)) {
                seal(x, y, z);
            }
        }
    }

    /** Stronghold blocks with open cavern below them get brick foundations down to the floor. */
    private void foundationColumn(int x, int z) {
        for (int y = by + sy - 1; y > by; y--) {
            if (!structure.contains(key(x, y, z)) || !world.getBlockAt(x, y, z).getType().isSolid()) {
                continue;
            }
            for (int yy = y - 1; yy > world.getMinHeight() + 5 && isCarved(x, yy, z)
                    && world.getBlockAt(x, yy, z).getType().isAir(); yy--) {
                double r = random.nextDouble();
                world.getBlockAt(x, yy, z).setType(r < 0.7 ? Material.STONE_BRICKS : r < 0.9 ? Material.MOSSY_STONE_BRICKS
                        : Material.CRACKED_STONE_BRICKS, false);
                carved.clear(bit(x, yy, z));
                changed++;
            }
        }
    }

    private void decorateColumn(int x, int z) {
        for (int y = by + 1; y < by + sy - 1; y++) {
            if (!isCarved(x, y, z)) {
                continue;
            }
            Block block = world.getBlockAt(x, y, z);
            if (!block.getType().isAir()) {
                continue;
            }
            boolean roof = !isCarved(x, y + 1, z) && !structure.contains(key(x, y + 1, z))
                    && world.getBlockAt(x, y + 1, z).getType().isSolid();
            boolean floor = !isCarved(x, y - 1, z) && !structure.contains(key(x, y - 1, z))
                    && world.getBlockAt(x, y - 1, z).getType().isSolid();
            double r = random.nextDouble();
            if (roof && r < 0.05) {
                block.setBlockData(lichenUp, false);
            } else if (roof && r < 0.065) {
                block.setBlockData(dripDown, false);
            } else if (floor && r < 0.02) {
                block.setBlockData(lichenDown, false);
            } else if (floor && r < 0.026) {
                block.setBlockData(dripUp, false);
            }
            for (int[] f : FACES) {
                if (f[1] != 0 || random.nextDouble() >= 0.004) {
                    continue;
                }
                Block wall = world.getBlockAt(x + f[0], y, z + f[2]);
                Material m = wall.getType();
                if (m == Material.STONE || m == Material.ANDESITE || m == Material.GRANITE || m == Material.DIORITE) {
                    wall.setType(ORES[random.nextInt(ORES.length)], false);
                    changed++;
                } else if (m == Material.DEEPSLATE || m == Material.TUFF) {
                    wall.setType(DEEP_ORES[random.nextInt(DEEP_ORES.length)], false);
                    changed++;
                }
            }
        }
    }

    // ------------------------------------------------------------ dungeons

    private int findFloor(int x, int z) {
        for (int y = (int) oy; y > by; y--) {
            if (isCarved(x, y, z) && !isCarved(x, y - 1, z) && world.getBlockAt(x, y - 1, z).getType().isSolid()
                    && !structure.contains(key(x, y - 1, z))) {
                return y - 1;
            }
        }
        return Integer.MIN_VALUE;
    }

    private boolean blocked(int x, int floor, int z) {
        for (int dx = -5; dx <= 5; dx++) {
            for (int dz = -5; dz <= 5; dz++) {
                for (int dy = -1; dy <= 6; dy++) {
                    if (structure.contains(key(x + dx, floor + dy, z + dz))) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private void dungeon(int k) {
        double a = 2 * Math.PI * k / DUNGEONS + random.nextDouble() * 0.4;
        for (int attempt = 0; attempt < 8; attempt++, a += 0.11) {
            double f = 0.55 + random.nextDouble() * 0.2;
            int x = (int) Math.round(ox + Math.cos(a) * rx * f);
            int z = (int) Math.round(oz + Math.sin(a) * rz * f);
            int floor = findFloor(x, z);
            if (floor == Integer.MIN_VALUE || blocked(x, floor, z)) {
                continue;
            }
            build(x, floor, z);
            dungeons++;
            return;
        }
        log.info("No room for dungeon " + k);
    }

    private void build(int x, int floor, int z) {
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                for (int dy = 0; dy <= 5; dy++) {
                    boolean shell = Math.abs(dx) == 4 || Math.abs(dz) == 4 || dy == 0 || dy == 5;
                    Material m = !shell ? Material.AIR
                            : random.nextDouble() < (dy == 0 ? 0.6 : 0.45) ? Material.MOSSY_COBBLESTONE : Material.COBBLESTONE;
                    world.getBlockAt(x + dx, floor + dy, z + dz).setType(m, false);
                    changed++;
                }
                for (int yy = floor - 1; yy > floor - 24 && world.getBlockAt(x + dx, yy, z + dz).getType().isAir(); yy--) {
                    world.getBlockAt(x + dx, yy, z + dz).setType(Material.COBBLESTONE, false);
                    changed++;
                }
            }
        }
        double tx = ox - x;
        double tz = oz - z;
        int ddx = Math.abs(tx) > Math.abs(tz) ? (int) Math.signum(tx) : 0;
        int ddz = ddx == 0 ? (int) Math.signum(tz) : 0;
        for (int w = -1; w <= 1; w++) {
            for (int dy = 1; dy <= 3; dy++) {
                world.getBlockAt(x + ddx * 4 + (ddx == 0 ? w : 0), floor + dy, z + ddz * 4 + (ddz == 0 ? w : 0))
                        .setType(Material.AIR, false);
            }
        }
        Block spawner = world.getBlockAt(x, floor + 1, z);
        spawner.setType(Material.SPAWNER, false);
        EntityType type = SPAWNS[random.nextInt(SPAWNS.length)];
        BlockState state = spawner.getState();
        if (state instanceof CreatureSpawner cs) {
            cs.setSpawnedType(type);
            cs.update(true, false);
        }
        for (int side = -2; side <= 2; side += 4) {
            Block chest = world.getBlockAt(x - ddx * 3 + (ddx == 0 ? side : 0), floor + 1, z - ddz * 3 + (ddz == 0 ? side : 0));
            chest.setType(Material.CHEST, false);
            if (chest.getState() instanceof Chest c) {
                c.setLootTable(LootTables.SIMPLE_DUNGEON.getLootTable());
                c.setSeed(random.nextLong());
                c.update(true, false);
            }
        }
        log.info(String.format("Dungeon (%s) at %d %d %d", type.name().toLowerCase(), x, floor + 1, z));
    }

    // ------------------------------------------------------------ the way down

    private void entrance() {
        double ax = ox + rx * 0.55;
        double az = oz;
        double hr = 9;
        double pitch = 22;
        int mx = (int) Math.round(ax + hr);
        int mz = (int) Math.round(az);
        double topY = Terrain.column(world, mx, mz, Integer.MAX_VALUE).ground() + 1.5;
        mouth = mx + " " + (int) topY + " " + mz;
        boolean reached = false;
        int extra = 0;
        double travelled = 0;
        double lastLantern = -100;
        for (double t = 0; t < 2 * Math.PI * 9 && extra < 14; t += 0.04) {
            double px = ax + Math.cos(t) * hr;
            double pz = az + Math.sin(t) * hr;
            double py = topY - t * pitch / (2 * Math.PI);
            carveSphere(px, py, pz, 2.6);
            travelled += 0.04 * hr;
            if (travelled - lastLantern > 12) {
                hangLantern((int) Math.floor(px), (int) Math.floor(py), (int) Math.floor(pz));
                lastLantern = travelled;
            }
            if (!reached && isCarved((int) Math.floor(px), (int) Math.floor(py), (int) Math.floor(pz))) {
                reached = true;
            }
            if (reached) {
                extra++;
            }
        }
        log.info("Spiral way down from " + mouth + (reached ? " reaches the cavern." : " did NOT reach the cavern."));
    }

    private void carveSphere(double px, double py, double pz, double r) {
        for (int x = (int) Math.floor(px - r); x <= Math.ceil(px + r); x++) {
            for (int y = (int) Math.floor(py - r); y <= Math.ceil(py + r); y++) {
                for (int z = (int) Math.floor(pz - r); z <= Math.ceil(pz + r); z++) {
                    double d = (x + 0.5 - px) * (x + 0.5 - px) + (y + 0.5 - py) * (y + 0.5 - py) + (z + 0.5 - pz) * (z + 0.5 - pz);
                    if (d > r * r || structure.contains(key(x, y, z))) {
                        continue;
                    }
                    Block block = world.getBlockAt(x, y, z);
                    Material m = block.getType();
                    if (m.isAir() || !natural(m)) {
                        continue;
                    }
                    block.setType(Material.AIR, false);
                    tube.add(key(x, y, z));
                    changed++;
                }
            }
        }
    }

    private void hangLantern(int x, int y, int z) {
        for (int yy = y + 3; yy >= y; yy--) {
            Block block = world.getBlockAt(x, yy, z);
            if (block.getType().isAir() && world.getBlockAt(x, yy + 1, z).getType().isSolid()) {
                block.setBlockData(lantern, false);
                return;
            }
        }
    }
}
