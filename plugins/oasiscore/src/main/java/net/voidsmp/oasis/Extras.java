package net.voidsmp.oasis;

import java.io.File;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BiConsumer;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.title.Title;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Economy extras: /daily login rewards with a streak, /bounty on players, money for monster kills, an hourly
 * playtime reward for active players, player heads dropped on PvP kills, and a welcome title on first join plus a
 * starter kit on the first visit to Survival.
 */
final class Extras implements Listener, TabExecutor {

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacyAmpersand();
    private static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");
    /** Spawn reasons of mobs that players can farm without effort; they pay nothing. */
    static final Set<SpawnReason> FARMED = EnumSet.of(
            SpawnReason.SPAWNER, SpawnReason.TRIAL_SPAWNER, SpawnReason.SPAWNER_EGG, SpawnReason.SLIME_SPLIT);
    private static final Material[] DAILY_ITEMS = {
        Material.DIAMOND, Material.GOLDEN_APPLE, Material.EXPERIENCE_BOTTLE, Material.IRON_INGOT, Material.EMERALD,
        Material.ENDER_PEARL, Material.COOKED_BEEF, Material.GOLD_INGOT,
    };
    private static final int[] DAILY_AMOUNTS = {2, 2, 16, 16, 8, 4, 16, 8};

    private final JavaPlugin plugin;
    private final File file;
    private final YamlConfiguration data;
    private final Map<UUID, Integer> minutesOnline = new HashMap<>();
    @SuppressWarnings("deprecation") // the classic Vault API keeps compatibility with both Vault and VaultUnlocked
    private Economy economy;
    private java.util.function.Consumer<Player> dailyHook = p -> { };
    private BiConsumer<Player, LivingEntity> bossHook = (p, boss) -> { };
    private final int dailyBase;
    private final int dailyStreakBonus;
    private final int monsterReward;
    private final Map<EntityType, Integer> bossRewards;
    private final Map<EntityType, Integer> eliteRewards;
    private final long bossCooldownMillis;
    private final int hourlyReward;
    private final Duration idleLimit;
    private final int minBounty;
    private final boolean sameAddressCheck;

