package net.voidsmp.oasis;

import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Manages player warps (/setwarp, /delwarp, /warp, /warps),
 * persistent storage in warps.yml, and an interactive paginated GUI.
 */
public final class WarpManager implements Listener {

    public static class PlayerWarp {
        private final String name;
        private final UUID ownerUuid;
        private final String ownerName;
        private final String worldName;
        private final double x, y, z;
        private final float yaw, pitch;
        private int visits;
        private final long createdAt;
        private Material icon;

        public PlayerWarp(String name, UUID ownerUuid, String ownerName, String worldName,
                          double x, double y, double z, float yaw, float pitch, int visits,
                          long createdAt, Material icon) {
            this.name = name;
            this.ownerUuid = ownerUuid;
            this.ownerName = ownerName;
            this.worldName = worldName;
            this.x = x;
            this.y = y;
            this.z = z;
            this.yaw = yaw;
            this.pitch = pitch;
            this.visits = visits;
            this.createdAt = createdAt;
            this.icon = (icon != null && icon.isItem() && icon != Material.AIR) ? icon : Material.ENDER_PEARL;
        }

        public String getName() { return name; }
        public UUID getOwnerUuid() { return ownerUuid; }
        public String getOwnerName() { return ownerName; }
        public String getWorldName() { return worldName; }
        public double getX() { return x; }
        public double getY() { return y; }
        public double getZ() { return z; }
        public float getYaw() { return yaw; }
        public float getPitch() { return pitch; }
        public int getVisits() { return visits; }
        public void incrementVisits() { this.visits++; }
        public long getCreatedAt() { return createdAt; }
        public Material getIcon() { return icon; }
        public void setIcon(Material icon) { this.icon = icon; }

        public Location toLocation() {
            World w = Bukkit.getWorld(worldName);
            if (w == null) return null;
            return new Location(w, x, y, z, yaw, pitch);
        }
    }

    private final JavaPlugin plugin;
    private final File warpsFile;
    private final Map<String, PlayerWarp> warps = new HashMap<>();

    public WarpManager(JavaPlugin plugin) {
        this.plugin = plugin;
        this.warpsFile = new File(plugin.getDataFolder(), "warps.yml");
    }

