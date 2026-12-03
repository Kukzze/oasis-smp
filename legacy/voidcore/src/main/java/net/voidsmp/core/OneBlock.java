package net.voidsmp.core;

import java.io.File;
import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.Statistic;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.Chest;
import org.bukkit.block.Container;
import org.bukkit.block.data.type.EndPortalFrame;
import org.bukkit.block.data.type.Leaves;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.LeavesDecayEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.loot.LootContext;
import org.bukkit.loot.LootTable;
import org.bukkit.loot.Lootable;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;

/** A shared OneBlock at the world origin that cycles through themed phases. */
final class OneBlock implements Listener {

    static final int X = 0;
    static final int Y = 64;
    static final int Z = 0;

    private static final int STARTER_CHEST_AT = 3;
    private static final double CHEST_CHANCE = 0.025;
    private static final double RARE_CHANCE = 0.01;
    private static final double MOB_CHANCE = 0.05;
    private static final int MOB_CAP = 4;

    record Phase(String name, int length, NamedTextColor color, BossBar.Color barColor,
                 List<Material> blocks, List<Material> rare, List<EntityType> mobs, List<String> chests) { }

    private static final List<Phase> PHASES = List.of(
            new Phase("Plains", 300, NamedTextColor.GREEN, BossBar.Color.GREEN,
                    pool(Material.GRASS_BLOCK, 20, Material.DIRT, 12, Material.OAK_LOG, 14, Material.BIRCH_LOG, 6,
                            Material.OAK_LEAVES, 6, Material.STONE, 8, Material.COBBLESTONE, 6, Material.COAL_ORE, 4,
                            Material.IRON_ORE, 2, Material.GRAVEL, 3, Material.SAND, 3, Material.PUMPKIN, 2,
                            Material.MELON, 2, Material.HAY_BLOCK, 2, Material.CLAY, 2),
                    List.of(Material.IRON_BLOCK, Material.MOSS_BLOCK),
                    List.of(EntityType.COW, EntityType.SHEEP, EntityType.PIG, EntityType.CHICKEN),
                    List.of("chests/village/village_plains_house", "chests/simple_dungeon")),
            new Phase("Underground", 400, NamedTextColor.GRAY, BossBar.Color.WHITE,
                    pool(Material.STONE, 20, Material.DEEPSLATE, 8, Material.ANDESITE, 6, Material.DIORITE, 6,
                            Material.GRANITE, 6, Material.TUFF, 5, Material.COAL_ORE, 8, Material.IRON_ORE, 8,
                            Material.COPPER_ORE, 6, Material.GOLD_ORE, 4, Material.REDSTONE_ORE, 4, Material.LAPIS_ORE, 3,
                            Material.DIAMOND_ORE, 1, Material.GRAVEL, 4, Material.COBBLESTONE, 6),
                    List.of(Material.DIAMOND_ORE, Material.EMERALD_ORE, Material.GOLD_BLOCK),
                    List.of(EntityType.ZOMBIE, EntityType.SKELETON, EntityType.SPIDER, EntityType.CREEPER),
                    List.of("chests/abandoned_mineshaft", "chests/simple_dungeon")),
            new Phase("Frozen Peaks", 400, NamedTextColor.AQUA, BossBar.Color.BLUE,
                    pool(Material.SNOW_BLOCK, 16, Material.ICE, 8, Material.PACKED_ICE, 10, Material.BLUE_ICE, 2,
                            Material.SPRUCE_LOG, 12, Material.SPRUCE_LEAVES, 5, Material.STONE, 6, Material.COAL_ORE, 4,
                            Material.IRON_ORE, 4, Material.DIRT, 4),
                    List.of(Material.DIAMOND_ORE, Material.LAPIS_BLOCK),
                    List.of(EntityType.POLAR_BEAR, EntityType.STRAY, EntityType.FOX, EntityType.GOAT),
                    List.of("chests/igloo_chest", "chests/village/village_snowy_house")),
            new Phase("Ocean", 400, NamedTextColor.DARK_AQUA, BossBar.Color.BLUE,
                    pool(Material.SAND, 16, Material.SANDSTONE, 8, Material.GRAVEL, 6, Material.CLAY, 8,
                            Material.PRISMARINE, 8, Material.PRISMARINE_BRICKS, 5, Material.DARK_PRISMARINE, 3,
                            Material.SEA_LANTERN, 3, Material.DRIED_KELP_BLOCK, 4, Material.WET_SPONGE, 1),
                    List.of(Material.SEA_LANTERN, Material.GOLD_BLOCK),
                    List.of(EntityType.DROWNED, EntityType.TURTLE, EntityType.FROG),
                    List.of("chests/shipwreck_treasure", "chests/shipwreck_supply", "chests/buried_treasure",
                            "chests/underwater_ruin_big")),
            new Phase("Jungle", 400, NamedTextColor.DARK_GREEN, BossBar.Color.GREEN,
                    pool(Material.JUNGLE_LOG, 14, Material.JUNGLE_LEAVES, 6, Material.MOSSY_COBBLESTONE, 8,
                            Material.MOSS_BLOCK, 6, Material.MUD, 5, Material.BAMBOO_BLOCK, 5, Material.MELON, 4,
                            Material.GRASS_BLOCK, 8, Material.PODZOL, 4, Material.GOLD_ORE, 2, Material.EMERALD_ORE, 1),
                    List.of(Material.EMERALD_ORE, Material.DIAMOND_ORE),
                    List.of(EntityType.OCELOT, EntityType.PARROT, EntityType.PANDA, EntityType.CHICKEN),
                    List.of("chests/jungle_temple")),
            new Phase("Desert", 400, NamedTextColor.GOLD, BossBar.Color.YELLOW,
                    pool(Material.SAND, 14, Material.RED_SAND, 8, Material.SANDSTONE, 8, Material.RED_SANDSTONE, 6,
                            Material.TERRACOTTA, 5, Material.ORANGE_TERRACOTTA, 4, Material.RED_TERRACOTTA, 4,
                            Material.YELLOW_TERRACOTTA, 3, Material.WHITE_TERRACOTTA, 3, Material.GOLD_ORE, 5),
                    List.of(Material.GOLD_BLOCK, Material.EMERALD_ORE),
                    List.of(EntityType.HUSK, EntityType.RABBIT, EntityType.CAMEL, EntityType.ARMADILLO),
                    List.of("chests/desert_pyramid")),
            new Phase("Nether", 500, NamedTextColor.RED, BossBar.Color.RED,
                    pool(Material.NETHERRACK, 20, Material.SOUL_SAND, 6, Material.SOUL_SOIL, 5, Material.BASALT, 5,
                            Material.BLACKSTONE, 6, Material.NETHER_QUARTZ_ORE, 8, Material.NETHER_GOLD_ORE, 6,
                            Material.GLOWSTONE, 4, Material.MAGMA_BLOCK, 3, Material.CRIMSON_STEM, 4,
                            Material.WARPED_STEM, 4, Material.NETHER_WART_BLOCK, 3, Material.OBSIDIAN, 3,
                            Material.GILDED_BLACKSTONE, 1),
                    List.of(Material.ANCIENT_DEBRIS, Material.CRYING_OBSIDIAN),
                    List.of(EntityType.BLAZE, EntityType.MAGMA_CUBE, EntityType.ZOMBIFIED_PIGLIN, EntityType.WITHER_SKELETON),
                    List.of("chests/nether_bridge", "chests/bastion_other", "chests/bastion_bridge")),
            new Phase("Deep Dark", 500, NamedTextColor.DARK_BLUE, BossBar.Color.BLUE,
                    pool(Material.DEEPSLATE, 18, Material.COBBLED_DEEPSLATE, 10, Material.SCULK, 10, Material.TUFF, 6,
                            Material.CALCITE, 4, Material.AMETHYST_BLOCK, 4, Material.DEEPSLATE_DIAMOND_ORE, 3,
                            Material.DEEPSLATE_GOLD_ORE, 4, Material.DEEPSLATE_REDSTONE_ORE, 4,
                            Material.DEEPSLATE_EMERALD_ORE, 1, Material.SCULK_CATALYST, 1, Material.DEEPSLATE_BRICKS, 4),
                    List.of(Material.DIAMOND_BLOCK, Material.DEEPSLATE_EMERALD_ORE),
                    List.of(EntityType.SKELETON, EntityType.ENDERMAN, EntityType.CREEPER, EntityType.ZOMBIE),
                    List.of("chests/ancient_city", "chests/ancient_city_ice_box")),
            new Phase("The End", 600, NamedTextColor.LIGHT_PURPLE, BossBar.Color.PURPLE,
                    pool(Material.END_STONE, 22, Material.END_STONE_BRICKS, 8, Material.PURPUR_BLOCK, 8,
                            Material.PURPUR_PILLAR, 4, Material.OBSIDIAN, 6, Material.CRYING_OBSIDIAN, 2),
                    List.of(Material.DIAMOND_BLOCK, Material.EMERALD_BLOCK),
                    List.of(EntityType.ENDERMAN, EntityType.ENDERMITE, EntityType.SHULKER),
                    List.of("chests/end_city_treasure")));