    Extras(JavaPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "extras.yml");
        this.data = YamlConfiguration.loadConfiguration(file);
        var config = plugin.getConfig();
        dailyBase = config.getInt("daily-reward", 250);
        dailyStreakBonus = config.getInt("daily-streak-bonus", 50);
        monsterReward = config.getInt("monster-kill-reward", 5);
        bossRewards = rewards(OasisCorePlugin.section(config, "boss-rewards"));
        eliteRewards = rewards(OasisCorePlugin.section(config, "elite-rewards"));
        bossCooldownMillis = Math.max(0, config.getLong("boss-reward-cooldown-hours", 6)) * 3_600_000L;
        hourlyReward = config.getInt("hourly-playtime-reward", 100);
        idleLimit = Duration.ofMinutes(Math.max(1, config.getInt("playtime-idle-minutes", 5)));
        minBounty = config.getInt("minimum-bounty", 100);
        sameAddressCheck = config.getBoolean("bounty-same-address-check", true);
    }

    private Map<EntityType, Integer> rewards(ConfigurationSection section) {
        Map<EntityType, Integer> out = new EnumMap<>(EntityType.class);
        if (section == null) {
            return out;
        }
        for (String key : section.getKeys(false)) {
            try {
                out.put(EntityType.valueOf(key.toUpperCase(Locale.ROOT)), section.getInt(key));
            } catch (IllegalArgumentException e) {
                plugin.getLogger().warning("Unknown mob in " + section.getName() + ": " + key);
            }
        }
        return out;
    }

    void onDaily(java.util.function.Consumer<Player> hook) {
        dailyHook = hook;
    }

    /** Called for boss kills that passed the per-player cooldown. */
    void onBossKill(BiConsumer<Player, LivingEntity> hook) {
        bossHook = hook;
    }

    /** Whether kills of this mob are handled by the boss reward cooldown. */
    boolean isBoss(EntityType type) {
        return bossRewards.containsKey(type);
    }

    @SuppressWarnings("deprecation")
    void enable() {
        RegisteredServiceProvider<Economy> provider = Bukkit.getServicesManager().getRegistration(Economy.class);
        economy = provider == null ? null : provider.getProvider();
        if (economy == null) {
            plugin.getLogger().warning("No Vault economy found; money rewards are disabled.");
        }
        Bukkit.getPluginManager().registerEvents(this, plugin);
        for (String name : List.of("daily", "bounty")) {
            var command = plugin.getCommand(name);
            if (command != null) {
                command.setExecutor(this);
                command.setTabCompleter(this);
            }
        }
        Bukkit.getScheduler().runTaskTimer(plugin, this::minuteTick, 1200L, 1200L);
        List<String> tips = plugin.getConfig().getStringList("tips");
        if (!tips.isEmpty()) {
            Bukkit.getScheduler().runTaskTimer(plugin, () -> {
                if (!Bukkit.getOnlinePlayers().isEmpty()) {
                    Bukkit.broadcast(LEGACY.deserialize("&6&lTIP &7" + tips.get(ThreadLocalRandom.current().nextInt(tips.size()))));
                }
            }, 18000L, 18000L);
        }
    }

    void save() {
        try {
            data.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save extras: " + e.getMessage());
        }
    }

    void pay(OfflinePlayer player, double amount) {
        if (economy != null && amount > 0) {
            economy.depositPlayer(player, amount);
        }
    }

    double balance(OfflinePlayer player) {
        return economy == null ? 0 : economy.getBalance(player);
    }

    String money(double amount) {
        return economy == null ? "$" + (long) amount : economy.format(amount);
    }

    private static void msg(CommandSender to, String legacy) {
        to.sendMessage(LEGACY.deserialize(legacy));
    }

    // ---------------------------------------------------------------- playtime and join

    private void minuteTick() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getIdleDuration().compareTo(idleLimit) > 0) {
                continue; // AFK minutes do not count toward the hourly reward
            }
            int minutes = minutesOnline.merge(player.getUniqueId(), 1, Integer::sum);
            if (minutes % 60 == 0 && hourlyReward > 0) {
                pay(player, hourlyReward);
                msg(player, "&a+" + money(hourlyReward) + " &7for playing an hour. Thanks for being here!");
            }
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        minutesOnline.put(player.getUniqueId(), 0);
        if (!player.hasPlayedBefore()) {
            int number = Bukkit.getOfflinePlayers().length;
            Bukkit.broadcast(LEGACY.deserialize("&6&l✦ &eWelcome &f" + player.getName() + " &eto Gamer's Oasis SMP! &7(player #" + number + ")"));
            // New players start in the lobby, which keeps no items, so the kit waits for their first Survival visit.
            data.set("starter-kit." + player.getUniqueId(), true);
            save();
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!player.isOnline()) {
                    return;
                }
                player.showTitle(Title.title(LEGACY.deserialize("&6&lGAMER'S OASIS"), LEGACY.deserialize("&eWelcome, " + player.getName() + "!")));
                if (WorldProfiles.SURVIVAL.equals(WorldProfiles.group(player.getWorld()))) {
                    giveStarterKit(player);
                } else {
                    msg(player, "&7Your &6starter kit &7is waiting for you in &aSurvival&7. Use &e/survival &7or the navigator.");
                }
            }, 60L);
        }
        if (canClaimDaily(player.getUniqueId())) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> msg(player, "&e&l/daily &7reward is ready to collect!"), 100L);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        minutesOnline.remove(event.getPlayer().getUniqueId());
    }

    /** Called after a player's realm profile has been switched. */
    void arrived(Player player, String group) {
        if (WorldProfiles.SURVIVAL.equals(group)) {
            giveStarterKit(player);
        }
    }

    private void giveStarterKit(Player player) {
        String key = "starter-kit." + player.getUniqueId();
        if (!data.getBoolean(key)) {
            return;
        }
        data.set(key, null);
        save();
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "kit starter " + player.getName());
        msg(player, "&7Starter kit received. Claim land with the &6golden shovel&7, use &e/daily &7every day, &e/shop &7to trade and &e/titles &7for a title.");
    }

    // ---------------------------------------------------------------- kills

    @EventHandler
    public void onEntityDeath(EntityDeathEvent event) {
        Player killer = event.getEntity().getKiller();
        if (killer == null || event.getEntity() instanceof Player) {
            return;
        }
        LivingEntity entity = event.getEntity();
        Integer boss = bossRewards.get(entity.getType());
        if (boss != null && !bossReady(killer, entity.getType())) {
            return;
        }
        SpawnReason reason = entity.getEntitySpawnReason();
        boolean farmed = FARMED.contains(reason);
        Integer elite = eliteRewards.get(entity.getType());
        int reward;
        if (boss != null) {
            reward = boss;
            bossHook.accept(killer, entity);
        } else if (elite != null && !farmed && reason != SpawnReason.RAID) {
            reward = elite;
        } else {
            reward = entity instanceof Monster && !farmed ? monsterReward : 0;
        }
        if (reward > 0) {
            pay(killer, reward);
            killer.sendActionBar(LEGACY.deserialize("&a+" + money(reward)));
            if (boss != null && reward >= 500) {
                Bukkit.broadcast(LEGACY.deserialize("&6&l⚔ &e" + killer.getName() + " &7defeated a &c" + event.getEntityType().name().replace('_', ' ').toLowerCase() + " &7and earned &a" + money(reward) + "&7!"));
            }
        }
    }

    /** Starts the cooldown and returns true when this player may be paid for this boss type again. */
    private boolean bossReady(Player killer, EntityType type) {
        String key = "boss-cooldowns." + killer.getUniqueId() + "." + type.name().toLowerCase(Locale.ROOT);
        long now = System.currentTimeMillis();
        long left = data.getLong(key, 0) + bossCooldownMillis - now;
        if (data.contains(key) && left > 0) {
            long minutes = Math.max(1, left / 60_000L);
            killer.sendActionBar(LEGACY.deserialize("&7Boss reward ready again in &e" + (minutes / 60) + "h " + (minutes % 60) + "m"));
            return false;
        }
        data.set(key, now);
        save();
        return true;
    }

    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player victim = event.getPlayer();
        Player killer = victim.getKiller();
        if (killer == null || killer.equals(victim)) {
            return;
        }
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        if (head.getItemMeta() instanceof SkullMeta meta) {
            meta.setPlayerProfile(victim.getPlayerProfile());
            meta.customName(LEGACY.deserialize("&e" + victim.getName() + "'s Head"));
            meta.lore(List.of(LEGACY.deserialize("&7Slain by " + killer.getName())));
            head.setItemMeta(meta);
        }
        event.getDrops().add(head);

        String key = "bounties." + victim.getUniqueId();
        double bounty = data.getDouble(key, 0);
        if (bounty > 0 && WorldProfiles.isSurvivalType(victim.getWorld()) && !sameAddress(killer, victim)) {
            data.set(key, null);
            save();
            pay(killer, bounty);
            Bukkit.broadcast(LEGACY.deserialize("&c&l☠ BOUNTY &e" + killer.getName() + " &7claimed the &a" + money(bounty) + " &7bounty on &e" + victim.getName() + "&7!"));
        }
    }

    /** Two accounts on one connection could feed each other bounties. Loopback means a tunnel, not a household. */
    private boolean sameAddress(Player a, Player b) {
        if (!sameAddressCheck) {
            return false;
        }
        InetSocketAddress first = a.getAddress();
        InetSocketAddress second = b.getAddress();
        if (first == null || second == null || first.getAddress() == null || first.getAddress().isLoopbackAddress()) {
            return false;
        }
        return first.getHostString().equals(second.getHostString());
    }

    // ---------------------------------------------------------------- daily

    /** The stored date, or null when it is missing or unreadable (which then counts as never claimed). */
    private LocalDate lastDaily(UUID id) {
        String last = data.getString("daily." + id + ".last");
        if (last == null) {
            return null;
        }
        try {
            return LocalDate.parse(last);
        } catch (DateTimeParseException e) {
            plugin.getLogger().warning("Resetting unreadable daily date '" + last + "' of " + id);
            data.set("daily." + id + ".last", null);
            return null;
        }
    }

    private boolean canClaimDaily(UUID id) {
        LocalDate last = lastDaily(id);
        return last == null || last.isBefore(LocalDate.now(ZONE));
    }

    private void daily(Player player) {
        UUID id = player.getUniqueId();
        LocalDate today = LocalDate.now(ZONE);
        if (!WorldProfiles.isSurvivalType(player.getWorld())) {
            msg(player, "&c/daily can only be collected in a survival realm (Survival, OneBlock or Skyblock), not in the lobby or the arena.");
            return;
        }
        if (!canClaimDaily(id)) {
            msg(player, "&cAlready collected today. Come back tomorrow (resets at midnight IST)!");
            return;
        }
        LocalDate last = lastDaily(id);
        int streak = last != null && last.equals(today.minusDays(1)) ? data.getInt("daily." + id + ".streak", 0) + 1 : 1;
        data.set("daily." + id + ".last", today.toString());
        data.set("daily." + id + ".streak", streak);
        save();
        int cash = dailyBase + dailyStreakBonus * (Math.min(streak, 7) - 1);
        pay(player, cash);
        dailyHook.accept(player);
        int pick = ThreadLocalRandom.current().nextInt(DAILY_ITEMS.length);
        ItemStack item = new ItemStack(DAILY_ITEMS[pick], DAILY_AMOUNTS[pick]);
        player.getInventory().addItem(item).values().forEach(left -> player.getWorld().dropItemNaturally(player.getLocation(), left));
        msg(player, "&6&lDAILY REWARD &7(day " + streak + " streak): &a" + money(cash) + " &7+ &f" + item.getAmount() + "x "
                + item.getType().name().replace('_', ' ').toLowerCase());
        if (streak < 7) {
            msg(player, "&7Come back tomorrow for &a+" + money(dailyStreakBonus) + " &7more (max at a 7 day streak).");
        }
    }

    // ---------------------------------------------------------------- bounty

    private void bounty(Player setter, String[] args) {
        if (args.length == 0 || args[0].equalsIgnoreCase("list")) {
            ConfigurationSection section = data.getConfigurationSection("bounties");
            List<Map.Entry<String, Double>> list = new ArrayList<>();
            if (section != null) {
                for (String key : section.getKeys(false)) {
                    OfflinePlayer target = Bukkit.getOfflinePlayer(UUID.fromString(key));
                    list.add(Map.entry(target.getName() == null ? key : target.getName(), section.getDouble(key)));
                }
            }
            list.sort(Map.Entry.<String, Double>comparingByValue().reversed());
            msg(setter, "&c&l--- Bounties ---");
            if (list.isEmpty()) {
                msg(setter, "&7No bounties. Set one with &e/bounty <player> <amount>");
            }
            list.stream().limit(10).forEach(e -> msg(setter, "&e" + e.getKey() + " &7- &a" + money(e.getValue())));
            return;
        }
        if (args.length < 2) {
            msg(setter, "&cUsage: /bounty <player> <amount>  or  /bounty list");
            return;
        }
        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null) {
            msg(setter, "&cThat player is not online.");
            return;
        }
        if (target.equals(setter)) {
            msg(setter, "&cYou cannot put a bounty on yourself.");
            return;
        }
        double amount;
        try {
            amount = Math.floor(Double.parseDouble(args[1]));
        } catch (NumberFormatException e) {
            msg(setter, "&cAmount must be a number.");
            return;
        }
        if (!Double.isFinite(amount) || amount < minBounty) {
            msg(setter, "&cMinimum bounty is " + money(minBounty) + ".");
            return;
        }
        if (economy == null || !economy.has(setter, amount) || !economy.withdrawPlayer(setter, amount).transactionSuccess()) {
            msg(setter, "&cYou don't have " + money(amount) + ".");
            return;
        }
        String key = "bounties." + target.getUniqueId();
        double total = data.getDouble(key, 0) + amount;
        data.set(key, total);
        save();
        Bukkit.broadcast(LEGACY.deserialize("&c&l☠ BOUNTY &e" + setter.getName() + " &7put &a" + money(amount) + " &7on &e" + target.getName()
                + "&7's head! Total: &a" + money(total)));
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Players only.", NamedTextColor.RED));
            return true;
        }
        if (command.getName().equals("daily")) {
            daily(player);
        } else {
            bounty(player, args);
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (command.getName().equals("bounty") && args.length == 1) {
            out.add("list");
            Bukkit.getOnlinePlayers().forEach(p -> out.add(p.getName()));
        }
        return out;
    }
}
