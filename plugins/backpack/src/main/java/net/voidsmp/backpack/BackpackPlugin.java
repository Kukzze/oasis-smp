package net.voidsmp.backpack;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;

/** Gives every player a persistent 54-slot backpack stored per UUID under plugins/Backpack/data. */
public final class BackpackPlugin extends JavaPlugin implements Listener, CommandExecutor {

    private static final int SIZE = 54;
    private final Map<UUID, Inventory> open = new HashMap<>();
    /** Backpacks changed since their last save; written every 30 seconds so a crash loses at most that window. */
    private final Set<UUID> dirty = new HashSet<>();
    private File dataDir;
    private boolean dropOnDeath;

    /** Marks inventories that belong to this plugin. */
    private static final class Holder implements InventoryHolder {
        private final UUID owner;
        private Inventory inventory;

        Holder(UUID owner) {
            this.owner = owner;
        }

        @Override
        public @NotNull Inventory getInventory() {
            return inventory;
        }
    }

    @Override
    public void onEnable() {
        saveDefaultConfig();
        dropOnDeath = getConfig().getBoolean("drop-on-death", false);
        dataDir = new File(getDataFolder(), "data");
        if (!dataDir.isDirectory() && !dataDir.mkdirs()) {
            getLogger().severe("Could not create " + dataDir);
        }
        Bukkit.getPluginManager().registerEvents(this, this);
        var command = getCommand("backpack");
        if (command != null) {
            command.setExecutor(this);
        }
        Bukkit.getScheduler().runTaskTimer(this, this::saveDirty, 600L, 600L);
    }

    @Override
    public void onDisable() {
        for (Player player : List.copyOf(Bukkit.getOnlinePlayers())) {
            if (player.getOpenInventory().getTopInventory().getHolder(false) instanceof Holder) {
                player.closeInventory();
            }
        }
        for (Map.Entry<UUID, Inventory> entry : Map.copyOf(open).entrySet()) {
            save(entry.getKey(), entry.getValue());
        }
        open.clear();
        dirty.clear();
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Only players have a backpack.");
            return true;
        }
        player.openInventory(open.computeIfAbsent(player.getUniqueId(), this::load));
        player.playSound(player.getLocation(), Sound.ITEM_ARMOR_EQUIP_LEATHER, 1f, 1f);
        return true;
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (event.getInventory().getHolder(false) instanceof Holder holder) {
            save(holder.owner, event.getInventory());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        if (event.getInventory().getHolder(false) instanceof Holder holder) {
            dirty.add(holder.owner);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder(false) instanceof Holder holder) {
            dirty.add(holder.owner);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDeath(PlayerDeathEvent event) {
        // keep-inventory deaths keep the backpack too, matching the main inventory
        if (!dropOnDeath || event.getKeepInventory()) {
            return;
        }
        UUID owner = event.getEntity().getUniqueId();
        Inventory inventory = open.computeIfAbsent(owner, this::load);
        for (ItemStack item : inventory.getContents()) {
            if (item != null && !item.isEmpty()) {
                event.getDrops().add(item);
            }
        }
        inventory.clear();
        save(owner, inventory);
    }

    private void saveDirty() {
        for (UUID owner : List.copyOf(dirty)) {
            Inventory inventory = open.get(owner);
            if (inventory != null) {
                save(owner, inventory);
            }
        }
        dirty.clear();
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Inventory inventory = open.remove(event.getPlayer().getUniqueId());
        if (inventory != null) {
            save(event.getPlayer().getUniqueId(), inventory);
        }
        dirty.remove(event.getPlayer().getUniqueId());
    }

    private Inventory load(UUID owner) {
        Holder holder = new Holder(owner);
        Inventory inventory = Bukkit.createInventory(holder, SIZE, Component.text("Backpack", NamedTextColor.DARK_AQUA));
        holder.inventory = inventory;
        File file = file(owner);
        if (file.isFile()) {
            YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
            for (int slot = 0; slot < SIZE; slot++) {
                ItemStack item = yaml.getItemStack("slot." + slot);
                if (item != null) {
                    inventory.setItem(slot, item);
                }
            }
        }
        return inventory;
    }

    private void save(UUID owner, Inventory inventory) {
        YamlConfiguration yaml = new YamlConfiguration();
        for (int slot = 0; slot < SIZE; slot++) {
            ItemStack item = inventory.getItem(slot);
            if (item != null && !item.isEmpty()) {
                yaml.set("slot." + slot, item);
            }
        }
        dirty.remove(owner);
        File file = file(owner);
        File temp = new File(dataDir, owner + ".yml.tmp");
        try {
            Files.writeString(temp.toPath(), yaml.saveToString(), StandardCharsets.UTF_8);
            try {
                Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException e) {
                // some file systems (and Windows while the target is being read) refuse an atomic replace
                Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            getLogger().log(Level.SEVERE, "Failed to save backpack for " + owner, e);
        }
    }

    private File file(UUID owner) {
        return new File(dataDir, owner + ".yml");
    }
}
