package net.voidsmp.oasis;

import java.io.File;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.block.Block;
import org.bukkit.block.Chest;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.hanging.HangingBreakEvent;
import org.bukkit.event.hanging.HangingPlaceEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/**
 * Manages the Grand Floating Citadel Lobby Hub, the 4 specialized game realms,
 * the Server Navigator GUI, and seamless last-location player persistence.
 */
public final class HubManager implements Listener {

    public static final String LOBBY_WORLD = "lobby";
    public static final String SURVIVAL_WORLD = "world";
    public static final String ONEBLOCK_WORLD = "oneblock";
    public static final String SKYBLOCK_WORLD = "skyblock";
    public static final String PVP_WORLD = "pvp";

    public static final int HUB_Y = 64;

    /** Spawn and realm gates of the pasted Wyvern Citadel; null while the procedural hub is in use. */
    private static volatile CitadelGates citadel;

    static CitadelGates citadel() {
        return citadel;
    }

    private final JavaPlugin plugin;
    private final File locationsFile;
    private final Map<UUID, Location> survivalLastLocations = new HashMap<>();

    public HubManager(JavaPlugin plugin) {
        this.plugin = plugin;
        this.locationsFile = new File(plugin.getDataFolder(), "survival_last_locations.yml");
    }

    public void enable() {
        loadLocations();
        ensureAllWorldsLoaded();
        buildAllStructures();
        for (String name : List.of(LOBBY_WORLD, ONEBLOCK_WORLD, SKYBLOCK_WORLD, PVP_WORLD)) {
            World world = Bukkit.getWorld(name);
            if (world != null) FlatTerrainRepair.run(plugin, world);
        }

        Bukkit.getPluginManager().registerEvents(this, plugin);

        for (Player player : Bukkit.getOnlinePlayers()) {
            if (isLobby(player.getWorld())) {
                giveCompass(player);
            }
        }
    }

    public void save() {
        saveLocations();
    }

    public World getOrLoadWorld(String name) {
        World w = Bukkit.getWorld(name);
        if (w != null) return w;
        if (!List.of(LOBBY_WORLD, ONEBLOCK_WORLD, SKYBLOCK_WORLD, PVP_WORLD).contains(name)) return null;
        try {
            WorldCreator creator = new WorldCreator(name);
            creator.generator(new VoidChunkGenerator());
            w = creator.createWorld();
            if (w != null) {
                plugin.getLogger().info("Successfully loaded void world: " + name);
            }
            return w;
        } catch (Exception e) {
            plugin.getLogger().warning("Failed to load/create world " + name + ": " + e.getMessage());
            return null;
        }
    }

    public void ensureAllWorldsLoaded() {
        getOrLoadWorld(LOBBY_WORLD);
        getOrLoadWorld(ONEBLOCK_WORLD);
        getOrLoadWorld(SKYBLOCK_WORLD);
        getOrLoadWorld(PVP_WORLD);
    }

    public void buildAllStructures() {
        buildAllStructures(false);
    }

    public void buildAllStructures(boolean force) {
        buildGrandLobbyCitadel(force);
        buildOneBlockIsland(force);
        buildSkyblockIsland(force);
        buildPvpArena(force);
    }

    private void loadLocations() {
        if (!locationsFile.exists()) return;
        YamlConfiguration config = YamlConfiguration.loadConfiguration(locationsFile);
        World survival = Bukkit.getWorld(SURVIVAL_WORLD);
        if (survival == null) return;

        for (String uuidStr : config.getKeys(false)) {
            try {
                UUID uuid = UUID.fromString(uuidStr);
                double x = config.getDouble(uuidStr + ".x");
                double y = config.getDouble(uuidStr + ".y");
                double z = config.getDouble(uuidStr + ".z");
                float yaw = (float) config.getDouble(uuidStr + ".yaw");
                float pitch = (float) config.getDouble(uuidStr + ".pitch");
                survivalLastLocations.put(uuid, new Location(survival, x, y, z, yaw, pitch));
            } catch (Exception ignored) { }
        }
    }

    private void saveLocations() {
        YamlConfiguration config = new YamlConfiguration();
        survivalLastLocations.forEach((uuid, loc) -> {
            if (loc != null && loc.getWorld() != null) {
                config.set(uuid + ".x", loc.getX());
                config.set(uuid + ".y", loc.getY());
                config.set(uuid + ".z", loc.getZ());
                config.set(uuid + ".yaw", loc.getYaw());
                config.set(uuid + ".pitch", loc.getPitch());
            }
        });
        try {
            config.save(locationsFile);
        } catch (Exception ignored) { }
    }

    private void saveLastLocation(UUID uuid, Location loc) {
        if (loc.getWorld().getKey().equals(NamespacedKey.minecraft("overworld"))) {
            survivalLastLocations.put(uuid, loc.clone());
            saveLocations();
        }
    }

    public Location getLastSurvivalLocation(UUID uuid) {
        return survivalLastLocations.get(uuid);
    }

    public boolean isLobby(World world) {
        return world != null && world.getName().equalsIgnoreCase(LOBBY_WORLD);
    }

    public boolean canBypassLobbyProtection(Player player) {
        return player != null && (player.isOp() || player.getGameMode() == GameMode.CREATIVE || player.hasPermission("oasis.build") || player.hasPermission("oasis.admin"));
    }

    public static Location getLobbySpawn() {
        World w = Bukkit.getWorld(LOBBY_WORLD);
        if (w == null) return null;
        if (citadel != null) {
            Location spawn = citadel.spawn();
            if (spawn != null && spawn.getWorld() == w) return spawn;
            if (spawn == null) return w.getSpawnLocation();
        }
        return new Location(w, 0.5, HUB_Y + 1, 8.5, 180f, 0f);
    }

