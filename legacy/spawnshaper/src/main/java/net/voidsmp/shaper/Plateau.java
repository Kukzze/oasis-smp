package net.voidsmp.shaper;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.logging.Logger;

import org.bukkit.Axis;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.TreeType;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Orientable;
import org.bukkit.block.data.type.Leaves;
import org.bukkit.generator.structure.GeneratedStructure;
import org.bukkit.util.BoundingBox;

/**
 * Raises and levels a round plateau, blends its edge back into the land around it, keeps surface structures (the
 * village) untouched behind a soft ramp, and rings the rim and slopes with giant cherry trees.
 */
final class Plateau implements SpawnShaperPlugin.Job {

    private static final int NONE = Terrain.NONE;
    private static final int BLEND = 60;
    private static final int STRUCTURE_BLEND = 24;
    private static final int MARGIN = 40;
    private static final String DEFAULT_IGNORE = "mineshaft,buried_treasure,trail_ruins,ocean_ruin,fossil,shipwreck,ruined_portal";
    private static final int[][] SIDES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    private static final Material[] FLOWERS = {Material.DANDELION, Material.POPPY, Material.CORNFLOWER,
        Material.OXEYE_DAISY, Material.AZURE_BLUET, Material.ALLIUM};

    private interface ColumnOp {
        void apply(int x, int z, int i);
    }

    private final Logger log;
    private final File dir;
    private final World world;
    private final int cx;
    private final int cz;
    private final int radius;
    private final int half;
    private final int n;
    private final boolean edit;
    private final int baseOverride;
    private final String[] ignore;
    private final int[] ground;
    private final int[] top;
    private final int[] fluid;
    private final int[] limit;
    private final int[] newGround;
    private final int[] newTop;
    private final boolean[] edited;
    private final List<int[]> chunks = new ArrayList<>();
    private final List<BoundingBox> found = new ArrayList<>();
    private final List<String> foundNames = new ArrayList<>();
    private final List<BoundingBox> surface = new ArrayList<>();
    private final List<String> surfaceNames = new ArrayList<>();
    private final List<BoundingBox> floating = new ArrayList<>();
    private final ArrayDeque<Long> seeds = new ArrayDeque<>();
    private final Set<Long> removed = new HashSet<>();
    private final Random random = new Random(20261129L);
    private final BlockData cherryLeaves = Bukkit.createBlockData("minecraft:cherry_leaves[persistent=true]");
    private final BlockData[] cherryLogs = {
        Bukkit.createBlockData("minecraft:cherry_log[axis=x]"),
        Bukkit.createBlockData("minecraft:cherry_log[axis=y]"),
        Bukkit.createBlockData("minecraft:cherry_log[axis=z]"),
    };
    private List<int[]> treeSpots;
    private int phase;
    private int index;
    private int base;
    private int trees;
    private long changed;
    private long columns;
    private long lastReport;

    Plateau(Logger log, File dir, World world, int cx, int cz, int radius, int baseOverride, String ignore, boolean edit) {
        this.log = log;
        this.dir = dir;
        this.world = world;
        this.cx = cx;
        this.cz = cz;
        this.radius = radius;
        this.baseOverride = baseOverride;
        this.edit = edit;
        this.ignore = (DEFAULT_IGNORE + "," + ignore).toLowerCase(Locale.ROOT).split(",");
        this.half = radius + MARGIN;
        this.n = half * 2 + 1;
        ground = new int[n * n];
        top = new int[n * n];
        fluid = new int[n * n];
        limit = new int[n * n];
        newGround = new int[n * n];
        newTop = new int[n * n];
        edited = new boolean[n * n];
        Arrays.fill(ground, NONE);
        for (int x = (cx - half) >> 4; x <= (cx + half) >> 4; x++) {
            for (int z = (cz - half) >> 4; z <= (cz + half) >> 4; z++) {
                chunks.add(new int[] {x, z});
            }
        }
    }

    // ------------------------------------------------------------ driver

