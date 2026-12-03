package net.voidsmp.oasis;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Boss;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerAdvancementDoneEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Server levels and ranks. Players earn XP from playtime, monster and player kills, mining ores and advancements.
 * The level picks a rank shown before the name; reaching a rank pays money and can grant a permission perk.
 * All state lives in memory and is written to levels.yml every five minutes and on shutdown.
 */
final class Levels implements Listener, TabExecutor {

    static final int MAX_LEVEL = 100;
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.builder().character('&').hexColors().build();
    private static final Set<Material> ORES = EnumSet.of(
            Material.COAL_ORE, Material.DEEPSLATE_COAL_ORE, Material.IRON_ORE, Material.DEEPSLATE_IRON_ORE,
            Material.COPPER_ORE, Material.DEEPSLATE_COPPER_ORE, Material.GOLD_ORE, Material.DEEPSLATE_GOLD_ORE,
            Material.REDSTONE_ORE, Material.DEEPSLATE_REDSTONE_ORE, Material.LAPIS_ORE, Material.DEEPSLATE_LAPIS_ORE,
            Material.DIAMOND_ORE, Material.DEEPSLATE_DIAMOND_ORE, Material.EMERALD_ORE, Material.DEEPSLATE_EMERALD_ORE,
            Material.NETHER_QUARTZ_ORE, Material.NETHER_GOLD_ORE, Material.ANCIENT_DEBRIS);
    private static final Set<Material> RARE_ORES = EnumSet.of(
            Material.DIAMOND_ORE, Material.DEEPSLATE_DIAMOND_ORE, Material.EMERALD_ORE, Material.DEEPSLATE_EMERALD_ORE,
            Material.ANCIENT_DEBRIS);

    /** A rank starts at a level; a non-null perk permission is granted through LuckPerms when it is reached. */
    record Rank(int level, String name, String color, String perk) {
    }

    static final List<Rank> RANKS = List.of(
            new Rank(1, "Bronze", "&#cd7f32", null),
            new Rank(5, "Silver", "&#c0c7d0", null),
            new Rank(10, "Gold", "&#ffcc33", null),
            new Rank(20, "Platinum", "&#7fe8d8", "essentials.sethome.multiple.vip"),
            new Rank(30, "Diamond", "&#4fc3f7", null),
            new Rank(45, "Emerald", "&#3ddc84", "essentials.sethome.multiple.raja"),
            new Rank(60, "Master", "&#c77dff", null),
            new Rank(80, "Grandmaster", "&#ff4d6d", "essentials.sethome.multiple.samrat"),
            new Rank(100, "★ Legend", "&#ff9f1c&l", null));

    private final JavaPlugin plugin;
    private final File file;
    private final Map<UUID, Long> xp = new HashMap<>();
    private final Map<UUID, String> names = new HashMap<>();
    private final Consumer<Player> refreshName;
    private final Extras extras;
    private boolean dirty;

    Levels(JavaPlugin plugin, Extras extras, Consumer<Player> refreshName) {
        this.plugin = plugin;
        this.extras = extras;
        this.refreshName = refreshName;
        this.file = new File(plugin.getDataFolder(), "levels.yml");
        YamlConfiguration data = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection players = data.getConfigurationSection("players");
        if (players != null) {
            for (String key : players.getKeys(false)) {
                UUID id = UUID.fromString(key);
                xp.put(id, players.getLong(key + ".xp"));
                names.put(id, players.getString(key + ".name", key));
            }
        }
    }

    void enable() {
        Bukkit.getPluginManager().registerEvents(this, plugin);
        extras.onBossKill(this::addBoss);
        for (String name : List.of("level", "leveltop")) {
            var command = plugin.getCommand(name);
            if (command != null) {
                command.setExecutor(this);
                command.setTabCompleter(this);
            }
        }
        Bukkit.getScheduler().runTaskTimer(plugin, () -> Bukkit.getOnlinePlayers().forEach(p -> add(p, 2)), 1200L, 1200L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::save, 6000L, 6000L);
    }

    void save() {
        if (!dirty) {
            return;
        }
        YamlConfiguration data = new YamlConfiguration();
        xp.forEach((id, value) -> {
            data.set("players." + id + ".xp", value);
            data.set("players." + id + ".name", names.get(id));
        });
        try {
            data.save(file);
            dirty = false;
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save levels: " + e.getMessage());
        }
    }

    // ---------------------------------------------------------------- level math

    /** Total XP needed to reach a level: 25 * (level - 1) * level. */
    static long xpFor(int level) {
        return 25L * (level - 1) * level;
    }

    static int levelOf(long total) {
        int level = 1;
        while (level < MAX_LEVEL && total >= xpFor(level + 1)) {
            level++;
        }
        return level;
    }

    static Rank rankOf(int level) {
        Rank best = RANKS.get(0);
        for (Rank rank : RANKS) {
            if (level >= rank.level()) {
                best = rank;
            }
        }
        return best;
    }

    long xp(UUID id) {
        return xp.getOrDefault(id, 0L);
    }

    int level(UUID id) {
        return levelOf(xp.getOrDefault(id, 0L));
    }

    Component prefix(Player player) {
        Rank rank = rankOf(level(player.getUniqueId()));
        return LEGACY.deserialize("&8[" + rank.color() + rank.name() + "&8] ");
    }

    private void add(Player player, long amount) {
        UUID id = player.getUniqueId();
        int before = level(id);
        xp.merge(id, amount, Long::sum);
        names.put(id, player.getName());
        dirty = true;
        int after = level(id);
        if (after > before) {
            levelUp(player, before, after);
        }
    }

