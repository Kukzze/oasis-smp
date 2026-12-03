package net.voidsmp.oasis;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.Chest;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Custom 9-phase OneBlock system at (0, 64, 0) in world 'oneblock'.
 */
public final class OneBlockManager implements Listener {

    public static final String WORLD_NAME = "oneblock";
    public static final int X = 0;
    public static final int Y = 64;
    public static final int Z = 0;

    record Phase(String name, int length, NamedTextColor color, BossBar.Color barColor,
                 List<Material> blocks, List<EntityType> mobs) { }

    private static final List<Phase> PHASES = List.of(
            new Phase("Plains", 300, NamedTextColor.GREEN, BossBar.Color.GREEN,
                    pool(Material.GRASS_BLOCK, 20, Material.DIRT, 12, Material.OAK_LOG, 14, Material.BIRCH_LOG, 6,
                            Material.OAK_LEAVES, 6, Material.STONE, 8, Material.COBBLESTONE, 6, Material.COAL_ORE, 4,
                            Material.IRON_ORE, 2, Material.GRAVEL, 3, Material.SAND, 3),
                    List.of(EntityType.COW, EntityType.SHEEP, EntityType.PIG, EntityType.CHICKEN)),
            new Phase("Underground", 400, NamedTextColor.GRAY, BossBar.Color.WHITE,
                    pool(Material.STONE, 20, Material.DEEPSLATE, 8, Material.ANDESITE, 6, Material.DIORITE, 6,
                            Material.COAL_ORE, 8, Material.IRON_ORE, 8, Material.COPPER_ORE, 6, Material.GOLD_ORE, 4,
                            Material.REDSTONE_ORE, 4, Material.LAPIS_ORE, 3, Material.DIAMOND_ORE, 1),
                    List.of(EntityType.ZOMBIE, EntityType.SKELETON, EntityType.SPIDER, EntityType.CREEPER)),
            new Phase("Frozen Peaks", 400, NamedTextColor.AQUA, BossBar.Color.BLUE,
                    pool(Material.SNOW_BLOCK, 16, Material.ICE, 8, Material.PACKED_ICE, 10, Material.BLUE_ICE, 2,
                            Material.SPRUCE_LOG, 12, Material.SPRUCE_LEAVES, 5, Material.STONE, 6, Material.IRON_ORE, 4),
                    List.of(EntityType.POLAR_BEAR, EntityType.STRAY, EntityType.FOX)),
            new Phase("Ocean", 400, NamedTextColor.DARK_AQUA, BossBar.Color.BLUE,
                    pool(Material.SAND, 16, Material.SANDSTONE, 8, Material.GRAVEL, 6, Material.CLAY, 8,
                            Material.PRISMARINE, 8, Material.SEA_LANTERN, 3, Material.DRIED_KELP_BLOCK, 4),
                    List.of(EntityType.DROWNED, EntityType.TURTLE)),
            new Phase("Jungle", 400, NamedTextColor.DARK_GREEN, BossBar.Color.GREEN,
                    pool(Material.JUNGLE_LOG, 14, Material.JUNGLE_LEAVES, 6, Material.MOSSY_COBBLESTONE, 8,
                            Material.MOSS_BLOCK, 6, Material.BAMBOO_BLOCK, 5, Material.MELON, 4, Material.GOLD_ORE, 2),
                    List.of(EntityType.OCELOT, EntityType.PARROT, EntityType.PANDA)),
            new Phase("Desert", 400, NamedTextColor.GOLD, BossBar.Color.YELLOW,
                    pool(Material.SAND, 14, Material.RED_SAND, 8, Material.SANDSTONE, 8, Material.TERRACOTTA, 5,
                            Material.GOLD_ORE, 5),
                    List.of(EntityType.HUSK, EntityType.RABBIT, EntityType.CAMEL)),
            new Phase("Nether", 500, NamedTextColor.RED, BossBar.Color.RED,
                    pool(Material.NETHERRACK, 20, Material.SOUL_SAND, 6, Material.BASALT, 5, Material.BLACKSTONE, 6,
                            Material.NETHER_QUARTZ_ORE, 8, Material.NETHER_GOLD_ORE, 6, Material.GLOWSTONE, 4, Material.OBSIDIAN, 3),
                    List.of(EntityType.BLAZE, EntityType.MAGMA_CUBE, EntityType.ZOMBIFIED_PIGLIN)),
            new Phase("Deep Dark", 500, NamedTextColor.DARK_BLUE, BossBar.Color.BLUE,
                    pool(Material.DEEPSLATE, 18, Material.SCULK, 10, Material.TUFF, 6, Material.AMETHYST_BLOCK, 4,
                            Material.DEEPSLATE_DIAMOND_ORE, 3, Material.DEEPSLATE_GOLD_ORE, 4),
                    List.of(EntityType.SKELETON, EntityType.ENDERMAN, EntityType.CREEPER)),
            new Phase("The End", 600, NamedTextColor.LIGHT_PURPLE, BossBar.Color.PURPLE,
                    pool(Material.END_STONE, 22, Material.PURPUR_BLOCK, 8, Material.PURPUR_PILLAR, 4, Material.OBSIDIAN, 6),
                    List.of(EntityType.ENDERMAN, EntityType.SHULKER))
    );