    @Override
    public boolean step(long deadline) {
        while (System.nanoTime() < deadline) {
            switch (phase) {
                case 0 -> {
                    if (index < chunks.size()) {
                        collect(chunks.get(index++));
                    } else {
                        next();
                    }
                }
                case 1 -> {
                    classify();
                    next();
                }
                case 2 -> eachChunk(this::scan);
                case 3 -> {
                    plan();
                    if (!edit) {
                        return true;
                    }
                    next();
                }
                case 4 -> eachChunk(this::shape);
                case 5 -> eachChunk(this::bank);
                case 6 -> {
                    if (!cleanup()) {
                        next();
                    }
                }
                case 7 -> eachChunk(this::decorate);
                case 8 -> {
                    if (treeSpots == null) {
                        treeSpots = ringSpots();
                    }
                    if (index < treeSpots.size()) {
                        plant(treeSpots.get(index++));
                    } else {
                        next();
                    }
                }
                case 9 -> eachChunk(this::rescan);
                default -> {
                    finish();
                    return true;
                }
            }
        }
        if (System.currentTimeMillis() - lastReport > 10_000) {
            lastReport = System.currentTimeMillis();
            log.info(String.format("Plateau phase %d, step %d, %d blocks changed", phase, index, changed));
        }
        return false;
    }

    private void next() {
        phase++;
        index = 0;
    }

    private void eachChunk(ColumnOp op) {
        if (index >= chunks.size()) {
            next();
            return;
        }
        int[] c = chunks.get(index++);
        world.getChunkAt(c[0], c[1]);
        for (int x = c[0] << 4; x < (c[0] << 4) + 16; x++) {
            for (int z = c[1] << 4; z < (c[1] << 4) + 16; z++) {
                if (inSquare(x, z)) {
                    op.apply(x, z, idx(x, z));
                }
            }
        }
    }

    private boolean inSquare(int x, int z) {
        return Math.abs(x - cx) <= half && Math.abs(z - cz) <= half;
    }

    private int idx(int x, int z) {
        return (x - cx + half) * n + (z - cz + half);
    }

    private double dist(int x, int z) {
        return Math.hypot(x - cx, z - cz);
    }

    private static long key(int x, int y, int z) {
        return ((long) x & 0x3FFFFFFL) << 38 | ((long) z & 0x3FFFFFFL) << 12 | (y & 0xFFFL);
    }

    private void set(int x, int y, int z, Material type) {
        Block block = world.getBlockAt(x, y, z);
        if (block.getType() != type) {
            block.setType(type, false);
            changed++;
        }
    }

    // ------------------------------------------------------------ scan

    @SuppressWarnings({"deprecation", "removal"})
    private void collect(int[] c) {
        world.getChunkAt(c[0], c[1]);
        for (GeneratedStructure s : world.getStructures(c[0], c[1])) {
            BoundingBox box = s.getBoundingBox();
            if (found.stream().noneMatch(b -> b.equals(box))) {
                found.add(box);
                foundNames.add(String.valueOf(s.getStructure().getKey()));
            }
        }
    }

    private void classify() {
        for (int k = 0; k < found.size(); k++) {
            BoundingBox b = found.get(k);
            String name = foundNames.get(k);
            Terrain.Kind kind = Terrain.classify(world, b);
            boolean ignored = false;
            if (kind == Terrain.Kind.SURFACE) {
                for (String token : ignore) {
                    ignored |= !token.isBlank() && name.toLowerCase(Locale.ROOT).contains(token.trim());
                }
                if (!ignored) {
                    surface.add(b);
                    surfaceNames.add(name);
                }
            } else if (kind == Terrain.Kind.FLOATING) {
                floating.add(b);
            }
            log.info(String.format("  %-11s %-44s %.0f %.0f %.0f -> %.0f %.0f %.0f", ignored ? "IGNORED" : kind, name,
                    b.getMinX(), b.getMinY(), b.getMinZ(), b.getMaxX(), b.getMaxY(), b.getMaxZ()));
        }
    }