    public void teleportToWorld(Player player, String worldName, String title, String subtitle) {
        World target = Bukkit.getWorld(worldName);
        if (target == null) {
            target = getOrLoadWorld(worldName);
        }
        if (target == null) {
            player.sendMessage(Component.text("World " + worldName + " is currently unavailable.", NamedTextColor.RED));
            return;
        }

        Location dest;
        if (worldName.equalsIgnoreCase(LOBBY_WORLD)) {
            dest = getLobbySpawn();
        } else if (worldName.equalsIgnoreCase(SURVIVAL_WORLD)) {
            Location last = getLastSurvivalLocation(player.getUniqueId());
            if (last != null && last.getWorld() != null && last.getWorld().getName().equalsIgnoreCase(SURVIVAL_WORLD)) {
                dest = last;
            } else {
                dest = target.getSpawnLocation();
            }
        } else if (worldName.equalsIgnoreCase(ONEBLOCK_WORLD)) {
            dest = new Location(target, 0.5, HUB_Y + 1, 1.5, 180f, 0f);
        } else if (worldName.equalsIgnoreCase(SKYBLOCK_WORLD)) {
            dest = new Location(target, 0.5, HUB_Y + 1, 3.5, 180f, 0f);
        } else if (worldName.equalsIgnoreCase(PVP_WORLD)) {
            dest = PvpArena.spawn(target);
        } else {
            dest = target.getSpawnLocation();
        }

        if (dest == null) dest = target.getSpawnLocation();

        if (!player.teleport(dest)) return;
        player.playSound(dest, Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.2f);
        player.showTitle(Title.title(
                Component.text(title, NamedTextColor.GOLD, TextDecoration.BOLD),
                Component.text(subtitle, NamedTextColor.YELLOW)
        ));
    }

    public static class NavigatorHolder implements InventoryHolder {
        @Override
        public Inventory getInventory() { return null; }
    }