    private static final int CYCLE_LENGTH = PHASES.stream().mapToInt(Phase::length).sum();

    private final JavaPlugin plugin;
    private final File dataFile;
    private final BossBar bar = BossBar.bossBar(Component.empty(), 0f, BossBar.Color.GREEN, BossBar.Overlay.PROGRESS);

    private long count;
    private int lastPhase = -1;

    public OneBlockManager(JavaPlugin plugin) {
        this.plugin = plugin;
        this.dataFile = new File(plugin.getDataFolder(), "oneblock.yml");
    }

    public void enable() {
        YamlConfiguration data = YamlConfiguration.loadConfiguration(dataFile);
        count = data.getLong("count", 0L);
        lastPhase = phaseIndex(count);

        World world = Bukkit.getWorld(WORLD_NAME);
        if (world != null) {
            world.getBlockAt(X, Y - 1, Z).setType(Material.BEDROCK, false);
            if (world.getBlockAt(X, Y, Z).getType().isAir()) {
                world.getBlockAt(X, Y, Z).setType(Material.GRASS_BLOCK, false);
            }
        }

        Bukkit.getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, this::updateBossBar, 20L, 20L);
    }

    public void save() {
        YamlConfiguration data = new YamlConfiguration();
        data.set("count", count);
        try {
            data.save(dataFile);
        } catch (Exception ignored) { }
    }

    private static List<Material> pool(Object... items) {
        List<Material> list = new ArrayList<>();
        for (int i = 0; i < items.length; i += 2) {
            Material mat = (Material) items[i];
            int weight = (int) items[i + 1];
            for (int w = 0; w < weight; w++) list.add(mat);
        }
        return list;
    }

    private int phaseIndex(long count) {
        long inCycle = count % CYCLE_LENGTH;
        long soFar = 0;
        for (int i = 0; i < PHASES.size(); i++) {
            soFar += PHASES.get(i).length();
            if (inCycle < soFar) return i;
        }
        return 0;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        if (!block.getWorld().getName().equalsIgnoreCase(WORLD_NAME)) return;
        if (block.getX() != X || block.getY() != Y || block.getZ() != Z) return;

        count++;
        save();

        Player player = event.getPlayer();
        World world = block.getWorld();
        int currentPhase = phaseIndex(count);

        if (currentPhase != lastPhase) {
            lastPhase = currentPhase;
            Phase p = PHASES.get(currentPhase);
            for (Player pl : world.getPlayers()) {
                pl.showTitle(Title.title(
                        Component.text("NEW PHASE!", NamedTextColor.GOLD, TextDecoration.BOLD),
                        Component.text(p.name(), p.color())
                ));
                pl.playSound(pl.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
            }
        }

        Phase phase = PHASES.get(currentPhase);
        ThreadLocalRandom rnd = ThreadLocalRandom.current();

        // 3% chance for chest, 4% chance for mob, else random block
        double roll = rnd.nextDouble();

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            world.getBlockAt(X, Y - 1, Z).setType(Material.BEDROCK, false);

            if (roll < 0.03) {
                // Spawn bonus chest
                block.setType(Material.CHEST, false);
                if (block.getState() instanceof Chest chest) {
                    fillChest(chest.getBlockInventory(), currentPhase);
                }
                world.spawnParticle(Particle.HAPPY_VILLAGER, X + 0.5, Y + 1.2, Z + 0.5, 10, 0.2, 0.2, 0.2, 0);
            } else if (roll < 0.07 && !phase.mobs().isEmpty()) {
                // Spawn phase mob
                Material nextMat = phase.blocks().get(rnd.nextInt(phase.blocks().size()));
                block.setType(nextMat, false);
                EntityType mobType = phase.mobs().get(rnd.nextInt(phase.mobs().size()));
                world.spawnEntity(new Location(world, X + 0.5, Y + 1.1, Z + 0.5), mobType);
                world.spawnParticle(Particle.POOF, X + 0.5, Y + 1.2, Z + 0.5, 15, 0.3, 0.3, 0.3, 0.05);
            } else {
                Material nextMat = phase.blocks().get(rnd.nextInt(phase.blocks().size()));
                block.setType(nextMat, false);
            }
        }, 1L);
    }

    private void fillChest(org.bukkit.inventory.Inventory inv, int phaseIdx) {
        inv.addItem(new ItemStack(Material.BREAD, 4));
        switch (phaseIdx) {
            case 0 -> {
                inv.addItem(new ItemStack(Material.IRON_INGOT, 2));
                inv.addItem(new ItemStack(Material.OAK_SAPLING, 2));
            }
            case 1 -> {
                inv.addItem(new ItemStack(Material.IRON_INGOT, 4));
                inv.addItem(new ItemStack(Material.GOLD_INGOT, 2));
            }
            case 2 -> {
                inv.addItem(new ItemStack(Material.LAPIS_LAZULI, 4));
                inv.addItem(new ItemStack(Material.ICE, 2));
            }
            case 3 -> {
                inv.addItem(new ItemStack(Material.PRISMARINE_SHARD, 4));
                inv.addItem(new ItemStack(Material.GOLD_INGOT, 3));
            }
            case 4 -> {
                inv.addItem(new ItemStack(Material.EMERALD, 2));
                inv.addItem(new ItemStack(Material.BAMBOO, 4));
            }
            case 5 -> {
                inv.addItem(new ItemStack(Material.GOLDEN_APPLE, 1));
                inv.addItem(new ItemStack(Material.TNT, 1));
            }
            case 6 -> {
                inv.addItem(new ItemStack(Material.NETHER_WART, 3));
                inv.addItem(new ItemStack(Material.BLAZE_ROD, 1));
            }
            case 7 -> {
                inv.addItem(new ItemStack(Material.DIAMOND, 2));
                inv.addItem(new ItemStack(Material.ECHO_SHARD, 1));
            }
            case 8 -> {
                inv.addItem(new ItemStack(Material.DIAMOND, 3));
                inv.addItem(new ItemStack(Material.ENDER_PEARL, 2));
            }
        }
    }

    private void updateBossBar() {
        World world = Bukkit.getWorld(WORLD_NAME);
        if (world == null) return;

        int currentPhase = phaseIndex(count);
        Phase phase = PHASES.get(currentPhase);

        long inCycle = count % CYCLE_LENGTH;
        long soFar = 0;
        for (int i = 0; i < currentPhase; i++) soFar += PHASES.get(i).length();
        long phaseProgress = inCycle - soFar;
        float progress = Math.min(1.0f, Math.max(0.0f, (float) phaseProgress / phase.length()));

        bar.name(Component.text("Phase " + (currentPhase + 1) + ": " + phase.name() + " (" + phaseProgress + "/" + phase.length() + ")", phase.color(), TextDecoration.BOLD));
        bar.color(phase.barColor());
        bar.progress(progress);

        for (Player p : world.getPlayers()) {
            p.showBossBar(bar);
        }
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!p.getWorld().getName().equalsIgnoreCase(WORLD_NAME)) {
                p.hideBossBar(bar);
            }
        }
    }
}