    private static final int CYCLE_LENGTH = PHASES.stream().mapToInt(Phase::length).sum();

    private final JavaPlugin plugin;
    private final File dataFile;
    private final BossBar bar = BossBar.bossBar(Component.empty(), 0f, BossBar.Color.GREEN, BossBar.Overlay.PROGRESS);

    private static final int VILLAGE_AT = 400;

    private final GodVillage village;

    private long count;
    private boolean portalBuilt;
    private boolean villageBuilt;
    private long fastMineUntil;
    private long luckyUntil;
    private int lastPhase = -1;

    OneBlock(JavaPlugin plugin, GodVillage village) {
        this.plugin = plugin;
        this.village = village;
        this.dataFile = new File(plugin.getDataFolder(), "oneblock.yml");
    }

    static Location spawn(World world) {
        return new Location(world, X + 0.5, Y + 1, Z + 0.5);
    }

    void start() {
        YamlConfiguration data = YamlConfiguration.loadConfiguration(dataFile);
        count = data.getLong("count", 0L);
        portalBuilt = data.getBoolean("portal-built", false);
        villageBuilt = data.getBoolean("village-built", false);
        lastPhase = phaseIndex(count);

        World world = world();
        world.setSpawnLocation(spawn(world));
        world.getBlockAt(X, Y - 1, Z).setType(Material.BARRIER, false);
        if (world.getBlockAt(X, Y, Z).getType().isAir()) {
            world.getBlockAt(X, Y, Z).setType(Material.GRASS_BLOCK, false);
        }
        updateBar();
        Bukkit.getOnlinePlayers().forEach(player -> player.showBossBar(bar));
        Bukkit.getScheduler().runTaskTimer(plugin, this::guard, 20L, 20L);
    }

