package net.voidsmp.oasis;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.World;
import org.bukkit.configuration.Configuration;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.inventory.CraftingInventory;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;

/**
 * Keeps a separate inventory, ender chest, XP and health per realm group so loot cannot be carried between
 * Survival, OneBlock, Skyblock and the PvP arena. Worlds are mapped to groups in config.yml (profiles.groups);
 * a world that is not listed (such as a datapack structure dimension) uses profiles.default-group, or its own
 * group named after the world when that is empty. Transient groups (lobby, arena) always
 * start empty and are never saved.
 */
final class WorldProfiles implements Listener {

    static final String LOBBY = "lobby";
    static final String SURVIVAL = "survival";

    private static final Map<String, String> worldGroups = new HashMap<>();
    private static final Set<String> transientGroups = new HashSet<>();
    private static final Set<String> survivalGroups = new HashSet<>();
    private static String defaultGroup = SURVIVAL;

    private final JavaPlugin plugin;
    private final HubManager hub;
    private final File folder;
    /**
     * The group whose profile the player's current inventory belongs to, when it differs from the group of the
     * world they are in (a save or load failed). The next switch saves under this group instead.
     */
    private final Map<UUID, String> holding = new HashMap<>();
    private BiConsumer<Player, String> arrivalHook = (player, group) -> { };

    WorldProfiles(JavaPlugin plugin, HubManager hub) {
        this.plugin = plugin;
        this.hub = hub;
        this.folder = new File(plugin.getDataFolder(), "profiles");
        configure(plugin.getConfig());
    }

    private static void configure(Configuration config) {
        worldGroups.clear();
        transientGroups.clear();
        survivalGroups.clear();
        defaultGroup = config.getString("profiles.default-group", SURVIVAL).trim().toLowerCase(Locale.ROOT);
        ConfigurationSection groups = OasisCorePlugin.section(config, "profiles.groups");
        if (groups != null) {
            for (String group : groups.getKeys(false)) {
                for (String world : groups.getStringList(group)) {
                    worldGroups.put(world.toLowerCase(Locale.ROOT), group.toLowerCase(Locale.ROOT));
                }
            }
        }
        config.getStringList("profiles.transient").forEach(g -> transientGroups.add(g.toLowerCase(Locale.ROOT)));
        config.getStringList("profiles.survival-type").forEach(g -> survivalGroups.add(g.toLowerCase(Locale.ROOT)));
    }

    /** Called after a player's profile has been switched successfully, with the group they arrived in. */
    void onArrive(BiConsumer<Player, String> hook) {
        arrivalHook = hook;
    }

    static String group(World world) {
        String name = world.getName().toLowerCase(Locale.ROOT);
        String group = worldGroups.get(name);
        if (group == null) group = worldGroups.get(world.getKey().toString());
        if (group != null) return group;
        return defaultGroup.isEmpty() ? name : defaultGroup;
    }

    /** Whether survival rewards (daily items, bounties) apply in this world. */
    static boolean isSurvivalType(World world) {
        return world != null && survivalGroups.contains(group(world));
    }

