package net.voidsmp.core;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Chest;
import org.bukkit.block.EndGateway;
import org.bukkit.block.data.Directional;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Phantom;
import org.bukkit.entity.PiglinBrute;
import org.bukkit.entity.Player;
import org.bukkit.entity.Ravager;
import org.bukkit.entity.Skeleton;
import org.bukkit.entity.WitherSkeleton;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.loot.LootTable;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/** A far-off floating island with a castle, custom mobs, a boss and treasure, linked by End gateways. */
final class SkyCitadel implements Listener {

    static final int CX = 400;
    static final int CZ = 0;
    static final int GROUND = 110;
    private static final int RADIUS = 36;
    private static final int MOB_CAP = 10;

    /** Gateway on a small pad beside the village bridge, and the island's return gateway. */
    private static final int[] HOME_GATE = {5, 65, -6};
    private static final int[] ISLAND_GATE = {CX - 26, GROUND + 1, CZ + 4};

    enum Kind { STORM_ARCHER, GILDED_BRUTE, SKY_RAVAGER, PHANTOM_DRAKE, SKY_KING }

    private final JavaPlugin plugin;
    private final NamespacedKey mobKey;
    private final File dataFile;
    private boolean built;

    SkyCitadel(JavaPlugin plugin) {
        this.plugin = plugin;
        this.mobKey = new NamespacedKey(plugin, "citadel_mob");
        this.dataFile = new File(plugin.getDataFolder(), "citadel.yml");
        this.built = YamlConfiguration.loadConfiguration(dataFile).getBoolean("built", false);
    }

    void start() {
        Bukkit.getScheduler().runTaskTimer(plugin, this::spawnWave, 200L, 300L);
    }

    String build(World world) {
        if (built) {
            return "The Sky Citadel already exists.";
        }
        Random random = new Random(world.getSeed() ^ 0xC17ADE1L);
        island(world, random);
        castle(world);
        treasure(world, random);
        gateways(world);
        guards(world);
        built = true;
        YamlConfiguration data = new YamlConfiguration();
        data.set("built", true);
        try {
            plugin.getDataFolder().mkdirs();
            data.save(dataFile);
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save citadel state: " + e.getMessage());
        }
        Bukkit.broadcast(Component.text("☁ The SKY CITADEL has risen at " + CX + " " + GROUND + " " + CZ
                + "! Step into the End gateway beside the village bridge to fly there.", NamedTextColor.LIGHT_PURPLE));
        return "Sky Citadel built.";
    }

    // ------------------------------------------------------------------ terrain

    private static void island(World world, Random random) {
        double[] phase = {random.nextDouble() * 6.3, random.nextDouble() * 6.3, random.nextDouble() * 6.3};
        for (int dx = -RADIUS; dx <= RADIUS; dx++) {
            for (int dz = -RADIUS; dz <= RADIUS; dz++) {
                double angle = Math.atan2(dz, dx);
                double edge = RADIUS * (0.86 + 0.08 * Math.sin(3 * angle + phase[0])
                        + 0.06 * Math.sin(5 * angle + phase[1]));
                double t = Math.hypot(dx, dz) / edge;
                if (t > 1.0) {
                    continue;
                }
                int depth = 3 + (int) Math.round(Math.pow(1.0 - t, 0.75) * 30) + random.nextInt(3);
                if (t < 0.7 && random.nextDouble() < 0.05) {
                    depth += 4 + random.nextInt(10);
                }
                for (int y = GROUND - depth; y <= GROUND; y++) {
                    int below = GROUND - y;
                    Material material = below == 0 ? Material.GRASS_BLOCK
                            : below <= 3 ? Material.DIRT
                            : random.nextDouble() < 0.03 ? ore(random)
                            : below > depth - 4 ? Material.DEEPSLATE : Material.STONE;
                    world.getBlockAt(CX + dx, y, CZ + dz).setType(material, false);
                }
                if (t > 0.45 && t < 0.92 && random.nextDouble() < 0.012) {
                    Location at = new Location(world, CX + dx, GROUND + 1, CZ + dz);
                    world.generateTree(at, random, random.nextBoolean() ? org.bukkit.TreeType.DARK_OAK : org.bukkit.TreeType.TREE);
                }
            }
        }
    }