    private void levelUp(Player player, int before, int after) {
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.2f);
        player.sendActionBar(LEGACY.deserialize("&6&lLEVEL UP! &e" + before + " &7→ &a" + after));
        Rank oldRank = rankOf(before);
        Rank newRank = rankOf(after);
        if (newRank != oldRank) {
            int reward = newRank.level() * 100;
            extras.pay(player, reward);
            player.showTitle(Title.title(LEGACY.deserialize(newRank.color() + newRank.name()), LEGACY.deserialize("&7New rank! &a+" + extras.money(reward))));
            Bukkit.broadcast(LEGACY.deserialize("&6&l⬆ RANK UP &e" + player.getName() + " &7is now " + newRank.color() + newRank.name() + " &7(level " + after + ")!"));
            grantPerks(player);
        }
        refreshName.accept(player);
    }

    private void grantPerks(Player player) {
        int level = level(player.getUniqueId());
        for (Rank rank : RANKS) {
            if (rank.perk() != null && level >= rank.level() && !player.hasPermission(rank.perk())) {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "lp user " + player.getName() + " permission set " + rank.perk() + " true");
            }
        }
    }

    // ---------------------------------------------------------------- XP sources

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        names.put(event.getPlayer().getUniqueId(), event.getPlayer().getName());
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (event.getPlayer().isOnline()) {
                grantPerks(event.getPlayer());
            }
        }, 40L);
    }

    @EventHandler
    public void onEntityDeath(EntityDeathEvent event) {
        Player killer = event.getEntity().getKiller();
        if (killer == null || event.getEntity() instanceof Player) {
            return;
        }
        LivingEntity entity = event.getEntity();
        if (extras.isBoss(entity.getType())) {
            return; // paid through addBoss once the boss reward cooldown allows it
        }
        if (entity instanceof Boss) {
            add(killer, 500);
        } else if (entity instanceof Monster && !Extras.FARMED.contains(entity.getEntitySpawnReason())) {
            add(killer, 10);
        }
    }

    private void addBoss(Player killer, LivingEntity boss) {
        add(killer, boss instanceof Boss ? 500 : 10);
    }

    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player killer = event.getPlayer().getKiller();
        if (killer != null && !killer.equals(event.getPlayer()) && !PvpArena.isPvp(event.getPlayer().getWorld())) {
            add(killer, 100);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Material type = event.getBlock().getType();
        if (!ORES.contains(type) || event.getPlayer().getInventory().getItemInMainHand().containsEnchantment(Enchantment.SILK_TOUCH)) {
            return;
        }
        add(event.getPlayer(), RARE_ORES.contains(type) ? 25 : 3);
    }

    @EventHandler
    public void onAdvancement(PlayerAdvancementDoneEvent event) {
        if (event.getAdvancement().getDisplay() != null) {
            add(event.getPlayer(), 50);
        }
    }

    void addDaily(Player player) {
        add(player, 100);
    }

    // ---------------------------------------------------------------- commands

    private static String bar(long have, long need) {
        int filled = need <= 0 ? 20 : (int) Math.min(20, have * 20 / need);
        return "&a" + "|".repeat(filled) + "&8" + "|".repeat(20 - filled);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equals("leveltop")) {
            List<Map.Entry<UUID, Long>> top = new ArrayList<>(xp.entrySet());
            top.sort(Map.Entry.<UUID, Long>comparingByValue().reversed());
            sender.sendMessage(LEGACY.deserialize("&6&l--- Top Levels ---"));
            for (int i = 0; i < Math.min(10, top.size()); i++) {
                var e = top.get(i);
                int level = levelOf(e.getValue());
                Rank rank = rankOf(level);
                sender.sendMessage(LEGACY.deserialize("&e#" + (i + 1) + " &f" + names.getOrDefault(e.getKey(), "?") + " &7- level &a" + level + " " + rank.color() + rank.name()));
            }
            return true;
        }
        OfflinePlayer target;
        if (args.length > 0) {
            target = Bukkit.getPlayerExact(args[0]);
            if (target == null) {
                sender.sendMessage(LEGACY.deserialize("&cThat player is not online."));
                return true;
            }
        } else if (sender instanceof Player player) {
            target = player;
        } else {
            sender.sendMessage("Usage: /level <player>");
            return true;
        }
        long total = xp.getOrDefault(target.getUniqueId(), 0L);
        int level = levelOf(total);
        Rank rank = rankOf(level);
        sender.sendMessage(LEGACY.deserialize("&6&l" + target.getName() + " &7- " + rank.color() + rank.name() + " &7level &a" + level));
        if (level < MAX_LEVEL) {
            long from = xpFor(level);
            long to = xpFor(level + 1);
            sender.sendMessage(LEGACY.deserialize(bar(total - from, to - from) + " &7" + (total - from) + "/" + (to - from) + " XP"));
            Rank next = null;
            for (Rank r : RANKS) {
                if (r.level() > level) {
                    next = r;
                    break;
                }
            }
            if (next != null) {
                sender.sendMessage(LEGACY.deserialize("&7Next rank: " + next.color() + next.name() + " &7at level &a" + next.level()));
            }
        }
        sender.sendMessage(LEGACY.deserialize("&8XP: playtime, killing monsters and players, mining ores, advancements, /daily"));
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (command.getName().equals("level") && args.length == 1) {
            Bukkit.getOnlinePlayers().forEach(p -> out.add(p.getName()));
        }
        return out;
    }
}