    private void scan(int x, int z, int i) {
        Terrain.Column c = Terrain.column(world, x, z, Terrain.ceilingAt(floating, x, z));
        ground[i] = c.ground();
        top[i] = c.top();
        fluid[i] = c.fluid();
        limit[i] = c.limit();
    }

    private void rescan(int x, int z, int i) {
        Terrain.Column c = Terrain.column(world, x, z, Terrain.ceilingAt(floating, x, z));
        ground[i] = c.ground();
        fluid[i] = c.fluid();
    }

    // ------------------------------------------------------------ shape of the plateau

    private double structureDistance(int x, int z) {
        double nearest = Double.MAX_VALUE;
        for (BoundingBox b : surface) {
            double dx = Math.max(0, Math.max(b.getMinX() - 2 - x, x - b.getMaxX() - 2));
            double dz = Math.max(0, Math.max(b.getMinZ() - 2 - z, z - b.getMaxZ() - 2));
            nearest = Math.min(nearest, Math.hypot(dx, dz));
        }
        return nearest;
    }

    /** 1 on the flat top, falling to 0 at the rim and next to kept structures. */
    private double weight(int x, int z) {
        double d = dist(x, z);
        if (d > radius) {
            return 0;
        }
        double a = Math.atan2(z - cz, x - cx);
        double edge = radius - 13 + 7 * Math.sin(3 * a + 1.3) + 5 * Math.sin(7 * a + 0.4);
        return Terrain.smooth((edge - d) / BLEND) * Terrain.smooth(structureDistance(x, z) / STRUCTURE_BLEND);
    }

    private int target(int x, int z, int g, double w) {
        double rolling = 1.3 * Math.sin(x / 37.0) * Math.cos(z / 41.0) + 0.8 * Math.sin((x + z) / 23.0);
        return (int) Math.round(g + (base + rolling - g) * w);
    }

    private void plan() {
        int[] heights = new int[n * n];
        int k = 0;
        for (int x = cx - radius; x <= cx + radius; x++) {
            for (int z = cz - radius; z <= cz + radius; z++) {
                int g = ground[idx(x, z)];
                if (dist(x, z) <= radius && g != NONE && structureDistance(x, z) > STRUCTURE_BLEND) {
                    heights[k++] = g;
                }
            }
        }
        heights = Arrays.copyOf(heights, k);
        Arrays.sort(heights);
        if (k == 0) {
            heights = new int[] {64};
            k = 1;
        }
        base = baseOverride != NONE ? baseOverride : heights[k * 3 / 4] + 3;
        long cut = 0;
        long fill = 0;
        long wet = 0;
        for (int x = cx - radius; x <= cx + radius; x++) {
            for (int z = cz - radius; z <= cz + radius; z++) {
                int i = idx(x, z);
                double w = weight(x, z);
                if (w <= 0 || ground[i] == NONE) {
                    continue;
                }
                int h = target(x, z, ground[i], w);
                cut += Math.max(0, ground[i] - h);
                fill += Math.max(0, h - ground[i]);
                if (fluid[i] != NONE) {
                    wet++;
                }
            }
        }
        log.info(String.format("Ground in circle: min %d, p10 %d, p25 %d, median %d, p75 %d, p90 %d, max %d. Plateau height %d.",
                heights[0], heights[k / 10], heights[k / 4], heights[k / 2], heights[k * 3 / 4], heights[k * 9 / 10], heights[k - 1], base));
        log.info(String.format("Estimate: %d blocks dug, %d filled, %d water columns. Kept structures: %d, floating: %d",
                cut, fill, wet, surface.size(), floating.size()));
        BufferedImage img = Terrain.relief(n, ground, fluid);
        overlay(img);
        File file = new File(dir, edit ? "before.png" : "scan.png");
        Terrain.save(img, file);
        log.info("Wrote " + file.getAbsolutePath());
    }