    private static Material ore(Random random) {
        Material[] ores = {Material.IRON_ORE, Material.GOLD_ORE, Material.DIAMOND_ORE, Material.EMERALD_ORE,
                Material.REDSTONE_ORE, Material.LAPIS_ORE, Material.COAL_ORE};
        return ores[random.nextInt(ores.length)];
    }

    // ------------------------------------------------------------------ castle

    private static void castle(World world) {
        int g = GROUND;
        for (int dx = -19; dx <= 19; dx++) {
            for (int dz = -19; dz <= 19; dz++) {
                for (int h = 1; h <= 22; h++) {
                    set(world, dx, g + h, dz, Material.AIR);
                }
            }
        }
        for (int dx = -15; dx <= 15; dx++) {
            for (int dz = -15; dz <= 15; dz++) {
                set(world, dx, g, dz, Math.floorMod(dx + dz, 2) == 0 ? Material.POLISHED_BLACKSTONE_BRICKS : Material.DEEPSLATE_TILES);
                boolean wall = Math.abs(dx) == 15 || Math.abs(dz) == 15;
                if (wall) {
                    for (int h = 1; h <= 7; h++) {
                        set(world, dx, g + h, dz, Material.DEEPSLATE_BRICKS);
                    }
                    if (Math.floorMod(dx + dz, 2) == 0) {
                        set(world, dx, g + 8, dz, Material.DEEPSLATE_BRICKS);
                    }
                }
            }
        }
        for (int dz = -1; dz <= 1; dz++) {
            for (int h = 1; h <= 4; h++) {
                set(world, -15, g + h, dz, Material.AIR);
            }
        }
        set(world, -16, g + 5, -2, Material.LANTERN);
        set(world, -16, g + 5, 2, Material.LANTERN);

        for (int sx : new int[] {-15, 15}) {
            for (int sz : new int[] {-15, 15}) {
                tower(world, sx, sz);
            }
        }
        keep(world);
    }