    public void openNavigator(Player player) {
        Inventory inv = Bukkit.createInventory(new NavigatorHolder(), 9,
                Component.text("🌍 Server Navigator", NamedTextColor.DARK_AQUA, TextDecoration.BOLD));

        inv.setItem(0, makeItem(Material.BEACON, "🏰 Lobby Citadel",
                List.of("§7Return to the central floating spawn.", "", "§eClick to Teleport!")));
        inv.setItem(2, makeItem(Material.GRASS_BLOCK, "🌲 Survival SMP",
                List.of("§7The main survival SMP realm.", "§aResumes at your exact last location!", "", "§eClick to Play!")));
        inv.setItem(4, makeItem(Material.GOLD_BLOCK, "📦 OneBlock",
                List.of("§7A single infinite block in the void.", "§eMine through 9 progressive phases!", "", "§eClick to Play!")));
        inv.setItem(6, makeItem(Material.OAK_SAPLING, "☁️ Skyblock",
                List.of("§7Classic floating island survival.", "§bBridge to the sand cay for more sand.", "", "§eClick to Play!")));
        inv.setItem(8, makeItem(Material.DIAMOND_SWORD, "⚔️ PvP Arena",
                List.of("§7Combat battleground with free kits.", "§cKeepInventory is OFF: kits are lost on death and nothing carries over.", "", "§eClick to Play!")));

        player.openInventory(inv);
        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.0f);
    }

    private ItemStack makeItem(Material mat, String name, List<String> lore) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(Component.text(name, NamedTextColor.GOLD, TextDecoration.BOLD));
            meta.lore(lore.stream().map(LegacyComponentSerializer.legacySection()::deserialize).toList());
            item.setItemMeta(meta);
        }
        return item;
    }

    public void giveCompass(Player player) {
        ItemStack compass = new ItemStack(Material.COMPASS);
        ItemMeta meta = compass.getItemMeta();
        if (meta != null) {
            meta.displayName(Component.text("🧭 Server Navigator", NamedTextColor.AQUA, TextDecoration.BOLD));
            meta.lore(List.of(
                    Component.text("Right-click to select a game realm!", NamedTextColor.GRAY)
            ));
            compass.setItemMeta(meta);
        }
        var inventory = player.getInventory();
        for (ItemStack item : inventory.getStorageContents()) {
            if (isNavigator(item)) return;
        }
        int slot = inventory.getItem(4) == null ? 4 : inventory.firstEmpty();
        if (slot >= 0) {
            inventory.setItem(slot, compass);
        } else {
            player.sendMessage(Component.text("Use /navigator to choose a realm.", NamedTextColor.AQUA));
        }
    }

    boolean isNavigator(ItemStack item) {
        return item != null && item.getType() == Material.COMPASS && item.hasItemMeta()
                && Component.text("🧭 Server Navigator", NamedTextColor.AQUA, TextDecoration.BOLD)
                        .equals(item.getItemMeta().displayName());
    }

    // --- Events ---

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        saveLastLocation(player.getUniqueId(), player.getLocation());

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!player.isOnline()) return;
            Location lobby = getLobbySpawn();
            if (lobby != null && player.teleport(lobby)) {
                giveCompass(player);
                player.setFoodLevel(20);
            }
        }, 1L);
    }

    /** /spawn (EssentialsSpawn) would use its own stale location; send players to the lobby spawn instead. */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onSpawnCommand(org.bukkit.event.player.PlayerCommandPreprocessEvent event) {
        String msg = event.getMessage().trim().toLowerCase(java.util.Locale.ROOT);
        if (!msg.equals("/spawn") && !msg.equals("/essentials:spawn") && !msg.equals("/espawn")) return;
        event.setCancelled(true);
        teleportToWorld(event.getPlayer(), LOBBY_WORLD, "Lobby", "Welcome back!");
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        saveLastLocation(player.getUniqueId(), player.getLocation());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        Location to = event.getTo();
        if (to != null && !event.getFrom().getWorld().equals(to.getWorld())) {
            saveLastLocation(event.getPlayer().getUniqueId(), event.getFrom());
        }
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent event) {
        Player player = event.getPlayer();
        if (isLobby(player.getWorld())) {
            giveCompass(player);
            player.setFoodLevel(20);
        }
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        if (isLobby(event.getPlayer().getWorld())) {
            Location lobby = getLobbySpawn();
            if (lobby != null) {
                event.setRespawnLocation(lobby);
            }
        }
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        Action action = event.getAction();
        if ((action == Action.RIGHT_CLICK_AIR || action == Action.RIGHT_CLICK_BLOCK) && isNavigator(event.getItem())) {
            event.setCancelled(true);
            if (event.getHand() == EquipmentSlot.HAND || !isNavigator(event.getPlayer().getInventory().getItemInMainHand())) {
                openNavigator(event.getPlayer());
            }
        } else if (isLobby(event.getPlayer().getWorld())
                && (action == Action.RIGHT_CLICK_BLOCK || action == Action.PHYSICAL)) {
            if (!canBypassLobbyProtection(event.getPlayer())) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (event.getInventory().getHolder() instanceof NavigatorHolder) {
            event.setCancelled(true);
            if (!(event.getWhoClicked() instanceof Player player)) return;
            int slot = event.getRawSlot();
            if (slot < 0 || slot >= event.getInventory().getSize() || event.getInventory().getItem(slot) == null) return;
            Inventory menu = event.getInventory();
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (!player.isOnline() || !player.getOpenInventory().getTopInventory().equals(menu)) return;
                player.closeInventory();
                switch (slot) {
                    case 0 -> teleportToWorld(player, LOBBY_WORLD, "🏰 Lobby Citadel", "Welcome to the central spawn!");
                    case 2 -> teleportToWorld(player, SURVIVAL_WORLD, "🌲 Survival SMP", "Resuming at your saved location...");
                    case 4 -> teleportToWorld(player, ONEBLOCK_WORLD, "📦 OneBlock", "Prepare to mine!");
                    case 6 -> teleportToWorld(player, SKYBLOCK_WORLD, "☁️ Skyblock", "Welcome to your floating island!");
                    case 8 -> teleportToWorld(player, PVP_WORLD, "⚔️ PvP Arena", "Fight for glory!");
                    default -> { }
                }
            });
        }
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        Inventory top = event.getInventory();
        if (top.getHolder() instanceof NavigatorHolder
                && event.getRawSlots().stream().anyMatch(slot -> slot < top.getSize())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        Location loc = event.getTo();
        if (loc == null || !isLobby(loc.getWorld()) || !event.hasChangedPosition()) return;

        // Void fall protection
        if (loc.getY() < (citadel != null ? loc.getWorld().getMinHeight() : 30)) {
            Location spawn = getLobbySpawn();
            if (spawn != null) {
                player.teleport(spawn);
                player.playSound(spawn, Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 1f);
            }
            return;
        }

        // Ambient Speed effect in lobby
        player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 40, 0, false, false, false));

        if (citadel != null) {
            if (loc.getBlock().getType() != Material.NETHER_PORTAL
                    && loc.clone().add(0, 1, 0).getBlock().getType() != Material.NETHER_PORTAL) return;
            CitadelGates.Gate gate = citadel.nearest(loc);
            CitadelGates.Type type = CitadelGates.TYPES.get(gate == null ? "survival" : gate.id());
            // The citadel's own decorative portal leads to Survival.
            teleportToWorld(player, type.world(), type.title(), type.subtitle());
            return;
        }

        if (loc.getY() < HUB_Y + 0.9 || loc.getY() >= HUB_Y + 3) return;
        int x = loc.getBlockX();
        int z = loc.getBlockZ();

        // North Wing Portal
        if (Math.abs(x) <= 1 && Math.abs(z + 34) <= 1) {
            teleportToWorld(player, SURVIVAL_WORLD, "🌲 Survival SMP", "Resuming at your saved location...");
        }
        // East Wing Portal
        else if (Math.abs(x - 34) <= 1 && Math.abs(z) <= 1) {
            teleportToWorld(player, ONEBLOCK_WORLD, "📦 OneBlock", "Prepare to mine!");
        }
        // South Wing Portal
        else if (Math.abs(x) <= 1 && Math.abs(z - 34) <= 1) {
            teleportToWorld(player, SKYBLOCK_WORLD, "☁️ Skyblock", "Welcome to your floating island!");
        }
        // West Wing Portal
        else if (Math.abs(x + 34) <= 1 && Math.abs(z) <= 1) {
            teleportToWorld(player, PVP_WORLD, "⚔️ PvP Arena", "Fight for glory!");
        }
}

    @EventHandler
    public void onLobbyPortal(org.bukkit.event.player.PlayerPortalEvent event) {
        if (isLobby(event.getFrom().getWorld())) event.setCancelled(true);
    }

    @EventHandler
    public void onLobbyEntityPortal(org.bukkit.event.entity.EntityPortalEvent event) {
        if (isLobby(event.getFrom().getWorld())) event.setCancelled(true);
    }

    @EventHandler
    public void onLobbyDamage(EntityDamageEvent event) {
        if (isLobby(event.getEntity().getWorld())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onLobbyHunger(FoodLevelChangeEvent event) {
        if (isLobby(event.getEntity().getWorld())) {
            event.setCancelled(true);
            event.getEntity().setFoodLevel(20);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onLobbyBreak(BlockBreakEvent event) {
        if (isLobby(event.getBlock().getWorld())) {
            if (!canBypassLobbyProtection(event.getPlayer())) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onLobbyPlace(BlockPlaceEvent event) {
        if (isLobby(event.getBlock().getWorld())) {
            if (!canBypassLobbyProtection(event.getPlayer())) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onLobbyBucketEmpty(PlayerBucketEmptyEvent event) {
        if (isLobby(event.getBlock().getWorld())) {
            if (!canBypassLobbyProtection(event.getPlayer())) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onLobbyBucketFill(PlayerBucketFillEvent event) {
        if (isLobby(event.getBlock().getWorld())) {
            if (!canBypassLobbyProtection(event.getPlayer())) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onLobbyIgnite(BlockIgniteEvent event) {
        if (isLobby(event.getBlock().getWorld())) {
            Player p = event.getPlayer();
            if (p != null && canBypassLobbyProtection(p)) return;
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onLobbyExplosion(EntityExplodeEvent event) {
        if (isLobby(event.getEntity().getWorld())) event.blockList().clear();
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onLobbyHangingPlace(HangingPlaceEvent event) {
        if (isLobby(event.getEntity().getWorld())) {
            if (!canBypassLobbyProtection(event.getPlayer())) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onLobbyHangingBreak(HangingBreakEvent event) {
        if (isLobby(event.getEntity().getWorld())) {
            if (event instanceof org.bukkit.event.hanging.HangingBreakByEntityEvent byEntity
                    && byEntity.getRemover() instanceof Player p
                    && canBypassLobbyProtection(p)) {
                return;
            }
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onLobbyEntityInteract(PlayerInteractEntityEvent event) {
        if (isLobby(event.getRightClicked().getWorld())
                && (event.getRightClicked() instanceof org.bukkit.entity.ItemFrame
                        || event.getRightClicked() instanceof ArmorStand)) {
            if (!canBypassLobbyProtection(event.getPlayer())) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler
    public void onLobbyDrop(PlayerDropItemEvent event) {
        if (isLobby(event.getPlayer().getWorld())) {
            if (!canBypassLobbyProtection(event.getPlayer())) {
                event.setCancelled(true);
            }
        }
    }

    // --- World Builders & Void Cleaner ---

    private void ensureChunks(World world, int minX, int minZ, int maxX, int maxZ) {
        for (int cx = minX >> 4; cx <= maxX >> 4; cx++) {
            for (int cz = minZ >> 4; cz <= maxZ >> 4; cz++) {
                world.getChunkAt(cx, cz).load(true);
            }
        }
    }

    public void buildGrandLobbyCitadel() {
        buildGrandLobbyCitadel(false);
    }

    public void buildGrandLobbyCitadel(boolean force) {
        World world = getOrLoadWorld(LOBBY_WORLD);
        if (world == null) return;
        ensureChunks(world, -48, -48, 48, 48);

        // Lock lobby settings
        world.setTime(6000L);
        world.setClearWeatherDuration(999999);
        world.setGameRule(org.bukkit.GameRules.ADVANCE_TIME, false);
        world.setGameRule(org.bukkit.GameRules.ADVANCE_WEATHER, false);
        world.setGameRule(org.bukkit.GameRules.SPAWN_MOBS, false);

        // The pasted Wyvern Citadel replaces the procedural hub.
        if (CitadelPaster.isPasted(plugin, world)) {
            citadel = new CitadelGates(plugin);
            citadel.load(world);
            return;
        }
        if (new File(plugin.getDataFolder(), CitadelPaster.SCHEMATIC).isFile()) {
            ensureChunks(world, -224, -176, 224, 176);
            CitadelPaster.paste(plugin, world, () -> {
                citadel = new CitadelGates(plugin);
                citadel.load(world);
            });
            return;
        }

        if (!force && world.getBlockAt(0, HUB_Y + 1, 0).getType() == Material.BEACON) {
            return;
        }

        int r = 26;

        // 1. Grand Plaza Platform & Floating Underbelly
        for (int x = -r; x <= r; x++) {
            for (int z = -r; z <= r; z++) {
                double dist = Math.sqrt(x * x + z * z);
                if (dist <= r) {
                    Material surfaceMat = Material.SMOOTH_QUARTZ;

                    if (dist > r - 1.5) {
                        surfaceMat = Material.POLISHED_DEEPSLATE;
                    } else if (dist > r - 3.5) {
                        surfaceMat = Material.SEA_LANTERN;
                    } else if (dist <= 18.5 && dist >= 17.5) {
                        surfaceMat = Material.SEA_LANTERN;
                    } else if (dist <= 11.5 && dist >= 10.5) {
                        surfaceMat = Material.POLISHED_BLACKSTONE_BRICKS;
                    } else if (dist <= 5.5) {
                        surfaceMat = Material.POLISHED_BLACKSTONE;
                    } else if (Math.abs(x) == Math.abs(z)) {
                        surfaceMat = Material.PRISMARINE_BRICKS;
                    }

                    // Main floor at HUB_Y
                    world.getBlockAt(x, HUB_Y, z).setType(surfaceMat, false);

                    // Sub-floor & floating depth
                    world.getBlockAt(x, HUB_Y - 1, z).setType(Material.QUARTZ_PILLAR, false);
                    world.getBlockAt(x, HUB_Y - 2, z).setType(Material.DARK_PRISMARINE, false);

                    // Floating inverted cone underbelly
                    int depth = (int) Math.max(0, (r - dist) * 0.4);
                    for (int dy = 3; dy <= depth + 2; dy++) {
                        Material underMat = (dy % 2 == 0) ? Material.DEEPSLATE_TILES : Material.COBBLED_DEEPSLATE;
                        world.getBlockAt(x, HUB_Y - dy, z).setType(underMat, false);
                    }
                }
            }
        }

        // Perimeter Safety Fence / Balustrade
        for (int x = -r; x <= r; x++) {
            for (int z = -r; z <= r; z++) {
                double dist = Math.sqrt(x * x + z * z);
                if (dist > r - 1.5 && dist <= r) {
                    if ((Math.abs(x) <= 3 && Math.abs(z) > r - 2) || (Math.abs(z) <= 3 && Math.abs(x) > r - 2)) {
                        continue;
                    }
                    world.getBlockAt(x, HUB_Y + 1, z).setType(Material.POLISHED_DEEPSLATE_WALL, false);
                    if ((x * x + z * z) % 5 == 0) {
                        world.getBlockAt(x, HUB_Y + 2, z).setType(Material.LANTERN, false);
                    }
                }
            }
        }

        // 2. Centerpiece Raised Beacon Altar (5x5 at Y=64 to 66)
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                world.getBlockAt(dx, HUB_Y + 1, dz).setType(Material.POLISHED_BLACKSTONE_BRICKS, false);
                world.getBlockAt(dx, HUB_Y, dz).setType(Material.NETHERITE_BLOCK, false);
                world.getBlockAt(dx, HUB_Y - 1, dz).setType(Material.NETHERITE_BLOCK, false);
            }
        }
        world.getBlockAt(0, HUB_Y + 1, 0).setType(Material.BEACON, false);

        // 4 Grand Quartz Pillar Archways framing the Beacon
        int[][] corners = {{-2, -2}, {-2, 2}, {2, -2}, {2, 2}};
        for (int[] c : corners) {
            int cx = c[0];
            int cz = c[1];
            for (int y = HUB_Y + 2; y <= HUB_Y + 6; y++) {
                world.getBlockAt(cx, y, cz).setType(Material.QUARTZ_PILLAR, false);
            }
            world.getBlockAt(cx, HUB_Y + 7, cz).setType(Material.SEA_LANTERN, false);
        }

        // Altar Steps
        for (int i = -3; i <= 3; i++) {
            world.getBlockAt(i, HUB_Y + 1, -3).setType(Material.SMOOTH_QUARTZ_STAIRS, false);
            world.getBlockAt(i, HUB_Y + 1, 3).setType(Material.SMOOTH_QUARTZ_STAIRS, false);
            world.getBlockAt(-3, HUB_Y + 1, i).setType(Material.SMOOTH_QUARTZ_STAIRS, false);
            world.getBlockAt(3, HUB_Y + 1, i).setType(Material.SMOOTH_QUARTZ_STAIRS, false);
        }

        // 3. Four Grand Promenades & Realm Gateway Shrines (Stretching to distance 34)
        buildGrandBridgeAndPortal(world, 0, -1, Material.EMERALD_BLOCK, Material.MOSSY_STONE_BRICKS,
                "§a§l🌲 SURVIVAL SMP", "§e[ STEP TO PLAY ]", "§7Resumes at your last location", true);

        buildGrandBridgeAndPortal(world, 1, 0, Material.GOLD_BLOCK, Material.CRYING_OBSIDIAN,
                "§6§l📦 ONEBLOCK", "§e[ STEP TO PLAY ]", "§79 Progressive Mining Phases", false);

        buildGrandBridgeAndPortal(world, 0, 1, Material.DIAMOND_BLOCK, Material.DARK_PRISMARINE,
                "§b§l☁️ SKYBLOCK", "§e[ STEP TO PLAY ]", "§7Classic Floating Island", true);

        buildGrandBridgeAndPortal(world, -1, 0, Material.MAGMA_BLOCK, Material.NETHER_BRICKS,
                "§c§l⚔️ PVP ARENA", "§e[ STEP TO PLAY ]", "§7Combat Battleground • KeepInv ON", false);

        // 4. Floating Decorative Sky Islands in the Void
        buildMiniIsland(world, 38, HUB_Y + 8, 38, Material.CHERRY_SAPLING);
        buildMiniIsland(world, -38, HUB_Y + 8, 38, Material.DARK_OAK_SAPLING);
        buildMiniIsland(world, 38, HUB_Y + 8, -38, Material.BIRCH_SAPLING);
        buildMiniIsland(world, -38, HUB_Y + 8, -38, Material.OAK_SAPLING);

        // Four shaded garden pavilions frame the beacon and leave the gate axes open.
        for (int x : new int[]{-13, 13}) {
            for (int z : new int[]{-13, 13}) {
                for (int dx = -3; dx <= 3; dx++) {
                    for (int dz = -3; dz <= 3; dz++) {
                        int edge = Math.max(Math.abs(dx), Math.abs(dz));
                        place(world, x + dx, 0, z + dz, edge == 3 ? Material.CUT_COPPER : Material.MOSS_BLOCK);
                        if (Math.abs(dx) == 2 && Math.abs(dz) == 2) {
                            for (int h = 1; h <= 5; h++) place(world, x + dx, h, z + dz, Material.QUARTZ_PILLAR);
                        }
                        if (edge <= 2 || Math.abs(dx) + Math.abs(dz) <= 4) {
                            place(world, x + dx, edge <= 1 ? 7 : 6, z + dz,
                                    edge <= 1 ? Material.CHERRY_PLANKS : Material.WAXED_OXIDIZED_CUT_COPPER);
                        }
                    }
                }
                place(world, x, 1, z, Material.CHISELED_QUARTZ_BLOCK);
                place(world, x, 2, z, Material.SEA_LANTERN);
                place(world, x, 3, z, Material.FLOWERING_AZALEA);
            }
        }

        buildPlazaGardens(world);
        LobbyLandmarks.build(world, HUB_Y);
        LobbyArt.install(plugin, world, HUB_Y);

        // 5. Grand Center Hologram
        Location centerHolo = new Location(world, 0.5, HUB_Y + 8.5, 0.5);
        clearNearbyHolograms(centerHolo, 3);
        spawnHolo(centerHolo, "§6§l👑 GAMER'S OASIS SMP");
        spawnHolo(centerHolo.clone().subtract(0, 0.35, 0), "§eChoose a gate to enter a realm.");
        spawnHolo(centerHolo.clone().subtract(0, 0.70, 0), "§bUse your compass to travel.");
    }

    private void buildPlazaGardens(World world) {
        for (int side : new int[]{-1, 1}) {
            for (int front : new int[]{-1, 1}) {
                buildPlazaFountain(world, side * 8, front * 8);

                for (int offset = -2; offset <= 2; offset++) {
                    int x = side * 19;
                    int z = front * (6 + offset);
                    place(world, x, 1, z, Material.MOSS_BLOCK);
                    place(world, z, 1, x, Material.MOSS_BLOCK);
                    Material plant = offset == 0 ? Material.FLOWERING_AZALEA : Material.PINK_TULIP;
                    place(world, x, 2, z, plant);
                    place(world, z, 2, x, plant);
                }
            }
        }
        for (int step = 5; step <= 30; step++) {
            place(world, step, 0, 0, Material.WAXED_CUT_COPPER);
            place(world, -step, 0, 0, Material.RED_NETHER_BRICKS);
            place(world, 0, 0, step, Material.PRISMARINE_BRICKS);
            place(world, 0, 0, -step, Material.MOSSY_STONE_BRICKS);
        }
    }

    private void buildPlazaFountain(World world, int cx, int cz) {
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                int distance = Math.abs(dx) + Math.abs(dz);
                if (distance <= 3) {
                    place(world, cx + dx, 0, cz + dz, Material.PRISMARINE_BRICKS);
                } else if (distance == 4) {
                    place(world, cx + dx, 1, cz + dz, Material.POLISHED_DIORITE);
                }
            }
        }
        place(world, cx, 1, cz, Material.SEA_LANTERN);
        place(world, cx, 2, cz, Material.CHISELED_QUARTZ_BLOCK);
        place(world, cx, 3, cz, Material.LIGHT_BLUE_STAINED_GLASS);
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                int distance = Math.abs(dx) + Math.abs(dz);
                if (distance > 0 && distance <= 3) {
                    place(world, cx + dx, 1, cz + dz, Material.WATER);
                }
            }
        }
    }

    private void buildGrandBridgeAndPortal(World world, int dirX, int dirZ, Material portalMat, Material frameMat,
                                          String title, String action, String subtitle, boolean isZAxis) {
        for (int step = 24; step <= 32; step++) {
            int cx = dirX * step;
            int cz = dirZ * step;

            for (int w = -3; w <= 3; w++) {
                int bx = isZAxis ? w : cx;
                int bz = isZAxis ? cz : w;

                Material floor = Material.POLISHED_BLACKSTONE_BRICKS;
                if (Math.abs(w) == 3) {
                    floor = Material.SEA_LANTERN;
                } else if (Math.abs(w) == 2) {
                    floor = Material.SMOOTH_QUARTZ;
                }

                world.getBlockAt(bx, HUB_Y, bz).setType(floor, false);
                world.getBlockAt(bx, HUB_Y - 1, bz).setType(Material.QUARTZ_PILLAR, false);
                world.getBlockAt(bx, HUB_Y - 2, bz).setType(Material.DARK_PRISMARINE, false);

                if (Math.abs(w) == 3 && step % 2 == 0) {
                    world.getBlockAt(bx, HUB_Y + 1, bz).setType(Material.DIORITE_WALL, false);
                }
            }
        }

        int shrineX = dirX * 34;
        int shrineZ = dirZ * 34;

        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                world.getBlockAt(shrineX + dx, HUB_Y, shrineZ + dz).setType(frameMat, false);
                world.getBlockAt(shrineX + dx, HUB_Y - 1, shrineZ + dz).setType(Material.OBSIDIAN, false);
                world.getBlockAt(shrineX + dx, HUB_Y - 2, shrineZ + dz).setType(Material.DEEPSLATE_TILES, false);
            }
        }

        // Step-in portal pad
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                world.getBlockAt(shrineX + dx, HUB_Y, shrineZ + dz).setType(portalMat, false);
                world.getBlockAt(shrineX + dx, HUB_Y + 1, shrineZ + dz).setType(Material.AIR, false);
                world.getBlockAt(shrineX + dx, HUB_Y + 2, shrineZ + dz).setType(Material.AIR, false);
                world.getBlockAt(shrineX + dx, HUB_Y + 3, shrineZ + dz).setType(Material.AIR, false);
            }
        }

        // Arch pillars
        int p1x = isZAxis ? shrineX - 3 : shrineX;
        int p1z = isZAxis ? shrineZ : shrineZ - 3;
        int p2x = isZAxis ? shrineX + 3 : shrineX;
        int p2z = isZAxis ? shrineZ : shrineZ + 3;

        for (int y = HUB_Y + 1; y <= HUB_Y + 6; y++) {
            world.getBlockAt(p1x, y, p1z).setType(frameMat, false);
            world.getBlockAt(p2x, y, p2z).setType(frameMat, false);
        }
        world.getBlockAt(p1x, HUB_Y + 7, p1z).setType(Material.SEA_LANTERN, false);
        world.getBlockAt(p2x, HUB_Y + 7, p2z).setType(Material.SEA_LANTERN, false);

        if (isZAxis) {
            for (int ax = -2; ax <= 2; ax++) {
                world.getBlockAt(shrineX + ax, HUB_Y + 7, shrineZ).setType(frameMat, false);
            }
            world.getBlockAt(shrineX, HUB_Y + 7, shrineZ).setType(portalMat, false);
        } else {
            for (int az = -2; az <= 2; az++) {
                world.getBlockAt(shrineX, HUB_Y + 7, shrineZ + az).setType(frameMat, false);
            }
            world.getBlockAt(shrineX, HUB_Y + 7, shrineZ).setType(portalMat, false);
        }

        Location labelLoc = new Location(world, shrineX + 0.5, HUB_Y + 4.2, shrineZ + 0.5);
        clearNearbyHolograms(labelLoc, 4);

        spawnHolo(labelLoc, title);
        spawnHolo(labelLoc.clone().subtract(0, 0.35, 0), action);
        spawnHolo(labelLoc.clone().subtract(0, 0.70, 0), subtitle);
    }

    private void buildMiniIsland(World world, int cx, int cy, int cz, Material sapling) {
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                if (d <= 3) {
                    world.getBlockAt(cx + dx, cy, cz + dz).setType(Material.GRASS_BLOCK, false);
                    world.getBlockAt(cx + dx, cy - 1, cz + dz).setType(Material.DIRT, false);
                    if (d <= 1.5) {
                        world.getBlockAt(cx + dx, cy - 2, cz + dz).setType(Material.COBBLESTONE, false);
                    }
                }
            }
        }
        Material trunk = switch (sapling) {
            case CHERRY_SAPLING -> Material.CHERRY_LOG;
            case BIRCH_SAPLING -> Material.BIRCH_LOG;
            case DARK_OAK_SAPLING -> Material.DARK_OAK_LOG;
            default -> Material.OAK_LOG;
        };
        Material foliage = switch (sapling) {
            case CHERRY_SAPLING -> Material.CHERRY_LEAVES;
            case BIRCH_SAPLING -> Material.BIRCH_LEAVES;
            case DARK_OAK_SAPLING -> Material.DARK_OAK_LEAVES;
            default -> Material.OAK_LEAVES;
        };
        for (int h = 1; h <= 5; h++) world.getBlockAt(cx, cy + h, cz).setType(trunk, false);
        for (int h = 4; h <= 6; h++) {
            int width = h == 6 ? 1 : 2;
            for (int dx = -width; dx <= width; dx++) {
                for (int dz = -width; dz <= width; dz++) {
                    if (Math.abs(dx) + Math.abs(dz) > width + 1 || (dx == 0 && dz == 0 && h < 6)) continue;
                    world.getBlockAt(cx + dx, cy + h, cz + dz).setType(foliage, false);
                }
            }
        }
        world.getBlockAt(cx + 1, cy + 1, cz).setType(Material.LANTERN, false);
    }

    private void clearNearbyHolograms(Location loc, double radius) {
        World w = loc.getWorld();
        if (w == null) return;
        w.getNearbyEntities(loc, radius, radius, radius).stream()
                .filter(e -> e instanceof ArmorStand stand && !stand.isVisible())
                .forEach(Entity::remove);
    }

    private void spawnHolo(Location loc, String text) {
        World w = loc.getWorld();
        if (w == null) return;
        ArmorStand stand = (ArmorStand) w.spawnEntity(loc, EntityType.ARMOR_STAND);
        stand.setVisible(false);
        stand.setGravity(false);
        stand.setMarker(true);
        stand.customName(LegacyComponentSerializer.legacySection().deserialize(text));
        stand.setCustomNameVisible(true);
    }

    private void place(World world, int x, int height, int z, Material material) {
        world.getBlockAt(x, HUB_Y + height, z).setType(material, false);
    }

    private NamespacedKey starterKey() {
        return new NamespacedKey(plugin, "starter_island_v2");
    }

    public void buildOneBlockIsland() {
        buildOneBlockIsland(false);
    }

    public void buildOneBlockIsland(boolean force) {
        World world = getOrLoadWorld(ONEBLOCK_WORLD);
        if (world == null) return;

        if (!force && world.getPersistentDataContainer().has(starterKey())) return;

        world.setTime(6000L);
        world.setClearWeatherDuration(999999);

        // A suspended prospecting deck surrounds the regenerating seam.
        for (int x = -4; x <= 4; x++) {
            for (int z = -4; z <= 4; z++) {
                int radius = Math.abs(x) + Math.abs(z);
                if (radius > 6) continue;
                Material deck = radius <= 1 ? Material.POLISHED_ANDESITE :
                        (radius == 6 ? Material.STRIPPED_SPRUCE_WOOD : Material.SPRUCE_PLANKS);
                place(world, x, -1, z, deck);
                if (Math.abs(x) == 3 && Math.abs(z) == 3) {
                    for (int h = -3; h <= 2; h++) place(world, x, h, z, Material.STRIPPED_SPRUCE_LOG);
                    place(world, x, 3, z, Material.LANTERN);
                }
            }
        }
        // Active OneBlock at (0, 64, 0) and Bedrock base at (0, 63, 0)
        world.getBlockAt(0, HUB_Y, 0).setType(Material.GRASS_BLOCK, false);
        world.getBlockAt(0, HUB_Y - 1, 0).setType(Material.BEDROCK, false);

        // Floating label
        Location label = new Location(world, 0.5, HUB_Y + 2.2, 0.5);
        clearNearbyHolograms(label, 3);
        spawnHolo(label, "§6§l📦 ONEBLOCK");
        spawnHolo(label.clone().subtract(0, 0.35, 0), "§7Break this block to progress!");
        world.getPersistentDataContainer().set(starterKey(), PersistentDataType.BYTE, (byte) 1);
    }

    public void buildSkyblockIsland() {
        buildSkyblockIsland(false);
    }

    public void buildSkyblockIsland(boolean force) {
        World world = getOrLoadWorld(SKYBLOCK_WORLD);
        if (world == null) return;

        if (!force && world.getPersistentDataContainer().has(starterKey())) {
            enhanceSkyblockScenery(world);
            return;
        }

        world.setTime(6000L);
        world.setClearWeatherDuration(999999);

        // A tapered meadow with a distant sand cay gives players a first bridge objective.
        for (int x = -5; x <= 5; x++) {
            for (int z = -5; z <= 5; z++) {
                double distance = Math.hypot(x, z * 1.12);
                if (distance > 5) continue;
                place(world, x, 0, z, Material.GRASS_BLOCK);
                place(world, x, -1, z, Material.DIRT);
                for (int depth = 2; depth <= 6 - distance; depth++) {
                    place(world, x, -depth, z, Material.STONE);
                }
            }
        }
        place(world, 0, -5, 0, Material.BEDROCK);
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) {
                if (x*x + z*z > 5) continue;
                place(world, 20+x, -1, 7+z, Material.SANDSTONE);
                place(world, 20+x, 0, 7+z, Material.SAND);
            }
        }
        place(world, 20, 1, 7, Material.CACTUS);
        place(world, -3, 1, 1, Material.CORNFLOWER);
        place(world, -3, 1, 2, Material.OXEYE_DAISY);
        // Starter chest at (0, HUB_Y + 1, 2)
        Block chestBlock = world.getBlockAt(0, HUB_Y + 1, 2);
        chestBlock.setType(Material.CHEST, false);
        if (chestBlock.getState() instanceof Chest chest) {
            var inv = chest.getBlockInventory();
            inv.clear();
            inv.addItem(new ItemStack(Material.ICE, 2));
            inv.addItem(new ItemStack(Material.LAVA_BUCKET, 1));
            inv.addItem(new ItemStack(Material.OAK_SAPLING, 2));
            inv.addItem(new ItemStack(Material.BONE_MEAL, 4));
            inv.addItem(new ItemStack(Material.SUGAR_CANE, 1));
            inv.addItem(new ItemStack(Material.CACTUS, 1));
            inv.addItem(new ItemStack(Material.BREAD, 16));
            inv.addItem(new ItemStack(Material.RED_BED, 1));
        }

        enhanceSkyblockScenery(world);

        // Hologram
        Location label = new Location(world, 0.5, HUB_Y + 3.0, 2.5);
        clearNearbyHolograms(label, 3);
        spawnHolo(label, "§b§l☁️ SKYBLOCK");
        spawnHolo(label.clone().subtract(0, 0.35, 0), "§7Survive and expand your island!");
        world.getPersistentDataContainer().set(starterKey(), PersistentDataType.BYTE, (byte) 1);
    }

    private void enhanceSkyblockScenery(World world) {
        var key = new NamespacedKey(plugin, "skyblock_scenery_v3");
        if (world.getPersistentDataContainer().has(key)) return;
        boolean existing = world.getPersistentDataContainer().has(starterKey());
        if (!existing || world.getBlockAt(0, HUB_Y + 1, -1).getType() == Material.OAK_LOG) {
            for (int h = 1; h <= 5; h++) {
                Block trunk = world.getBlockAt(0, HUB_Y + h, -1);
                if (trunk.getType().isAir() || trunk.getType() == Material.OAK_LEAVES) {
                    trunk.setType(Material.OAK_LOG, false);
                }
            }
            for (int h = 4; h <= 6; h++) {
                int width = h == 4 ? 3 : h == 5 ? 2 : 1;
                for (int x = -width; x <= width; x++) {
                    for (int z = -width; z <= width; z++) {
                        if (Math.abs(x) + Math.abs(z) > width + 1) continue;
                        Block leaf = world.getBlockAt(x, HUB_Y + h, z - 1);
                        if (leaf.getType().isAir() || leaf.getType() == Material.OAK_LEAVES) {
                            var leaves = (org.bukkit.block.data.type.Leaves) Material.OAK_LEAVES.createBlockData();
                            leaves.setPersistent(true);
                            leaf.setBlockData(leaves, false);
                        }
                    }
                }
            }
        }
        // Add the rocky outcrop only where it fits without replacing an existing build.
        int cx = -18;
        int cz = -9;
        for (int x = -4; x <= 4; x++) {
            for (int z = -3; z <= 3; z++) {
                if (Math.hypot(x, z * 1.3) > 4) continue;
                for (int h = -5; h <= 1; h++) {
                    if (!world.getBlockAt(cx + x, HUB_Y + h, cz + z).getType().isAir()) {
                        world.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) 1);
                        return;
                    }
                }
            }
        }
        for (int x = -4; x <= 4; x++) {
            for (int z = -3; z <= 3; z++) {
                double radius = Math.hypot(x, z * 1.3);
                if (radius > 4) continue;
                place(world, cx + x, 0, cz + z, radius > 3 ? Material.STONE : Material.MOSS_BLOCK);
                for (int h = 1; h <= 5 - radius; h++) {
                    place(world, cx + x, -h, cz + z, h < 3 ? Material.COBBLESTONE : Material.ANDESITE);
                }
            }
        }
        place(world, cx, 1, cz, Material.FLOWERING_AZALEA);
        place(world, cx + 1, 1, cz + 1, Material.SWEET_BERRY_BUSH);
        place(world, cx - 1, 1, cz, Material.MOSS_CARPET);
        world.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) 1);
    }

    public void buildPvpArena() {
        buildPvpArena(false);
    }

    public void buildPvpArena(boolean force) {
        // The imported arena map (pvp world regions) replaced the procedural arena.
        getOrLoadWorld(PVP_WORLD);
    }
}