    private void overlay(BufferedImage img) {
        int minX = cx - half;
        int minZ = cz - half;
        Terrain.grid(img, minX, minZ, 1);
        for (int k = 0; k < surface.size(); k++) {
            String name = surfaceNames.get(k);
            Terrain.box(img, surface.get(k), minX, minZ, 1, new Color(0, 120, 0), name.substring(name.indexOf(':') + 1));
        }
        for (BoundingBox b : floating) {
            Terrain.box(img, b, minX, minZ, 1, new Color(30, 60, 220), "floating");
        }
        Graphics2D g = img.createGraphics();
        g.setColor(new Color(200, 0, 0));
        g.drawOval(half - radius, half - radius, radius * 2, radius * 2);
        int flat = radius - 13 - BLEND;
        g.setColor(new Color(220, 120, 0));
        g.drawOval(half - flat, half - flat, flat * 2, flat * 2);
        g.dispose();
        Location spawn = world.getSpawnLocation();
        Terrain.marker(img, spawn.getBlockX() - minX, spawn.getBlockZ() - minZ, Color.MAGENTA, "spawn");
        Terrain.marker(img, half, half, Color.RED, "centre");
    }

    private void shape(int x, int z, int i) {
        int g = ground[i];
        newGround[i] = g;
        newTop[i] = g;
        if (g == NONE) {
            return;
        }
        double w = weight(x, z);
        if (w <= 0) {
            return;
        }
        int h = target(x, z, g, w);
        if (h == g && w < 0.5) {
            return;
        }
        edited[i] = true;
        columns++;
        int lo = Math.min(g, h);
        int hi = Math.min(limit[i], Math.max(top[i], Math.max(g, h)));
        for (int y = lo + 1; y <= hi; y++) {
            Block block = world.getBlockAt(x, y, z);
            Material m = block.getType();
            if (m.isAir()) {
                continue;
            }
            if (Terrain.treeLike(m) || Terrain.leaves(m)) {
                seeds.add(key(x, y, z));
            }
            block.setType(Material.AIR, false);
            changed++;
        }
        for (int y = lo - 3; y <= h; y++) {
            set(x, y, z, y == h ? Material.GRASS_BLOCK : y >= h - 3 ? Material.DIRT : Material.STONE);
        }
        newGround[i] = h;
        newTop[i] = h;
        if (fluid[i] != NONE && fluid[i] > h && w < 0.95) {
            // lakes on the slopes stay lakes, only shallower
            set(x, h, z, Material.DIRT);
            for (int y = h + 1; y <= fluid[i]; y++) {
                set(x, y, z, Material.WATER);
            }
            newTop[i] = fluid[i];
        }
    }

    /** A dry column lowered next to standing water gets a bank up to the water level so nothing flows in. */
    private void bank(int x, int z, int i) {
        if (!edited[i] || newTop[i] != newGround[i]) {
            return;
        }
        int h = newGround[i];
        int level = h;
        for (int[] s : SIDES) {
            for (int y = h + 1; y <= h + 16; y++) {
                if (Terrain.liquid(world.getBlockAt(x + s[0], y, z + s[1]).getType())) {
                    level = Math.max(level, y);
                }
            }
        }
        if (level == h) {
            return;
        }
        for (int y = h; y < level; y++) {
            set(x, y, z, Material.DIRT);
        }
        set(x, level, z, Material.GRASS_BLOCK);
        newGround[i] = level;
        newTop[i] = level;
    }

    // ------------------------------------------------------------ remove tree parts left hanging

