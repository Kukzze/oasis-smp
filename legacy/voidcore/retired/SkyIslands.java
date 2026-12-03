package net.voidsmp.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Consumer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.TreeType;
import org.bukkit.World;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.block.data.Directional;
import org.bukkit.entity.EntityType;
import org.bukkit.loot.LootTable;
import org.bukkit.loot.Lootable;
import org.bukkit.plugin.java.JavaPlugin;

/** Builds a fixed set of themed floating islands above the overworld, once. */
final class SkyIslands {

    enum Theme { MEADOW, CHERRY, FROZEN, MESA, MUSHROOM, CRYSTAL, DUNGEON, CITADEL }

    record Plan(Theme theme, int x, int y, int z, int radius, int ladderX, int ladderZ, int ladderGround) { }

    private static final int[] DISTANCES = {130, 360, 560, 760, 960, 1160, 1380, 1650};
    private static final int[] RADII = {18, 17, 16, 18, 16, 15, 17, 21};
    private static final int FLAT_RADIUS = 7;
    private static final int MAX_TOP = 296;

    private final JavaPlugin plugin;
    private final Path registry;

    SkyIslands(JavaPlugin plugin) {
        this.plugin = plugin;
        this.registry = plugin.getDataFolder().toPath().resolve("sky-islands.txt");
    }

    List<String> list() throws IOException {
        return Files.exists(registry) ? Files.readAllLines(registry, StandardCharsets.UTF_8) : List.of();
    }