    void save() {
        YamlConfiguration data = new YamlConfiguration();
        data.set("count", count);
        data.set("portal-built", portalBuilt);
        data.set("village-built", villageBuilt);
        try {
            dataFile.getParentFile().mkdirs();
            data.save(dataFile);
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save OneBlock progress: " + e.getMessage());
        }
    }

    // ------------------------------------------------------------------ events

    /**
     * Breaks the OneBlock by hand so nothing ever leaves the block: drops, chest contents and XP go
     * straight to the breaker, and the next block appears in the same tick so nobody falls.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        if (!isMagic(block)) {
            return;
        }
        Player player = event.getPlayer();
        event.setCancelled(true);

        if (player.getGameMode() != GameMode.CREATIVE) {
            ItemStack tool = player.getInventory().getItemInMainHand();
            List<ItemStack> loot = new ArrayList<>(block.getDrops(tool, player));
            if (block.getState() instanceof Container container) {
                loot.addAll(containerContents(container, player));
            }
            give(player, loot);
            if (event.getExpToDrop() > 0) {
                player.giveExp(event.getExpToDrop());
            }
            if (!tool.getType().isAir() && tool.getType().getMaxDurability() > 0) {
                player.getInventory().setItemInMainHand(tool.damage(1, player));
            }
            player.incrementStatistic(Statistic.MINE_BLOCK, block.getType());
        }
        world().playSound(block.getLocation(), block.getBlockSoundGroup().getBreakSound(), 1.0f, 1.0f);
        world().spawnParticle(Particle.BLOCK, X + 0.5, Y + 0.5, Z + 0.5, 20, 0.3, 0.3, 0.3, block.getBlockData());

        count++;
        next(player);
    }

    /** During a fast-mine event the OneBlock (and only the OneBlock) breaks in one hit. */
    @EventHandler(ignoreCancelled = true)
    public void onDamage(BlockDamageEvent event) {
        if (isMagic(event.getBlock()) && System.currentTimeMillis() < fastMineUntil) {
            event.setInstaBreak(true);
        }
    }