    public void enable() {
        loadWarps();
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    public void save() {
        saveWarps();
    }

    private void loadWarps() {
        warps.clear();
        if (!warpsFile.exists()) return;
        YamlConfiguration config = YamlConfiguration.loadConfiguration(warpsFile);
        ConfigurationSection sec = config.getConfigurationSection("warps");
        if (sec == null) return;

        for (String key : sec.getKeys(false)) {
            try {
                ConfigurationSection w = sec.getConfigurationSection(key);
                if (w == null) continue;
                String name = w.getString("name", key);
                UUID ownerUuid = UUID.fromString(w.getString("owner_uuid", UUID.randomUUID().toString()));
                String ownerName = w.getString("owner_name", "Unknown");
                String worldName = w.getString("world", "world");
                double x = w.getDouble("x");
                double y = w.getDouble("y");
                double z = w.getDouble("z");
                float yaw = (float) w.getDouble("yaw");
                float pitch = (float) w.getDouble("pitch");
                int visits = w.getInt("visits", 0);
                long createdAt = w.getLong("created_at", System.currentTimeMillis());
                Material icon = Material.matchMaterial(w.getString("icon", "ENDER_PEARL"));

                PlayerWarp warp = new PlayerWarp(name, ownerUuid, ownerName, worldName, x, y, z, yaw, pitch, visits, createdAt, icon);
                warps.put(name.toLowerCase(Locale.ROOT), warp);
            } catch (Exception ignored) { }
        }
    }

    private void saveWarps() {
        YamlConfiguration config = new YamlConfiguration();
        for (PlayerWarp w : warps.values()) {
            String path = "warps." + w.getName().toLowerCase(Locale.ROOT);
            config.set(path + ".name", w.getName());
            config.set(path + ".owner_uuid", w.getOwnerUuid().toString());
            config.set(path + ".owner_name", w.getOwnerName());
            config.set(path + ".world", w.getWorldName());
            config.set(path + ".x", w.getX());
            config.set(path + ".y", w.getY());
            config.set(path + ".z", w.getZ());
            config.set(path + ".yaw", w.getYaw());
            config.set(path + ".pitch", w.getPitch());
            config.set(path + ".visits", w.getVisits());
            config.set(path + ".created_at", w.getCreatedAt());
            config.set(path + ".icon", w.getIcon().name());
        }
        try {
            config.save(warpsFile);
        } catch (Exception ignored) { }
    }

    public List<PlayerWarp> getAllWarps() {
        List<PlayerWarp> list = new ArrayList<>(warps.values());
        list.sort(Comparator.comparingInt(PlayerWarp::getVisits).reversed()
                .thenComparing(PlayerWarp::getName, String.CASE_INSENSITIVE_ORDER));
        return list;
    }

    public List<PlayerWarp> getWarpsByPlayer(UUID uuid) {
        List<PlayerWarp> list = new ArrayList<>();
        for (PlayerWarp w : warps.values()) {
            if (w.getOwnerUuid().equals(uuid)) list.add(w);
        }
        list.sort(Comparator.comparing(PlayerWarp::getName, String.CASE_INSENSITIVE_ORDER));
        return list;
    }

    public PlayerWarp getWarp(String name) {
        return warps.get(name.toLowerCase(Locale.ROOT));
    }

    public boolean createWarp(Player player, String name) {
        String key = name.toLowerCase(Locale.ROOT);
        if (!key.matches("^[a-zA-Z0-9_-]{2,16}$")) {
            player.sendMessage(Component.text("❌ Warp name must be 2-16 alphanumeric characters (letters, numbers, -, _).", NamedTextColor.RED));
            return false;
        }

        PlayerWarp existing = warps.get(key);
        if (existing != null && !existing.getOwnerUuid().equals(player.getUniqueId()) && !player.isOp()) {
            player.sendMessage(Component.text("❌ A warp named '" + existing.getName() + "' already exists by " + existing.getOwnerName() + "!", NamedTextColor.RED));
            return false;
        }

        // Check warp limit (OP = unlimited, VIP = 6, default = 3)
        int limit = player.isOp() ? 999 : (player.hasPermission("oasis.warps.vip") ? 6 : 3);
        if (existing == null && getWarpsByPlayer(player.getUniqueId()).size() >= limit) {
            player.sendMessage(Component.text("❌ You have reached your warp limit (" + limit + " warps). Delete one with /delwarp <name> first!", NamedTextColor.RED));
            return false;
        }

        Location loc = player.getLocation();
        if (loc.getWorld() == null) {
            player.sendMessage(Component.text("❌ Cannot set warp here.", NamedTextColor.RED));
            return false;
        }

        // Determine icon based on item in hand, or block below, or default
        Material icon = Material.ENDER_PEARL;
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (hand.getType() != Material.AIR && hand.getType().isItem()) {
            icon = hand.getType();
        } else {
            Material below = loc.clone().subtract(0, 1, 0).getBlock().getType();
            if (below.isItem() && below != Material.AIR) {
                icon = below;
            }
        }

        PlayerWarp warp = new PlayerWarp(
                name,
                player.getUniqueId(),
                player.getName(),
                loc.getWorld().getName(),
                loc.getX(),
                loc.getY(),
                loc.getZ(),
                loc.getYaw(),
                loc.getPitch(),
                existing != null ? existing.getVisits() : 0,
                existing != null ? existing.getCreatedAt() : System.currentTimeMillis(),
                icon
        );

        warps.put(key, warp);
        saveWarps();

        player.playSound(loc, Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.2f);
        player.sendMessage(Component.text("✔ Warp '", NamedTextColor.GREEN)
                .append(Component.text(name, NamedTextColor.GOLD, TextDecoration.BOLD))
                .append(Component.text("' has been successfully set! Open ", NamedTextColor.GREEN))
                .append(Component.text("/warps", NamedTextColor.YELLOW, TextDecoration.UNDERLINED))
                .append(Component.text(" to view it.", NamedTextColor.GREEN)));
        return true;
    }

    public boolean deleteWarp(Player player, String name) {
        String key = name.toLowerCase(Locale.ROOT);
        PlayerWarp warp = warps.get(key);
        if (warp == null) {
            player.sendMessage(Component.text("❌ Warp '" + name + "' does not exist.", NamedTextColor.RED));
            return false;
        }

        if (!warp.getOwnerUuid().equals(player.getUniqueId()) && !player.isOp() && !player.hasPermission("oasis.admin")) {
            player.sendMessage(Component.text("❌ You do not own this warp! (Owner: " + warp.getOwnerName() + ")", NamedTextColor.RED));
            return false;
        }

        warps.remove(key);
        saveWarps();

        player.playSound(player.getLocation(), Sound.BLOCK_ANVIL_BREAK, 0.6f, 1.2f);
        player.sendMessage(Component.text("✔ Warp '", NamedTextColor.RED)
                .append(Component.text(warp.getName(), NamedTextColor.GOLD, TextDecoration.BOLD))
                .append(Component.text("' has been deleted.", NamedTextColor.RED)));
        return true;
    }

    public boolean teleportToWarp(Player player, String name) {
        PlayerWarp warp = getWarp(name);
        if (warp == null) {
            player.sendMessage(Component.text("❌ Warp '" + name + "' does not exist. Use /warps to browse all warps!", NamedTextColor.RED));
            return false;
        }

        Location loc = warp.toLocation();
        if (loc == null || loc.getWorld() == null) {
            player.sendMessage(Component.text("❌ World for warp '" + warp.getName() + "' is currently unloaded.", NamedTextColor.RED));
            return false;
        }

        warp.incrementVisits();
        saveWarps();

        player.teleport(loc);
        player.playSound(loc, Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 1f);
        player.showTitle(Title.title(
                Component.text(warp.getName(), NamedTextColor.GOLD, TextDecoration.BOLD),
                Component.text("Warp by " + warp.getOwnerName(), NamedTextColor.YELLOW)
        ));
        player.sendMessage(Component.text("✔ Teleported to warp '", NamedTextColor.GREEN)
                .append(Component.text(warp.getName(), NamedTextColor.GOLD, TextDecoration.BOLD))
                .append(Component.text("' (Owner: " + warp.getOwnerName() + ").", NamedTextColor.GREEN)));
        return true;
    }

    // --- Warp GUI ---

    public static class WarpsGuiHolder implements InventoryHolder {
        private final int page;
        private final boolean myWarpsOnly;
        private final Map<Integer, PlayerWarp> slotToWarp = new HashMap<>();

        public WarpsGuiHolder(int page, boolean myWarpsOnly) {
            this.page = page;
            this.myWarpsOnly = myWarpsOnly;
        }

        @Override
        public Inventory getInventory() { return null; }
        public int getPage() { return page; }
        public boolean isMyWarpsOnly() { return myWarpsOnly; }
        public void setSlotWarp(int slot, PlayerWarp warp) { slotToWarp.put(slot, warp); }
        public PlayerWarp getWarpAt(int slot) { return slotToWarp.get(slot); }
    }

    public void openWarpsGui(Player player, int page, boolean myWarpsOnly) {
        List<PlayerWarp> all = myWarpsOnly ? getWarpsByPlayer(player.getUniqueId()) : getAllWarps();
        int pageSize = 45;
        int totalPages = Math.max(1, (int) Math.ceil((double) all.size() / pageSize));
        if (page < 1) page = 1;
        if (page > totalPages) page = totalPages;

        WarpsGuiHolder holder = new WarpsGuiHolder(page, myWarpsOnly);
        String titleText = myWarpsOnly ? "📍 My Warps (Page " + page + "/" + totalPages + ")"
                                      : "🌍 Player Warps (Page " + page + "/" + totalPages + ")";
        Inventory inv = Bukkit.createInventory(holder, 54, Component.text(titleText, NamedTextColor.DARK_AQUA, TextDecoration.BOLD));

        int startIndex = (page - 1) * pageSize;
        int endIndex = Math.min(startIndex + pageSize, all.size());

        for (int i = startIndex; i < endIndex; i++) {
            PlayerWarp w = all.get(i);
            int slot = i - startIndex;
            holder.setSlotWarp(slot, w);

            ItemStack item = new ItemStack(w.getIcon());
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                meta.displayName(Component.text("✦ " + w.getName() + " ✦", NamedTextColor.GOLD, TextDecoration.BOLD));
                List<Component> lore = new ArrayList<>();
                lore.add(Component.text("Created by: ", NamedTextColor.GRAY)
                        .append(Component.text(w.getOwnerName(), NamedTextColor.YELLOW)));
                lore.add(Component.text("Dimension: ", NamedTextColor.GRAY)
                        .append(Component.text(formatWorldName(w.getWorldName()), NamedTextColor.AQUA)));
                lore.add(Component.text("Location: ", NamedTextColor.GRAY)
                        .append(Component.text(String.format("X: %.0f, Y: %.0f, Z: %.0f", w.getX(), w.getY(), w.getZ()), NamedTextColor.WHITE)));
                lore.add(Component.text("Visits: ", NamedTextColor.GRAY)
                        .append(Component.text(w.getVisits() + " views", NamedTextColor.GREEN)));
                lore.add(Component.empty());
                lore.add(Component.text("▶ Left-Click to Teleport!", NamedTextColor.YELLOW, TextDecoration.BOLD));

                if (w.getOwnerUuid().equals(player.getUniqueId()) || player.isOp()) {
                    lore.add(Component.text("▶ Right-Click to Delete", NamedTextColor.RED));
                }

                meta.lore(lore);
                item.setItemMeta(meta);
            }
            inv.setItem(slot, item);
        }

        // Navigation bottom row (Row 6: Slots 45-53)
        ItemStack filler = makeItem(Material.GRAY_STAINED_GLASS_PANE, " ", List.of());
        for (int c = 45; c <= 53; c++) {
            inv.setItem(c, filler);
        }

        if (page > 1) {
            inv.setItem(45, makeItem(Material.ARROW, "⬅ Previous Page", List.of("§7Go to page " + (page - 1))));
        }

        if (myWarpsOnly) {
            inv.setItem(48, makeItem(Material.COMPASS, "🌐 View All Warps", List.of("§7Switch to view warps from all players.")));
        } else {
            inv.setItem(48, makeItem(Material.NAME_TAG, "📍 View My Warps", List.of("§7Filter to show only your created warps.", "§7You have §e" + getWarpsByPlayer(player.getUniqueId()).size() + "§7 warps.")));
        }

        inv.setItem(49, makeItem(Material.BOOK, "ℹ How to Create a Warp", List.of(
                "§7Stand where you want your warp and type:",
                "§e/setwarp <name>",
                "§7To delete one of your warps:",
                "§c/delwarp <name>",
                "",
                "§7Limit: §e" + (player.isOp() ? "Unlimited" : "3 warps per player")
        )));

        inv.setItem(50, makeItem(Material.BARRIER, "✖ Close Menu", List.of("§7Click to exit.")));

        if (page < totalPages) {
            inv.setItem(53, makeItem(Material.ARROW, "➡ Next Page", List.of("§7Go to page " + (page + 1))));
        }

        player.openInventory(inv);
        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.0f);
    }

    private String formatWorldName(String w) {
        if (w.equalsIgnoreCase("world")) return "Survival SMP";
        if (w.equalsIgnoreCase("lobby")) return "Lobby Citadel";
        if (w.equalsIgnoreCase("oneblock")) return "OneBlock";
        if (w.equalsIgnoreCase("skyblock")) return "Skyblock";
        if (w.equalsIgnoreCase("pvp")) return "PvP Arena";
        if (w.equalsIgnoreCase("world_nether")) return "The Nether";
        if (w.equalsIgnoreCase("world_the_end")) return "The End";
        return w;
    }

    private ItemStack makeItem(Material mat, String name, List<String> lore) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(Component.text(name, NamedTextColor.GOLD, TextDecoration.BOLD));
            meta.lore(lore.stream().map(Component::text).toList());
            item.setItemMeta(meta);
        }
        return item;
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (event.getInventory().getHolder() instanceof WarpsGuiHolder holder) {
            event.setCancelled(true);
            if (!(event.getWhoClicked() instanceof Player player)) return;
            int slot = event.getRawSlot();
            if (slot < 0 || slot >= 54) return;

            // Navigation clicks
            if (slot == 45 && holder.getPage() > 1) {
                openWarpsGui(player, holder.getPage() - 1, holder.isMyWarpsOnly());
                return;
            }
            if (slot == 53) {
                openWarpsGui(player, holder.getPage() + 1, holder.isMyWarpsOnly());
                return;
            }
            if (slot == 48) {
                openWarpsGui(player, 1, !holder.isMyWarpsOnly());
                return;
            }
            if (slot == 50) {
                player.closeInventory();
                return;
            }

            // Warp item click
            PlayerWarp warp = holder.getWarpAt(slot);
            if (warp != null) {
                if (event.getClick() == ClickType.RIGHT || event.getClick() == ClickType.SHIFT_RIGHT) {
                    // Delete warp
                    if (warp.getOwnerUuid().equals(player.getUniqueId()) || player.isOp()) {
                        deleteWarp(player, warp.getName());
                        openWarpsGui(player, holder.getPage(), holder.isMyWarpsOnly());
                    } else {
                        player.sendMessage(Component.text("❌ You do not own this warp!", NamedTextColor.RED));
                    }
                } else {
                    // Teleport to warp
                    player.closeInventory();
                    teleportToWarp(player, warp.getName());
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCommandPreprocess(PlayerCommandPreprocessEvent event) {
        String msg = event.getMessage().trim();
        if (msg.isEmpty()) return;

        String[] parts = msg.split("\\s+");
        String cmd = parts[0].toLowerCase(Locale.ROOT);
        Player player = event.getPlayer();

        if (cmd.equals("/warps") || cmd.equals("/pwarp") || cmd.equals("/pwarps")) {
            event.setCancelled(true);
            openWarpsGui(player, 1, false);
            return;
        }

        if (cmd.equals("/warp")) {
            if (parts.length == 1) {
                event.setCancelled(true);
                openWarpsGui(player, 1, false);
                return;
            }
            if (parts.length >= 2) {
                String sub = parts[1].toLowerCase(Locale.ROOT);
                if (sub.equals("gui") || sub.equals("menu") || sub.equals("list")) {
                    event.setCancelled(true);
                    openWarpsGui(player, 1, false);
                    return;
                }
                if (sub.equals("set") && parts.length >= 3) {
                    event.setCancelled(true);
                    createWarp(player, parts[2]);
                    return;
                }
                if ((sub.equals("del") || sub.equals("delete") || sub.equals("remove")) && parts.length >= 3) {
                    event.setCancelled(true);
                    deleteWarp(player, parts[2]);
                    return;
                }
                // Check if our custom warp exists with this name!
                if (warps.containsKey(sub)) {
                    event.setCancelled(true);
                    teleportToWarp(player, sub);
                    return;
                }
            }
        }

        if (cmd.equals("/setwarp") || cmd.equals("/pwarpset") || cmd.equals("/createwarp")) {
            event.setCancelled(true);
            if (parts.length < 2) {
                player.sendMessage(Component.text("Usage: /setwarp <name>", NamedTextColor.YELLOW));
                return;
            }
            createWarp(player, parts[1]);
            return;
        }

        if (cmd.equals("/delwarp") || cmd.equals("/pwarpdel") || cmd.equals("/deletewarp") || cmd.equals("/removewarp")) {
            event.setCancelled(true);
            if (parts.length < 2) {
                player.sendMessage(Component.text("Usage: /delwarp <name>", NamedTextColor.YELLOW));
                return;
            }
            deleteWarp(player, parts[1]);
        }
    }
}