    /** Plans every island, then builds one per second so the server keeps ticking. */
    String build(World world, Consumer<String> report) throws IOException {
        if (Files.exists(registry)) {
            return "Sky islands already exist (see /voidislands list).";
        }
        Random random = new Random(world.getSeed() ^ 0x5EED_15L);
        Location spawn = world.getSpawnLocation();
        List<Plan> plans = new ArrayList<>();
        Theme[] themes = Theme.values();
        for (int i = 0; i < themes.length; i++) {
            Plan plan = plan(world, random, spawn, themes[i], i);
            if (plan != null) {
                plans.add(plan);
            }
        }

        List<String> lines = new ArrayList<>();
        for (Plan plan : plans) {
            lines.add(String.format("%s %d %d %d", plan.theme(), plan.x(), plan.y(), plan.z()));
        }
        Files.createDirectories(registry.getParent());
        Files.write(registry, lines, StandardCharsets.UTF_8);

        for (int i = 0; i < plans.size(); i++) {
            Plan plan = plans.get(i);
            long seed = random.nextLong();
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                int placed = new Builder(world, plan, new Random(seed)).build();
                report.accept(String.format("Built %s island at %d %d %d (%d blocks).",
                        plan.theme(), plan.x(), plan.y(), plan.z(), placed));
            }, 20L * (i + 1));
        }
        return "Building " + plans.size() + " sky islands...";
    }

    private static Plan plan(World world, Random random, Location spawn, Theme theme, int index) {
        int radius = RADII[index];
        int depth = (int) Math.ceil(radius * 1.15) + 10;
        double angle = index * Math.toRadians(137.5) + random.nextDouble() * 0.4;
        int distance = DISTANCES[index];
        for (int attempt = 0; attempt < 6; attempt++, angle += 0.6) {
            int x = spawn.getBlockX() + (int) Math.round(Math.cos(angle) * distance);
            int z = spawn.getBlockZ() + (int) Math.round(Math.sin(angle) * distance);
            int ground = maxGround(world, x, z, radius);
            int preferred = theme == Theme.CITADEL ? 235 : 168 + random.nextInt(40);
            int y = Math.max(preferred, ground + 25 + depth);
            if (y > MAX_TOP) {
                continue;
            }
            if (theme != Theme.MEADOW) {
                return new Plan(theme, x, y, z, radius, 0, 0, 0);
            }
            double toSpawn = Math.atan2(spawn.getZ() - z, spawn.getX() - x);
            int lx = x + (int) Math.round(Math.cos(toSpawn) * radius * 0.55);
            int lz = z + (int) Math.round(Math.sin(toSpawn) * radius * 0.55);
            return new Plan(theme, x, y, z, radius, lx, lz, world.getHighestBlockYAt(lx, lz + 1));
        }
        return null;
    }

    private static int maxGround(World world, int x, int z, int radius) {
        int max = world.getHighestBlockYAt(x, z);
        for (int i = 0; i < 12; i++) {
            double a = Math.PI * 2 * i / 12;
            for (double r : new double[] {radius * 0.5, radius}) {
                max = Math.max(max, world.getHighestBlockYAt(
                        x + (int) Math.round(Math.cos(a) * r), z + (int) Math.round(Math.sin(a) * r)));
            }
        }
        return max;
    }

    /** Places the blocks of a single island. */
    private static final class Builder {

        private final World world;
        private final Plan plan;
        private final Random random;
        private final int size;
        private final int[][] top;
        private final int[][] bottom;
        private final double[] phase = new double[4];
        private int placed;

        Builder(World world, Plan plan, Random random) {
            this.world = world;
            this.plan = plan;
            this.random = random;
            this.size = plan.radius() * 2 + 1;
            this.top = new int[size][size];
            this.bottom = new int[size][size];
            for (int i = 0; i < phase.length; i++) {
                phase[i] = random.nextDouble() * Math.PI * 2;
            }
        }

        int build() {
            shape();
            veins();
            decorate();
            structure();
            if (plan.theme() == Theme.MEADOW) {
                ladder();
            }
            if (plan.theme() == Theme.MEADOW || plan.theme() == Theme.CHERRY) {
                waterfall();
            }
            return placed;
        }

        // ---------------------------------------------------------------- terrain

        private double edge(double angle) {
            return plan.radius() * (0.82 + 0.10 * Math.sin(3 * angle + phase[0])
                    + 0.06 * Math.sin(5 * angle + phase[1]) + 0.04 * Math.sin(7 * angle + phase[2]));
        }

        private double fraction(int dx, int dz) {
            return Math.hypot(dx, dz) / edge(Math.atan2(dz, dx));
        }

        private void shape() {
            int r = plan.radius();
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    top[dx + r][dz + r] = Integer.MIN_VALUE;
                    double t = fraction(dx, dz);
                    if (t > 1.0) {
                        continue;
                    }
                    double d = Math.hypot(dx, dz);
                    int surface = plan.y();
                    if (d > FLAT_RADIUS) {
                        surface += (int) Math.round(1.8 * t * Math.sin(dx * 0.35 + phase[3]) * Math.cos(dz * 0.35 + phase[0]));
                    }
                    if (t > 0.9) {
                        surface -= 1;
                    }
                    int depth = 2 + (int) Math.round(Math.pow(1.0 - t, 0.75) * r * 1.15) + random.nextInt(2);
                    if (t < 0.8 && random.nextDouble() < 0.06) {
                        depth += 2 + random.nextInt(6);
                    }
                    int base = surface - depth;
                    top[dx + r][dz + r] = surface;
                    bottom[dx + r][dz + r] = base;
                    for (int y = base; y <= surface; y++) {
                        set(plan.x() + dx, y, plan.z() + dz, layer(surface - y, y));
                    }
                }
            }
        }

        private Material layer(int belowSurface, int y) {
            if (belowSurface == 0) {
                return switch (plan.theme()) {
                    case MESA -> Material.RED_SAND;
                    case MUSHROOM -> Material.MYCELIUM;
                    case CRYSTAL -> Material.CALCITE;
                    case DUNGEON -> Material.MOSS_BLOCK;
                    default -> Material.GRASS_BLOCK;
                };
            }
            if (belowSurface <= 3) {
                return switch (plan.theme()) {
                    case MESA -> Material.RED_SANDSTONE;
                    case CRYSTAL -> Material.CALCITE;
                    case DUNGEON -> random.nextBoolean() ? Material.MOSSY_COBBLESTONE : Material.COBBLESTONE;
                    case FROZEN -> belowSurface == 1 ? Material.DIRT : Material.PACKED_ICE;
                    default -> Material.DIRT;
                };
            }
            return switch (plan.theme()) {
                case MESA -> switch (Math.floorMod(y, 6)) {
                    case 0 -> Material.ORANGE_TERRACOTTA;
                    case 1 -> Material.TERRACOTTA;
                    case 2 -> Material.RED_TERRACOTTA;
                    case 3 -> Material.YELLOW_TERRACOTTA;
                    case 4 -> Material.WHITE_TERRACOTTA;
                    default -> Material.BROWN_TERRACOTTA;
                };
                case CRYSTAL, CITADEL -> Material.DEEPSLATE;
                default -> Material.STONE;
            };
        }

        private void veins() {
            double scale = Math.pow(plan.radius() / 18.0, 2);
            boolean rich = plan.theme() == Theme.CRYSTAL;
            vein(Material.COAL_ORE, scale * 10, 4, 7);
            vein(Material.IRON_ORE, scale * 8, 3, 6);
            vein(Material.COPPER_ORE, scale * 6, 4, 7);
            vein(Material.GOLD_ORE, scale * (plan.theme() == Theme.CITADEL || plan.theme() == Theme.MESA ? 8 : 4), 3, 6);
            vein(Material.REDSTONE_ORE, scale * 4, 3, 6);
            vein(Material.LAPIS_ORE, scale * 3, 3, 6);
            vein(Material.DIAMOND_ORE, scale * (rich ? 5 : 2), 2, 5);
            vein(Material.EMERALD_ORE, scale * (rich ? 3 : 1), 1, 3);
        }

        private void vein(Material ore, double count, int minSize, int maxSize) {
            int r = plan.radius();
            int veins = (int) Math.round(count);
            for (int v = 0; v < veins; v++) {
                for (int attempt = 0; attempt < 20; attempt++) {
                    int dx = random.nextInt(size) - r;
                    int dz = random.nextInt(size) - r;
                    int surface = top[dx + r][dz + r];
                    if (surface == Integer.MIN_VALUE || surface - 4 <= bottom[dx + r][dz + r]) {
                        continue;
                    }
                    int y = bottom[dx + r][dz + r] + random.nextInt(surface - 4 - bottom[dx + r][dz + r]);
                    int blocks = minSize + random.nextInt(maxSize - minSize + 1);
                    int x = plan.x() + dx;
                    int z = plan.z() + dz;
                    for (int b = 0; b < blocks; b++) {
                        Material current = world.getBlockAt(x, y, z).getType();
                        if (current.isSolid() && !current.name().endsWith("_ORE") && current != Material.GRASS_BLOCK) {
                            set(x, y, z, current == Material.DEEPSLATE ? deepslate(ore) : ore);
                        }
                        x += random.nextInt(3) - 1;
                        y += random.nextInt(3) - 1;
                        z += random.nextInt(3) - 1;
                    }
                    break;
                }
            }
        }

        private static Material deepslate(Material ore) {
            return Material.valueOf("DEEPSLATE_" + ore.name());
        }

        // ---------------------------------------------------------------- surface

        private void decorate() {
            TreeType[] trees = switch (plan.theme()) {
                case MEADOW -> new TreeType[] {TreeType.TREE, TreeType.BIRCH, TreeType.BIG_TREE};
                case CHERRY -> new TreeType[] {TreeType.CHERRY};
                case FROZEN -> new TreeType[] {TreeType.REDWOOD, TreeType.TALL_REDWOOD};
                case MUSHROOM -> new TreeType[] {TreeType.RED_MUSHROOM, TreeType.BROWN_MUSHROOM};
                case CITADEL -> new TreeType[] {TreeType.DARK_OAK, TreeType.TREE};
                default -> new TreeType[0];
            };
            int r = plan.radius();
            if (trees.length > 0) {
                int wanted = 4 + random.nextInt(3);
                for (int attempt = 0; attempt < 40 && wanted > 0; attempt++) {
                    int dx = random.nextInt(size) - r;
                    int dz = random.nextInt(size) - r;
                    double t = fraction(dx, dz);
                    if (Math.hypot(dx, dz) <= FLAT_RADIUS + 1 || t > 0.8) {
                        continue;
                    }
                    Location at = new Location(world, plan.x() + dx, top[dx + r][dz + r] + 1, plan.z() + dz);
                    if (world.generateTree(at, random, trees[random.nextInt(trees.length)])) {
                        wanted--;
                    }
                }
            }
            if (plan.theme() == Theme.CRYSTAL) {
                spikes();
            }
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    int surface = top[dx + r][dz + r];
                    if (surface == Integer.MIN_VALUE || Math.hypot(dx, dz) <= FLAT_RADIUS) {
                        continue;
                    }
                    int x = plan.x() + dx;
                    int z = plan.z() + dz;
                    if (!world.getBlockAt(x, surface + 1, z).getType().isAir()) {
                        continue;
                    }
                    Material plant = plant();
                    if (plant == null) {
                        continue;
                    }
                    set(x, surface + 1, z, plant);
                    if (plant == Material.CACTUS) {
                        for (int h = 2; h <= 1 + random.nextInt(3); h++) {
                            set(x, surface + h, z, Material.CACTUS);
                        }
                    }
                }
            }
        }

        private Material plant() {
            double roll = random.nextDouble();
            return switch (plan.theme()) {
                case MEADOW, CITADEL -> roll < 0.30 ? Material.SHORT_GRASS
                        : roll < 0.40 ? pick(Material.POPPY, Material.DANDELION, Material.CORNFLOWER,
                                Material.OXEYE_DAISY, Material.AZURE_BLUET) : null;
                case CHERRY -> roll < 0.35 ? Material.PINK_PETALS : roll < 0.45 ? Material.SHORT_GRASS : null;
                case FROZEN -> Material.SNOW;
                case MESA -> roll < 0.05 ? Material.DEAD_BUSH : roll < 0.08 ? Material.CACTUS : null;
                case MUSHROOM -> roll < 0.12 ? pick(Material.RED_MUSHROOM, Material.BROWN_MUSHROOM) : null;
                case CRYSTAL -> roll < 0.10 ? Material.AMETHYST_CLUSTER : null;
                case DUNGEON -> roll < 0.15 ? Material.SHORT_GRASS : roll < 0.18 ? Material.COBWEB : null;
            };
        }

        private Material pick(Material... options) {
            return options[random.nextInt(options.length)];
        }

        private void spikes() {
            int r = plan.radius();
            for (int s = 0; s < 6; s++) {
                int dx = random.nextInt(size) - r;
                int dz = random.nextInt(size) - r;
                if (Math.hypot(dx, dz) <= FLAT_RADIUS + 1 || fraction(dx, dz) > 0.85) {
                    continue;
                }
                int surface = top[dx + r][dz + r];
                int height = 2 + random.nextInt(4);
                for (int h = 1; h <= height; h++) {
                    set(plan.x() + dx, surface + h, plan.z() + dz, Material.AMETHYST_BLOCK);
                }
                set(plan.x() + dx, surface + height + 1, plan.z() + dz, Material.AMETHYST_CLUSTER);
            }
        }

        private void waterfall() {
            int r = plan.radius();
            for (int attempt = 0; attempt < 200; attempt++) {
                int dx = random.nextInt(size) - r;
                int dz = random.nextInt(size) - r;
                double t = fraction(dx, dz);
                if (t > 0.86 && t <= 0.95) {
                    int x = plan.x() + dx;
                    int z = plan.z() + dz;
                    world.getBlockAt(x, top[dx + r][dz + r], z).setType(Material.WATER, true);
                    placed++;
                    return;
                }
            }
        }

        // ---------------------------------------------------------------- structures

        private void structure() {
            int y = plan.y();
            for (int dx = -FLAT_RADIUS + 1; dx <= FLAT_RADIUS - 1; dx++) {
                for (int dz = -FLAT_RADIUS + 1; dz <= FLAT_RADIUS - 1; dz++) {
                    for (int h = 1; h <= 12; h++) {
                        set(plan.x() + dx, y + h, plan.z() + dz, Material.AIR);
                    }
                }
            }
            switch (plan.theme()) {
                case MEADOW -> {
                    shrine(Material.STONE_BRICKS, Material.OAK_PLANKS);
                    chest(0, 1, 0, "chests/simple_dungeon");
                    chest(1, 1, 0, "chests/village/village_weaponsmith");
                }
                case CHERRY -> tower(Material.CHERRY_PLANKS, "chests/buried_treasure", "chests/village/village_toolsmith");
                case FROZEN -> hut(Material.SNOW_BLOCK, Material.PACKED_ICE, "chests/igloo_chest", "chests/stronghold_corridor");
                case MESA -> {
                    shrine(Material.CUT_RED_SANDSTONE, Material.SMOOTH_RED_SANDSTONE);
                    chest(0, 1, 0, "chests/desert_pyramid");
                    chest(1, 1, 0, "chests/desert_pyramid");
                }
                case MUSHROOM -> hut(Material.MUSHROOM_STEM, Material.RED_MUSHROOM_BLOCK,
                        "chests/shipwreck_treasure", "chests/shipwreck_supply");
                case CRYSTAL -> {
                    shrine(Material.AMETHYST_BLOCK, Material.CALCITE);
                    chest(0, 1, 0, "chests/ancient_city");
                }
                case DUNGEON -> dungeon();
                case CITADEL -> citadel();
            }
        }

        private void shrine(Material pillar, Material roof) {
            for (int dx = -4; dx <= 4; dx++) {
                for (int dz = -4; dz <= 4; dz++) {
                    rel(dx, 0, dz, pillar);
                }
            }
            for (int sx : new int[] {-3, 3}) {
                for (int sz : new int[] {-3, 3}) {
                    for (int h = 1; h <= 4; h++) {
                        rel(sx, h, sz, pillar);
                    }
                }
            }
            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -3; dz <= 3; dz++) {
                    rel(dx, 5, dz, roof);
                }
            }
            rel(0, 4, 0, Material.LANTERN);
            if (world.getBlockAt(plan.x(), plan.y() + 4, plan.z()).getBlockData()
                    instanceof org.bukkit.block.data.type.Lantern lantern) {
                lantern.setHanging(true);
                world.getBlockAt(plan.x(), plan.y() + 4, plan.z()).setBlockData(lantern, false);
            }
        }

        private void tower(Material wall, String topLoot, String bottomLoot) {
            for (int h = 0; h <= 11; h++) {
                for (int dx = -3; dx <= 3; dx++) {
                    for (int dz = -3; dz <= 3; dz++) {
                        double d = Math.hypot(dx, dz);
                        boolean ring = d >= 2.5 && d < 3.5;
                        boolean floor = (h == 0 || h == 10) && d < 3.5;
                        boolean battlement = h == 11 && ring && Math.floorMod(dx + dz, 2) == 0;
                        if ((ring && h <= 10) || floor || battlement) {
                            rel(dx, h, dz, wall);
                        }
                    }
                }
            }
            rel(0, 1, -3, Material.AIR);
            rel(0, 2, -3, Material.AIR);
            for (int h = 1; h <= 10; h++) {
                relLadder(0, h, 2, BlockFace.NORTH);
            }
            chest(-1, 11, 0, topLoot);
            barrel(-1, 1, 0, bottomLoot);
        }

        private void hut(Material wall, Material roof, String chestLoot, String barrelLoot) {
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    for (int h = 1; h <= 3; h++) {
                        boolean shell = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                        rel(dx, h, dz, shell ? wall : Material.AIR);
                    }
                    rel(dx, 4, dz, roof);
                }
            }
            rel(0, 1, -2, Material.AIR);
            rel(0, 2, -2, Material.AIR);
            chest(1, 1, 1, chestLoot);
            barrel(-1, 1, 1, barrelLoot);
            rel(0, 3, 0, Material.LANTERN);
        }

        private void dungeon() {
            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -3; dz <= 3; dz++) {
                    for (int h = -7; h <= -2; h++) {
                        boolean shell = Math.abs(dx) == 3 || Math.abs(dz) == 3 || h == -7 || h == -2;
                        rel(dx, h, dz, shell ? (random.nextBoolean() ? Material.MOSSY_COBBLESTONE : Material.COBBLESTONE)
                                : Material.AIR);
                    }
                }
            }
            spawner(0, -6, 0, EntityType.SKELETON);
            chest(2, -6, 2, "chests/simple_dungeon");
            chest(-2, -6, 2, "chests/abandoned_mineshaft");
            for (int h = -6; h <= 0; h++) {
                rel(-3, h, -2, Material.MOSSY_COBBLESTONE);
                relLadder(-2, h, -2, BlockFace.EAST);
            }
            for (int[] p : new int[][] {{-3, -3}, {-1, -3}, {-3, -1}, {-1, -1}}) {
                rel(p[0], 1, p[1], Material.MOSSY_COBBLESTONE_WALL);
            }
        }

        private void citadel() {
            for (int dx = -6; dx <= 6; dx++) {
                for (int dz = -6; dz <= 6; dz++) {
                    rel(dx, 0, dz, Material.POLISHED_DEEPSLATE);
                    boolean wall = Math.abs(dx) == 6 || Math.abs(dz) == 6;
                    if (wall) {
                        for (int h = 1; h <= 4; h++) {
                            rel(dx, h, dz, Material.DEEPSLATE_BRICKS);
                        }
                        if (Math.floorMod(dx + dz, 2) == 0) {
                            rel(dx, 5, dz, Material.DEEPSLATE_BRICKS);
                        }
                    }
                }
            }
            for (int dx = -1; dx <= 1; dx++) {
                for (int h = 1; h <= 3; h++) {
                    rel(dx, h, -6, Material.AIR);
                }
            }
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    for (int h = 1; h <= 7; h++) {
                        boolean shell = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                        rel(dx, h, dz, shell ? Material.DEEPSLATE_TILES : Material.AIR);
                    }
                    rel(dx, 8, dz, Material.DEEPSLATE_TILES);
                }
            }
            rel(0, 1, -2, Material.AIR);
            rel(0, 2, -2, Material.AIR);
            for (int sx : new int[] {-2, 2}) {
                for (int sz : new int[] {-2, 2}) {
                    rel(sx, 9, sz, Material.GOLD_BLOCK);
                    rel(sx * 3, 5, sz * 3, Material.LANTERN);
                }
            }
            spawner(0, 1, 0, EntityType.BLAZE);
            chest(-1, 1, 1, "chests/bastion_treasure");
            chest(1, 1, 1, "chests/end_city_treasure");
            chest(1, 1, -1, "chests/woodland_mansion");
        }

        private void ladder() {
            int px = plan.ladderX();
            int pz = plan.ladderZ();
            int r = plan.radius();
            int surface = top[px - plan.x() + r][pz + 1 - plan.z() + r];
            if (surface == Integer.MIN_VALUE) {
                return;
            }
            for (int y = plan.ladderGround() + 1; y <= surface; y++) {
                if (!world.getBlockAt(px, y, pz).getType().isSolid()) {
                    set(px, y, pz, Material.STONE_BRICKS);
                }
                ladderAt(px, y, pz + 1, BlockFace.SOUTH);
            }
        }

        // ---------------------------------------------------------------- helpers

        private void rel(int dx, int dy, int dz, Material material) {
            set(plan.x() + dx, plan.y() + dy, plan.z() + dz, material);
        }

        private void relLadder(int dx, int dy, int dz, BlockFace facing) {
            ladderAt(plan.x() + dx, plan.y() + dy, plan.z() + dz, facing);
        }

        private void ladderAt(int x, int y, int z, BlockFace facing) {
            Directional data = (Directional) Material.LADDER.createBlockData();
            data.setFacing(facing);
            world.getBlockAt(x, y, z).setBlockData(data, false);
            placed++;
        }

        private void chest(int dx, int dy, int dz, String table) {
            container(dx, dy, dz, Material.CHEST, table);
        }

        private void barrel(int dx, int dy, int dz, String table) {
            container(dx, dy, dz, Material.BARREL, table);
        }

        private void container(int dx, int dy, int dz, Material type, String table) {
            rel(dx, dy, dz, type);
            LootTable loot = Bukkit.getLootTable(NamespacedKey.minecraft(table));
            BlockState state = world.getBlockAt(plan.x() + dx, plan.y() + dy, plan.z() + dz).getState();
            if (loot == null || !(state instanceof Lootable lootable)) {
                Bukkit.getLogger().warning("[VoidCore] Missing loot table " + table);
                return;
            }
            lootable.setLootTable(loot, random.nextLong());
            state.update(true, false);
        }

        private void spawner(int dx, int dy, int dz, EntityType type) {
            rel(dx, dy, dz, Material.SPAWNER);
            if (world.getBlockAt(plan.x() + dx, plan.y() + dy, plan.z() + dz).getState() instanceof CreatureSpawner spawner) {
                spawner.setSpawnedType(type);
                spawner.update(true, false);
            }
        }

        private void set(int x, int y, int z, Material material) {
            world.getBlockAt(x, y, z).setType(material, false);
            placed++;
        }
    }
}