    String fastMine(int minutes) {
        fastMineUntil = System.currentTimeMillis() + minutes * 60_000L;
        return "Fast mining on the OneBlock enabled for " + minutes + " minute(s).";
    }

    String lucky(int minutes) {
        luckyUntil = System.currentTimeMillis() + minutes * 60_000L;
        return "Lucky Hour enabled for " + minutes + " minute(s).";
    }

    private boolean lucky() {
        return System.currentTimeMillis() < luckyUntil;
    }

    String buildVillage() {
        if (villageBuilt) {
            return "The god village already exists.";
        }
        String summary = village.build(world(), Y);
        villageBuilt = true;
        save();
        Title title = Title.title(
                Component.text("A Village Appeared!", NamedTextColor.GREEN),
                Component.text("Cross the bridge north of the OneBlock", NamedTextColor.GRAY),
                Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(3), Duration.ofMillis(800)));
        for (Player player : Bukkit.getOnlinePlayers()) {
            player.showTitle(title);
            player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1.2f);
        }
        Bukkit.broadcast(Component.text("God villagers are trading at the village (" + GodVillage.CENTER_X + ", "
                + (Y + 1) + ", " + GodVillage.CENTER_Z + "). Emeralds buy god-tier gear!", NamedTextColor.GREEN));
        return "God village built: " + summary + ".";
    }

    /** Keeps mob drops and other items that pop out on top of the OneBlock from flying into the void. */
    @EventHandler(ignoreCancelled = true)
    public void onItemSpawn(ItemSpawnEvent event) {
        Location at = event.getLocation();
        if (at.getWorld().equals(world()) && Math.abs(at.getX() - (X + 0.5)) < 2.5
                && Math.abs(at.getZ() - (Z + 0.5)) < 2.5 && at.getY() > Y - 2 && at.getY() < Y + 6) {
            Item item = event.getEntity();
            item.setVelocity(new Vector(0, 0, 0));
            item.teleport(new Location(at.getWorld(), X + 0.5, Y + 1.1, Z + 0.5));
        }
    }

    private List<ItemStack> containerContents(Container container, Player player) {
        List<ItemStack> items = new ArrayList<>();
        if (container instanceof Lootable lootable && lootable.getLootTable() != null) {
            LootContext context = new LootContext.Builder(container.getLocation()).lootedEntity(player).build();
            LootTable table = lootable.getLootTable();
            for (int roll = 0; roll < 2; roll++) {
                items.addAll(table.populateLoot(ThreadLocalRandom.current(), context));
            }
            lootable.clearLootTable();
            container.update(true, false);
        }
        for (ItemStack stack : container.getInventory().getContents()) {
            if (stack != null && !stack.getType().isAir()) {
                items.add(stack);
            }
        }
        container.getInventory().clear();
        return items;
    }

    private static void give(Player player, List<ItemStack> items) {
        if (items.isEmpty()) {
            return;
        }
        player.getInventory().addItem(items.toArray(ItemStack[]::new)).values().forEach(left -> {
            Item dropped = player.getWorld().dropItem(player.getLocation(), left);
            dropped.setVelocity(new Vector(0, 0, 0));
        });
        player.playSound(player.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.4f, 1.4f);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        player.showBossBar(bar);
        if (!player.hasPlayedBefore()) {
            player.teleport(spawn(world()));
        }
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        if (!event.isBedSpawn() && !event.isAnchorSpawn()) {
            event.setRespawnLocation(spawn(world()));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        event.blockList().removeIf(this::isProtected);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        event.blockList().removeIf(this::isProtected);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent event) {
        if (event.getBlocks().stream().anyMatch(this::isProtected)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent event) {
        if (event.getBlocks().stream().anyMatch(this::isProtected)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityChangeBlock(EntityChangeBlockEvent event) {
        if (isMagic(event.getBlock()) && !(event.getEntity() instanceof Player)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBurn(BlockBurnEvent event) {
        if (isMagic(event.getBlock())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onDecay(LeavesDecayEvent event) {
        if (isMagic(event.getBlock())) {
            event.setCancelled(true);
        }
    }

    // ------------------------------------------------------------------ generation

    private void next(Player breaker) {
        int phaseIndex = phaseIndex(count);
        Phase phase = PHASES.get(phaseIndex);
        boolean newPhase = phaseIndex != lastPhase;
        lastPhase = phaseIndex;
        Block block = world().getBlockAt(X, Y, Z);
        ThreadLocalRandom random = ThreadLocalRandom.current();

        if (newPhase) {
            announce(phase);
            chest(block, phase.chests().getFirst());
            if (phase.name().equals("The End") && !portalBuilt) {
                buildEndPortal();
            }
            save();
        } else if (count == STARTER_CHEST_AT) {
            starterChest(block);
        } else if (random.nextDouble() < (lucky() ? 0.25 : CHEST_CHANCE)) {
            chest(block, phase.chests().get(random.nextInt(phase.chests().size())));
        } else if (random.nextDouble() < (lucky() ? 0.10 : RARE_CHANCE)) {
            place(block, phase.rare().get(random.nextInt(phase.rare().size())));
            breaker.playSound(breaker.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.6f);
        } else {
            place(block, phase.blocks().get(random.nextInt(phase.blocks().size())));
        }

        if (!villageBuilt && count >= VILLAGE_AT) {
            Bukkit.getScheduler().runTask(plugin, this::buildVillage);
        }
        if (count > 25 && random.nextDouble() < MOB_CHANCE) {
            spawnMob(phase);
        }
        world().spawnParticle(Particle.HAPPY_VILLAGER, X + 0.5, Y + 1.1, Z + 0.5, 6, 0.3, 0.1, 0.3, 0.0);
        if (count % 50 == 0) {
            save();
        }
        updateBar();
    }

    private void guard() {
        Block block = world().getBlockAt(X, Y, Z);
        if (block.getType().isAir() || block.isLiquid()) {
            Phase phase = PHASES.get(phaseIndex(count));
            place(block, phase.blocks().get(ThreadLocalRandom.current().nextInt(phase.blocks().size())));
        }
        Block barrier = world().getBlockAt(X, Y - 1, Z);
        if (barrier.getType() != Material.BARRIER) {
            barrier.setType(Material.BARRIER, false);
        }
    }

    private static void place(Block block, Material material) {
        block.setType(material, false);
        if (block.getBlockData() instanceof Leaves leaves) {
            leaves.setPersistent(true);
            block.setBlockData(leaves, false);
        }
    }

    private void chest(Block block, String table) {
        block.setType(Material.CHEST, false);
        LootTable loot = Bukkit.getLootTable(NamespacedKey.minecraft(table));
        BlockState state = block.getState();
        if (loot != null && state instanceof Chest chest) {
            chest.setLootTable(loot, ThreadLocalRandom.current().nextLong());
            chest.update(true, false);
        }
    }

    private void starterChest(Block block) {
        block.setType(Material.CHEST, false);
        if (block.getState() instanceof Chest chest) {
            chest.getBlockInventory().addItem(
                    new ItemStack(Material.WATER_BUCKET),
                    new ItemStack(Material.LAVA_BUCKET),
                    new ItemStack(Material.ICE, 2),
                    new ItemStack(Material.OAK_SAPLING, 2),
                    new ItemStack(Material.BIRCH_SAPLING),
                    new ItemStack(Material.BONE_MEAL, 8),
                    new ItemStack(Material.BREAD, 8),
                    new ItemStack(Material.TORCH, 8));
        }
    }

    private void spawnMob(Phase phase) {
        World world = world();
        Location above = spawn(world);
        long nearby = world.getNearbyEntities(above, 6, 6, 6).stream()
                .filter(entity -> entity instanceof LivingEntity && !(entity instanceof Player))
                .count();
        if (nearby >= MOB_CAP) {
            return;
        }
        EntityType type = phase.mobs().get(ThreadLocalRandom.current().nextInt(phase.mobs().size()));
        world.spawnEntity(above, type);
        world.spawnParticle(Particle.CLOUD, above, 12, 0.3, 0.4, 0.3, 0.02);
    }

    private void buildEndPortal() {
        World world = world();
        int cz = 12;
        for (int x = -3; x <= 3; x++) {
            for (int z = cz - 3; z <= cz + 3; z++) {
                world.getBlockAt(x, Y - 1, z).setType(Material.END_STONE_BRICKS, false);
            }
        }
        for (int i = -1; i <= 1; i++) {
            frame(world, i, cz - 2, BlockFace.SOUTH);
            frame(world, i, cz + 2, BlockFace.NORTH);
            frame(world, -2, cz + i, BlockFace.EAST);
            frame(world, 2, cz + i, BlockFace.WEST);
            for (int j = -1; j <= 1; j++) {
                world.getBlockAt(i, Y, cz + j).setType(Material.END_PORTAL, false);
            }
        }
        portalBuilt = true;
        Bukkit.broadcast(Component.text("An End portal has opened at 0 " + Y + " " + cz
                + ". Build a bridge from the OneBlock to reach it.", NamedTextColor.LIGHT_PURPLE));
    }

    private static void frame(World world, int x, int z, BlockFace facing) {
        EndPortalFrame data = (EndPortalFrame) Material.END_PORTAL_FRAME.createBlockData();
        data.setFacing(facing);
        data.setEye(true);
        world.getBlockAt(x, Y, z).setBlockData(data, false);
    }

    private void announce(Phase phase) {
        int number = PHASES.indexOf(phase) + 1;
        Title title = Title.title(
                Component.text(phase.name(), phase.color()),
                Component.text("Phase " + number + " of " + PHASES.size(), NamedTextColor.GRAY),
                Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(2), Duration.ofMillis(700)));
        for (Player player : Bukkit.getOnlinePlayers()) {
            player.showTitle(title);
            player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.7f, 1.0f);
        }
    }

    private void updateBar() {
        int index = phaseIndex(count);
        Phase phase = PHASES.get(index);
        long into = positionInPhase(count);
        bar.name(Component.text("OneBlock  ", NamedTextColor.WHITE)
                .append(Component.text(phase.name(), phase.color()))
                .append(Component.text("  " + into + " / " + phase.length() + "  (total " + count + ")", NamedTextColor.GRAY)));
        bar.progress(Math.min(1f, (float) into / phase.length()));
        bar.color(phase.barColor());
    }

    // ------------------------------------------------------------------ helpers

    private static int phaseIndex(long blocks) {
        long position = blocks % CYCLE_LENGTH;
        for (int i = 0; i < PHASES.size(); i++) {
            if (position < PHASES.get(i).length()) {
                return i;
            }
            position -= PHASES.get(i).length();
        }
        return PHASES.size() - 1;
    }

    private static long positionInPhase(long blocks) {
        long position = blocks % CYCLE_LENGTH;
        for (Phase phase : PHASES) {
            if (position < phase.length()) {
                return position;
            }
            position -= phase.length();
        }
        return position;
    }

    String status() {
        Phase phase = PHASES.get(phaseIndex(count));
        return "OneBlock: " + count + " blocks, phase " + phase.name() + " (" + positionInPhase(count) + "/" + phase.length() + ")";
    }

    String jumpTo(int phaseNumber) {
        long start = 0;
        for (int i = 0; i < phaseNumber - 1; i++) {
            start += PHASES.get(i).length();
        }
        long cycles = count / CYCLE_LENGTH;
        count = cycles * CYCLE_LENGTH + Math.max(0, start - 1);
        lastPhase = phaseIndex(count);
        updateBar();
        save();
        return "OneBlock set to the start of phase " + phaseNumber + "; break the block to continue.";
    }

    static int phaseCount() {
        return PHASES.size();
    }

    private World world() {
        return Bukkit.getWorlds().getFirst();
    }

    private boolean isMagic(Block block) {
        return block.getX() == X && block.getY() == Y && block.getZ() == Z && block.getWorld().equals(world());
    }

    private boolean isProtected(Block block) {
        return block.getWorld().equals(world()) && block.getX() == X && block.getZ() == Z
                && (block.getY() == Y || block.getY() == Y - 1);
    }

    private static List<Material> pool(Object... entries) {
        List<Material> pool = new ArrayList<>();
        for (int i = 0; i < entries.length; i += 2) {
            Material material = (Material) entries[i];
            int weight = (Integer) entries[i + 1];
            for (int w = 0; w < weight; w++) {
                pool.add(material);
            }
        }
        return List.copyOf(pool);
    }
}