    private static void tower(World world, int tx, int tz) {
        int g = GROUND;
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                double d = Math.hypot(dx, dz);
                if (d >= 4.5) {
                    continue;
                }
                set(world, tx + dx, g, tz + dz, Material.DEEPSLATE_TILES);
                for (int h = 1; h <= 14; h++) {
                    set(world, tx + dx, g + h, tz + dz, d >= 3.5 ? Material.DEEPSLATE_TILES : Material.AIR);
                }
                set(world, tx + dx, g + 14, tz + dz, Material.POLISHED_BLACKSTONE);
                if (d >= 3.5 && Math.floorMod(dx + dz, 2) == 0) {
                    set(world, tx + dx, g + 15, tz + dz, Material.POLISHED_BLACKSTONE_BRICK_WALL);
                }
            }
        }
        int inward = tx > 0 ? -1 : 1;
        for (int h = 1; h <= 2; h++) {
            set(world, tx + inward * 4, g + h, tz, Material.AIR);
            set(world, tx + inward * 3, g + h, tz, Material.AIR);
        }
        for (int h = 1; h <= 14; h++) {
            set(world, tx - inward * 3, g + h, tz, Material.DEEPSLATE_TILES);
            ladder(world, tx - inward * 2, g + h, tz, inward > 0 ? BlockFace.EAST : BlockFace.WEST);
        }
        set(world, tx, g + 16, tz, Material.SOUL_LANTERN);
    }

    private static void keep(World world) {
        int g = GROUND;
        for (int dx = -6; dx <= 6; dx++) {
            for (int dz = -6; dz <= 6; dz++) {
                boolean wall = Math.abs(dx) == 6 || Math.abs(dz) == 6;
                for (int h = 1; h <= 19; h++) {
                    Material material = wall ? (h % 6 == 0 ? Material.GILDED_BLACKSTONE : Material.POLISHED_BLACKSTONE_BRICKS)
                            : (h == 7 || h == 13 || h == 19) ? Material.POLISHED_BLACKSTONE : Material.AIR;
                    set(world, dx, g + h, dz, material);
                }
                if (wall && Math.floorMod(dx + dz, 2) == 0) {
                    set(world, dx, g + 20, dz, Material.POLISHED_BLACKSTONE_BRICK_WALL);
                }
            }
        }
        for (int h = 1; h <= 2; h++) {
            set(world, -6, g + h, 0, Material.AIR);
        }
        for (int h = 1; h <= 19; h++) {
            ladder(world, 5, g + h, -5, BlockFace.WEST);
        }
        for (int[] window : new int[][] {{0, -6}, {0, 6}, {6, 0}}) {
            for (int h : new int[] {10, 16}) {
                set(world, window[0], g + h, window[1], Material.IRON_BARS);
            }
        }
        for (int sx : new int[] {-5, 5}) {
            for (int sz : new int[] {-5, 5}) {
                set(world, sx, g + 21, sz, Material.GOLD_BLOCK);
            }
        }
        set(world, 0, g + 20, 0, Material.SEA_LANTERN);
        set(world, 0, g + 6, 0, Material.LANTERN);
        set(world, 0, g + 12, 0, Material.LANTERN);
        set(world, 0, g + 18, 0, Material.LANTERN);
        for (int dx = -1; dx <= 1; dx++) {
            set(world, dx, g + 1, 4, Material.RED_CARPET);
        }
        set(world, 0, g + 1, 5, Material.GOLD_BLOCK);
    }

    private static void treasure(World world, Random random) {
        int y = GROUND + 14;
        crownChest(world.getBlockAt(CX, y, CZ + 4));
        lootChest(world.getBlockAt(CX - 3, y, CZ + 4), "chests/bastion_treasure", random);
        lootChest(world.getBlockAt(CX + 3, y, CZ + 4), "chests/end_city_treasure", random);
        lootChest(world.getBlockAt(CX - 3, y, CZ - 3), "chests/ancient_city", random);
        lootChest(world.getBlockAt(CX + 3, y - 13, CZ - 4), "chests/simple_dungeon", random);
    }

    private static void crownChest(Block block) {
        block.setType(Material.CHEST, false);
        if (block.getState() instanceof Chest chest) {
            chest.customName(Component.text("Crown Treasure", NamedTextColor.GOLD));
            chest.update(true, false);
            chest.getBlockInventory().addItem(
                    new ItemStack(Material.NETHERITE_INGOT, 4),
                    new ItemStack(Material.ENCHANTED_GOLDEN_APPLE, 3),
                    new ItemStack(Material.TOTEM_OF_UNDYING, 2),
                    new ItemStack(Material.ELYTRA),
                    new ItemStack(Material.DIAMOND_BLOCK, 8),
                    new ItemStack(Material.EMERALD_BLOCK, 6),
                    new ItemStack(Material.FIREWORK_ROCKET, 64),
                    book(Enchantment.MENDING),
                    book(Enchantment.MENDING),
                    new ItemStack(Material.NETHERITE_UPGRADE_SMITHING_TEMPLATE, 2));
        }
    }

    private static void lootChest(Block block, String table, Random random) {
        block.setType(Material.CHEST, false);
        LootTable loot = Bukkit.getLootTable(NamespacedKey.minecraft(table));
        if (loot != null && block.getState() instanceof Chest chest) {
            chest.setLootTable(loot, random.nextLong());
            chest.update(true, false);
        }
    }

    private static ItemStack book(Enchantment enchantment) {
        ItemStack book = new ItemStack(Material.ENCHANTED_BOOK);
        book.editMeta(EnchantmentStorageMeta.class, meta -> meta.addStoredEnchant(enchantment, enchantment.getMaxLevel(), true));
        return book;
    }

    private static void gateways(World world) {
        for (int x = HOME_GATE[0] - 2; x <= HOME_GATE[0] + 1; x++) {
            for (int z = HOME_GATE[2] - 1; z <= HOME_GATE[2] + 1; z++) {
                world.getBlockAt(x, HOME_GATE[1] - 1, z).setType(Material.OBSIDIAN, false);
            }
        }
        Location islandArrival = new Location(world, CX - 24.5, GROUND + 1, CZ + 0.5, -90f, 0f);
        Location homeArrival = new Location(world, 0.5, 65, -8.5, 180f, 0f);
        gateway(world.getBlockAt(HOME_GATE[0], HOME_GATE[1], HOME_GATE[2]), islandArrival);
        gateway(world.getBlockAt(ISLAND_GATE[0], ISLAND_GATE[1], ISLAND_GATE[2]), homeArrival);
        world.getBlockAt(ISLAND_GATE[0], ISLAND_GATE[1] - 1, ISLAND_GATE[2]).setType(Material.OBSIDIAN, false);
    }

    private static void gateway(Block block, Location exit) {
        block.setType(Material.END_GATEWAY, false);
        if (block.getState() instanceof EndGateway gateway) {
            gateway.setExitLocation(exit);
            gateway.setExactTeleport(true);
            gateway.update(true, false);
        }
    }

    // ------------------------------------------------------------------ mobs

    private void guards(World world) {
        for (int sx : new int[] {-15, 15}) {
            for (int sz : new int[] {-15, 15}) {
                spawn(new Location(world, CX + sx + 0.5, GROUND + 15, CZ + sz + 0.5), Kind.STORM_ARCHER, true);
            }
        }
        spawn(new Location(world, CX - 18.5, GROUND + 1, CZ - 2.5), Kind.GILDED_BRUTE, true);
        spawn(new Location(world, CX - 18.5, GROUND + 1, CZ + 3.5), Kind.GILDED_BRUTE, true);
        spawn(new Location(world, CX + 0.5, GROUND + 1, CZ + 0.5), Kind.SKY_KING, true);
    }

    private void spawnWave() {
        if (!built) {
            return;
        }
        World world = Bukkit.getWorlds().getFirst();
        Location center = new Location(world, CX, GROUND, CZ);
        List<Player> visitors = world.getPlayers().stream()
                .filter(player -> player.getLocation().distanceSquared(center) < 80 * 80)
                .toList();
        if (visitors.isEmpty()) {
            return;
        }
        long alive = world.getNearbyEntities(center, 90, 60, 90).stream()
                .filter(entity -> entity.getPersistentDataContainer().has(mobKey, PersistentDataType.STRING))
                .count();
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int i = 0; i < 2 && alive < MOB_CAP; i++, alive++) {
            double angle = random.nextDouble(Math.PI * 2);
            double distance = random.nextDouble(21, 30);
            int x = CX + (int) Math.round(Math.cos(angle) * distance);
            int z = CZ + (int) Math.round(Math.sin(angle) * distance);
            int y = world.getHighestBlockYAt(x, z);
            if (y < GROUND - 3) {
                continue;
            }
            Kind kind = switch (random.nextInt(4)) {
                case 0 -> Kind.STORM_ARCHER;
                case 1 -> Kind.GILDED_BRUTE;
                case 2 -> Kind.SKY_RAVAGER;
                default -> Kind.PHANTOM_DRAKE;
            };
            Location at = new Location(world, x + 0.5, y + (kind == Kind.PHANTOM_DRAKE ? 12 : 1), z + 0.5);
            spawn(at, kind, false);
        }
    }

    private void spawn(Location at, Kind kind, boolean persistent) {
        World world = at.getWorld();
        LivingEntity mob = switch (kind) {
            case STORM_ARCHER -> world.spawn(at, Skeleton.class, skeleton -> {
                equip(skeleton, enchanted(Material.BOW, Enchantment.POWER, 4, Enchantment.PUNCH, 2), Material.CHAINMAIL_HELMET);
                finish(skeleton, "Storm Archer", NamedTextColor.AQUA, 40, 6);
            });
            case GILDED_BRUTE -> world.spawn(at, PiglinBrute.class, brute -> {
                brute.setImmuneToZombification(true);
                equip(brute, enchanted(Material.GOLDEN_AXE, Enchantment.SHARPNESS, 3, null, 0), Material.GOLDEN_HELMET);
                finish(brute, "Gilded Brute", NamedTextColor.GOLD, 80, 12);
            });
            case SKY_RAVAGER -> world.spawn(at, Ravager.class, ravager -> finish(ravager, "Sky Ravager", NamedTextColor.DARK_RED, 140, 14));
            case PHANTOM_DRAKE -> world.spawn(at, Phantom.class, phantom -> {
                phantom.setSize(6);
                phantom.setShouldBurnInDay(false);
                finish(phantom, "Phantom Drake", NamedTextColor.DARK_AQUA, 60, 9);
            });
            case SKY_KING -> world.spawn(at, WitherSkeleton.class, king -> {
                EntityEquipment equipment = king.getEquipment();
                equipment.setItemInMainHand(enchanted(Material.NETHERITE_SWORD, Enchantment.SHARPNESS, 5, Enchantment.FIRE_ASPECT, 2));
                equipment.setHelmet(new ItemStack(Material.NETHERITE_HELMET));
                equipment.setChestplate(new ItemStack(Material.NETHERITE_CHESTPLATE));
                equipment.setLeggings(new ItemStack(Material.NETHERITE_LEGGINGS));
                equipment.setBoots(new ItemStack(Material.NETHERITE_BOOTS));
                equipment.setItemInMainHandDropChance(0f);
                equipment.setHelmetDropChance(0f);
                equipment.setChestplateDropChance(0f);
                equipment.setLeggingsDropChance(0f);
                equipment.setBootsDropChance(0f);
                king.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, PotionEffect.INFINITE_DURATION, 0, false, false));
                king.setGlowing(true);
                finish(king, "☠ SKY KING ☠", NamedTextColor.LIGHT_PURPLE, 350, 16);
            });
        };
        mob.getPersistentDataContainer().set(mobKey, PersistentDataType.STRING, kind.name());
        mob.setPersistent(persistent);
    }

    private static void equip(LivingEntity mob, ItemStack weapon, Material helmet) {
        EntityEquipment equipment = mob.getEquipment();
        if (equipment != null) {
            equipment.setItemInMainHand(weapon);
            equipment.setHelmet(new ItemStack(helmet));
            equipment.setItemInMainHandDropChance(0f);
            equipment.setHelmetDropChance(0f);
        }
    }

    private static void finish(LivingEntity mob, String name, TextColor color, double health, double damage) {
        setBase(mob, Attribute.MAX_HEALTH, health);
        setBase(mob, Attribute.ATTACK_DAMAGE, damage);
        mob.setHealth(health);
        mob.customName(Component.text(name, color));
        mob.setCustomNameVisible(true);
    }

    private static void setBase(LivingEntity mob, Attribute attribute, double value) {
        AttributeInstance instance = mob.getAttribute(attribute);
        if (instance != null) {
            instance.setBaseValue(value);
        }
    }

    private static ItemStack enchanted(Material type, Enchantment a, int la, Enchantment b, int lb) {
        ItemStack item = new ItemStack(type);
        item.addUnsafeEnchantment(a, la);
        if (b != null) {
            item.addUnsafeEnchantment(b, lb);
        }
        return item;
    }

    @EventHandler
    public void onDeath(EntityDeathEvent event) {
        String tag = event.getEntity().getPersistentDataContainer().get(mobKey, PersistentDataType.STRING);
        if (tag == null) {
            return;
        }
        ThreadLocalRandom random = ThreadLocalRandom.current();
        List<ItemStack> drops = event.getDrops();
        if (tag.equals(Kind.SKY_KING.name())) {
            drops.add(new ItemStack(Material.NETHERITE_INGOT, 3));
            drops.add(new ItemStack(Material.ENCHANTED_GOLDEN_APPLE, 2));
            drops.add(new ItemStack(Material.TOTEM_OF_UNDYING));
            drops.add(new ItemStack(Material.EMERALD, 24));
            drops.add(new ItemStack(Material.NETHER_STAR));
            event.setDroppedExp(500);
            Bukkit.broadcast(Component.text("☠ The SKY KING has been slain!", NamedTextColor.GOLD));
            return;
        }
        drops.add(new ItemStack(Material.EMERALD, 1 + random.nextInt(3)));
        if (random.nextDouble() < 0.15) {
            drops.add(new ItemStack(Material.DIAMOND));
        }
        event.setDroppedExp(event.getDroppedExp() + 15);
    }

    // ------------------------------------------------------------------ helpers

    private static void set(World world, int dx, int y, int dz, Material material) {
        world.getBlockAt(CX + dx, y, CZ + dz).setType(material, false);
    }

    private static void ladder(World world, int dx, int y, int dz, BlockFace facing) {
        Directional data = (Directional) Material.LADDER.createBlockData();
        data.setFacing(facing);
        world.getBlockAt(CX + dx, y, CZ + dz).setBlockData(data, false);
    }
}