    private boolean cleanup() {
        Long k = seeds.poll();
        if (k == null) {
            return false;
        }
        int x = (int) (k >> 38);
        int y = (int) (k << 52 >> 52);
        int z = (int) (k << 26 >> 38);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx != 0 || dy != 0 || dz != 0) {
                        visit(x + dx, y + dy, z + dz);
                    }
                }
            }
        }
        return true;
    }

    private void visit(int x, int y, int z) {
        long k = key(x, y, z);
        if (removed.contains(k) || dist(x, z) > radius + 12 || structureDistance(x, z) <= 0) {
            return;
        }
        Block block = world.getBlockAt(x, y, z);
        Material m = block.getType();
        boolean leaf = Terrain.leaves(m);
        if (!leaf && !Terrain.treeLike(m) && m != Material.VINE) {
            return;
        }
        if (leaf && block.getBlockData() instanceof Leaves l && l.isPersistent()) {
            return;
        }
        boolean drop;
        if (inSquare(x, z) && edited[idx(x, z)] && y > newTop[idx(x, z)]) {
            drop = true;
        } else if (leaf) {
            drop = !logNear(x, y, z);
        } else if (m == Material.VINE) {
            drop = true;
        } else {
            Material below = world.getBlockAt(x, y - 1, z).getType();
            boolean branch = block.getBlockData() instanceof Orientable o && o.getAxis() != Axis.Y;
            drop = branch || !below.isSolid() || Terrain.leaves(below);
        }
        if (drop) {
            block.setType(Material.AIR, false);
            changed++;
            removed.add(k);
            seeds.add(k);
        }
    }

    private boolean logNear(int x, int y, int z) {
        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -2; dy <= 2; dy++) {
                for (int dz = -2; dz <= 2; dz++) {
                    if (Terrain.treeLike(world.getBlockAt(x + dx, y + dy, z + dz).getType())) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    // ------------------------------------------------------------ decoration

    private void decorate(int x, int z, int i) {
        if (!edited[i] || newTop[i] != newGround[i] || weight(x, z) < 0.95) {
            return;
        }
        Block above = world.getBlockAt(x, newGround[i] + 1, z);
        if (!above.getType().isAir() || world.getBlockAt(x, newGround[i], z).getType() != Material.GRASS_BLOCK) {
            return;
        }
        double r = random.nextDouble();
        if (r < 0.0005) {
            world.generateTree(above.getLocation(), random.nextBoolean() ? TreeType.TREE : TreeType.BIRCH);
        } else if (r < 0.025) {
            above.setType(FLOWERS[random.nextInt(FLOWERS.length)], false);
        } else if (r < 0.2) {
            above.setType(Material.SHORT_GRASS, false);
        }
    }

    private List<int[]> ringSpots() {
        List<int[]> spots = new ArrayList<>();
        int[] insets = {70, 48, 26};
        for (int r = 0; r < insets.length; r++) {
            double ring = radius - insets[r];
            int count = (int) Math.round(2 * Math.PI * ring / 22);
            for (int k = 0; k < count; k++) {
                double a = 2 * Math.PI * (k + (r % 2) * 0.5) / count + (random.nextDouble() - 0.5) * 0.04;
                double d = ring + random.nextInt(9) - 4;
                spots.add(new int[] {(int) Math.round(cx + Math.cos(a) * d), (int) Math.round(cz + Math.sin(a) * d)});
            }
        }
        return spots;
    }

    private void plant(int[] spot) {
        int x = spot[0];
        int z = spot[1];
        if (structureDistance(x, z) < 12) {
            return;
        }
        int ceiling = Terrain.ceilingAt(floating, x, z);
        int baseY = Integer.MIN_VALUE;
        for (int dx = 0; dx <= 1; dx++) {
            for (int dz = 0; dz <= 1; dz++) {
                Terrain.Column c = Terrain.column(world, x + dx, z + dz, ceiling);
                if (c.fluid() != NONE || !world.getBlockAt(x + dx, c.ground(), z + dz).getType().isSolid()) {
                    return;
                }
                baseY = Math.max(baseY, c.ground() + 1);
            }
        }
        if (baseY + 32 > ceiling) {
            return;
        }
        giantCherry(x, baseY, z);
        trees++;
        for (int t = 0; t < 2; t++) {
            int sx = x + random.nextInt(19) - 9;
            int sz = z + random.nextInt(19) - 9;
            Terrain.Column c = Terrain.column(world, sx, sz, ceiling);
            if (c.fluid() == NONE && world.getBlockAt(sx, c.ground(), sz).getType() == Material.GRASS_BLOCK) {
                world.generateTree(new Location(world, sx, c.ground() + 1, sz), TreeType.CHERRY);
            }
        }
    }

    private void log(int x, int y, int z, int axis) {
        world.getBlockAt(x, y, z).setBlockData(cherryLogs[axis], false);
        changed++;
    }

    private void leafBlob(double bx, double by, double bz, double rx, double ry) {
        for (int x = (int) Math.floor(bx - rx); x <= Math.ceil(bx + rx); x++) {
            for (int y = (int) Math.floor(by - ry); y <= Math.ceil(by + ry); y++) {
                for (int z = (int) Math.floor(bz - rx); z <= Math.ceil(bz + rx); z++) {
                    double d = Math.pow((x - bx) / rx, 2) + Math.pow((y - by) / ry, 2) + Math.pow((z - bz) / rx, 2);
                    if (d > 1 || (d > 0.7 && random.nextDouble() < 0.35)) {
                        continue;
                    }
                    Block block = world.getBlockAt(x, y, z);
                    if (!block.getType().isAir()) {
                        continue;
                    }
                    block.setBlockData(cherryLeaves, false);
                    changed++;
                    if (y < by - ry * 0.4 && random.nextDouble() < 0.12) {
                        Block hang = world.getBlockAt(x, y - 1, z);
                        if (hang.getType().isAir()) {
                            hang.setBlockData(cherryLeaves, false);
                        }
                    }
                }
            }
        }
    }

    private void giantCherry(int x, int y, int z) {
        int height = 13 + random.nextInt(7);
        for (int dx = 0; dx <= 1; dx++) {
            for (int dz = 0; dz <= 1; dz++) {
                // reach down to solid ground on uneven terrain so the trunk never floats
                for (int yy = y - 1; yy > y - 12 && !world.getBlockAt(x + dx, yy, z + dz).getType().isSolid(); yy--) {
                    log(x + dx, yy, z + dz, 1);
                }
                for (int dy = 0; dy < height; dy++) {
                    log(x + dx, y + dy, z + dz, 1);
                }
            }
        }
        int branches = 3 + random.nextInt(3);
        double turn = random.nextDouble() * Math.PI * 2;
        for (int b = 0; b < branches; b++) {
            double angle = turn + 2 * Math.PI * b / branches + (random.nextDouble() - 0.5) * 0.6;
            int length = 5 + random.nextInt(4);
            double px = x + 1;
            double pz = z + 1;
            double py = y + height - 4 - random.nextInt(3);
            int axis = Math.abs(Math.cos(angle)) > Math.abs(Math.sin(angle)) ? 0 : 2;
            for (int s = 0; s < length; s++) {
                px += Math.cos(angle);
                pz += Math.sin(angle);
                py += 0.6;
                log((int) Math.floor(px), (int) Math.floor(py), (int) Math.floor(pz), axis);
            }
            leafBlob(px, py + 1, pz, 4.5 + random.nextDouble() * 1.5, 3 + random.nextDouble());
        }
        leafBlob(x + 1, y + height + 1, z + 1, 6 + random.nextDouble() * 1.5, 4);
        for (int i = 0; i < 70; i++) {
            int px = x + random.nextInt(23) - 10;
            int pz = z + random.nextInt(23) - 10;
            int py = Terrain.column(world, px, pz, y + 40).ground();
            Block soil = world.getBlockAt(px, py, pz);
            Block above = world.getBlockAt(px, py + 1, pz);
            if (soil.getType() == Material.GRASS_BLOCK && (above.getType().isAir() || above.getType() == Material.SHORT_GRASS)) {
                String facing = new String[] {"north", "south", "east", "west"}[random.nextInt(4)];
                above.setBlockData(Bukkit.createBlockData("minecraft:pink_petals[flower_amount=" + (1 + random.nextInt(4))
                        + ",facing=" + facing + "]"), false);
                changed++;
            }
        }
    }

    // ------------------------------------------------------------ report

    private void finish() {
        BufferedImage img = Terrain.relief(n, ground, fluid);
        overlay(img);
        File file = new File(dir, "after.png");
        Terrain.save(img, file);
        log.info(String.format("Plateau done at height %d: %d columns reshaped, %d blocks changed, %d giant cherry trees. Wrote %s",
                base, columns, changed, trees, file.getAbsolutePath()));
    }
}