    /** False while the player's inventory belongs to another realm because a profile could not be saved or loaded. */
    boolean settled(Player player) {
        String held = holding.get(player.getUniqueId());
        return held == null || held.equals(group(player.getWorld()));
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onWorldChange(PlayerChangedWorldEvent event) {
        Player player = event.getPlayer();
        UUID id = player.getUniqueId();
        String from = holding.getOrDefault(id, group(event.getFrom()));
        String to = group(player.getWorld());
        if (from.equals(to)) {
            holding.remove(id);
            return;
        }

        List<ItemStack> overflow = collectLooseItems(player);
        if (!transientGroups.contains(from) && !save(player, from, overflow)) {
            holding.put(id, from);
            overflow.forEach(item -> player.getWorld().dropItemNaturally(player.getLocation(), item));
            player.sendMessage(Component.text("Your " + from + " inventory could not be saved, so it stays with you. "
                    + "Please tell an admin.", NamedTextColor.RED));
            return;
        }

        if (transientGroups.contains(to)) {
            reset(player); // the arena hands out kits; nothing is carried into or out of it
        } else if (!load(player, to)) {
            // The old inventory is already saved, so keep it on the player rather than wiping it. Holding the old
            // group also stops the unreadable profile from being overwritten until an admin repairs it.
            if (transientGroups.contains(from)) reset(player);
            holding.put(id, from);
            player.sendMessage(Component.text("Your " + to + " inventory could not be loaded"
                    + (transientGroups.contains(from) ? "" : ", so you keep your " + from + " items")
                    + ". Please tell an admin.", NamedTextColor.RED));
            return;
        }
        holding.remove(id);
        arrivalHook.accept(player, to);
    }

    private File file(UUID id, String group) {
        return new File(new File(folder, group), id + ".yml");
    }

    /**
     * Closes the open inventory view and moves the cursor item and the 2x2 crafting grid into the inventory, so
     * nothing outside the saved slots crosses realms. Returns what did not fit.
     */
    private static List<ItemStack> collectLooseItems(Player player) {
        // Taken before closing, because closing places them back itself and drops what does not fit in the new world.
        List<ItemStack> loose = new ArrayList<>();
        ItemStack cursor = player.getItemOnCursor();
        if (!cursor.getType().isAir()) {
            loose.add(cursor.clone());
            player.setItemOnCursor(null);
        }
        InventoryView view = player.getOpenInventory();
        if (view.getTopInventory() instanceof CraftingInventory crafting) {
            for (ItemStack item : crafting.getMatrix()) {
                if (item != null && !item.getType().isAir()) loose.add(item.clone());
            }
            crafting.setMatrix(new ItemStack[crafting.getMatrix().length]);
            crafting.setResult(null);
        }
        player.closeInventory();
        if (loose.isEmpty()) return loose;
        return new ArrayList<>(player.getInventory().addItem(loose.toArray(ItemStack[]::new)).values());
    }

    private boolean save(Player player, String group, List<ItemStack> overflow) {
        YamlConfiguration yml = new YamlConfiguration();
        ItemStack[] contents = player.getInventory().getContents();
        for (int i = 0; i < contents.length; i++) {
            if (hub.isNavigator(contents[i])) contents[i] = null;
        }
        yml.set("inventory", Arrays.asList(contents));
        yml.set("enderchest", Arrays.asList(player.getEnderChest().getContents()));
        if (!overflow.isEmpty()) yml.set("overflow", overflow);
        yml.set("level", player.getLevel());
        yml.set("exp", (double) player.getExp());
        yml.set("health", player.getHealth());
        yml.set("food", player.getFoodLevel());
        yml.set("saturation", (double) player.getSaturation());
        yml.set("effects", List.copyOf(player.getActivePotionEffects()));

        Path target = file(player.getUniqueId(), group).toPath();
        Path temp = target.resolveSibling(target.getFileName() + ".tmp");
        Path backup = target.resolveSibling(target.getFileName() + ".bak");
        try {
            Files.createDirectories(target.getParent());
            Files.writeString(temp, yml.saveToString(), StandardCharsets.UTF_8);
            if (Files.exists(target)) Files.copy(target, backup, StandardCopyOption.REPLACE_EXISTING);
            try {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } catch (IOException error) {
            plugin.getLogger().severe("Could not save " + group + " profile of " + player.getName() + ": " + error);
            return false;
        }
    }

    private void reset(Player player) {
        player.getInventory().clear();
        player.getEnderChest().clear();
        player.setLevel(0);
        player.setExp(0f);
        player.setFoodLevel(20);
        player.setSaturation(5f);
        var maxHealth = player.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
        player.setHealth(maxHealth == null ? 20.0 : maxHealth.getValue());
        for (PotionEffect effect : player.getActivePotionEffects()) player.removePotionEffect(effect.getType());
    }

    /** Returns false, leaving the player untouched, when a profile exists but neither it nor its backup can be read. */
    private boolean load(Player player, String group) {
        File source = file(player.getUniqueId(), group);
        YamlConfiguration yml = null;
        if (source.exists()) {
            yml = read(source, player, group);
            if (yml == null) {
                File backup = new File(source.getPath() + ".bak");
                yml = backup.exists() ? read(backup, player, group) : null;
                if (yml == null) {
                    plugin.getLogger().severe("No readable " + group + " profile for " + player.getName()
                            + "; inventory left untouched. Repair " + source + " by hand.");
                    return false;
                }
                plugin.getLogger().severe("Loaded the backup " + group + " profile of " + player.getName() + " instead.");
            }
        }
        reset(player);
        if (yml == null) return true;

        PlayerInventory inventory = player.getInventory();
        inventory.setContents(toArray(yml.getList("inventory"), inventory.getSize()));
        player.getEnderChest().setContents(toArray(yml.getList("enderchest"), player.getEnderChest().getSize()));
        List<?> overflow = yml.getList("overflow");
        if (overflow != null) {
            for (Object o : overflow) {
                if (!(o instanceof ItemStack item)) continue;
                inventory.addItem(item).values().forEach(left -> player.getWorld().dropItemNaturally(player.getLocation(), left));
            }
        }
        player.setLevel(yml.getInt("level"));
        player.setExp((float) Math.max(0, Math.min(1, yml.getDouble("exp"))));
        var maxHealth = player.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
        double max = maxHealth == null ? 20.0 : maxHealth.getValue();
        double health = yml.getDouble("health", max);
        player.setHealth(Math.max(1.0, Math.min(max, health)));
        player.setFoodLevel(yml.getInt("food", 20));
        player.setSaturation((float) yml.getDouble("saturation", 5));
        List<?> effects = yml.getList("effects");
        if (effects != null) {
            for (Object o : effects) if (o instanceof PotionEffect effect) player.addPotionEffect(effect);
        }
        return true;
    }

    private YamlConfiguration read(File source, Player player, String group) {
        YamlConfiguration yml = new YamlConfiguration();
        try {
            yml.load(source);
            return yml;
        } catch (IOException | InvalidConfigurationException error) {
            plugin.getLogger().severe("Could not read " + group + " profile of " + player.getName() + " (" + source.getName() + "): " + error);
            return null;
        }
    }

    private static ItemStack[] toArray(List<?> list, int size) {
        ItemStack[] out = new ItemStack[size];
        if (list == null) return out;
        for (int i = 0; i < Math.min(size, list.size()); i++) {
            if (list.get(i) instanceof ItemStack item) out[i] = item;
        }
        return out;
    }
}
