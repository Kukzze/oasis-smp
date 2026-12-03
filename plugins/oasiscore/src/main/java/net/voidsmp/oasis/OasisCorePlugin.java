package net.voidsmp.oasis;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Score;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

/**
 * Player titles shown in chat, the tab list and above the head. Titles unlock by permission (owner), by kill count
 * (read from the "kills" scoreboard objective) or are free to pick. The player with the most kills is the Killer
 * King: they get a crown, the Killer King title and a money reward each time the crown changes hands (at most once
 * per player per cooldown). Kills in the PvP arena do not count.
 */
public final class OasisCorePlugin extends JavaPlugin implements Listener, TabExecutor {

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacyAmpersand();
    private static final String TEAM_PREFIX = "oasis_";

    private record Title(String id, String display, String permission, int kills, boolean top) {
        boolean free() {
            return permission == null && kills <= 0 && !top;
        }
    }

    private final Map<String, Title> titles = new LinkedHashMap<>();
    private final Map<UUID, String> selected = new LinkedHashMap<>();
    private File dataFile;
    private String killObjective;
    private String crown;
    private int topReward;
    private long topRewardCooldownMillis;
    private String topKiller;
    /** When each scoreboard entry was last paid the top killer reward, in epoch milliseconds. */
    private final Map<String, Long> topRewardPaid = new HashMap<>();
    private Extras extras;
    private Levels levels;
    private HubManager hub;
    private OneBlockManager oneBlock;
    private WarpManager warps;
    private Teams teams;
    private TrollMenu trollMenu;

    @Override
    public org.bukkit.generator.ChunkGenerator getDefaultWorldGenerator(String worldName, String id) {
        return new VoidChunkGenerator();
    }

    @Override
    public void onEnable() {
        saveDefaultConfig();
        killObjective = getConfig().getString("kill-objective", "kills");
        crown = getConfig().getString("top-killer-suffix", " &6♛");
        topReward = getConfig().getInt("top-killer-reward", 1000);
        topRewardCooldownMillis = Math.max(0, getConfig().getLong("top-killer-reward-cooldown-hours", 24)) * 3_600_000L;
        ConfigurationSection section = getConfig().getConfigurationSection("titles");
        if (section != null) {
            for (String id : section.getKeys(false)) {
                ConfigurationSection t = section.getConfigurationSection(id);
                if (t == null) {
                    continue;
                }
                titles.put(id, new Title(id, t.getString("display", id), t.getString("permission"),
                        t.getInt("kills", 0), t.getBoolean("top", false)));
            }
        }
        dataFile = new File(getDataFolder(), "selected.yml");
        YamlConfiguration data = YamlConfiguration.loadConfiguration(dataFile);
        topKiller = data.getString("top-killer");
        // Stored as a list because Bedrock player names may contain dots, which YAML paths would split.
        for (Map<?, ?> paid : data.getMapList("top-killer-paid")) {
            if (paid.get("entry") instanceof String entry && paid.get("time") instanceof Number time) {
                topRewardPaid.put(entry, time.longValue());
            }
        }
        ConfigurationSection players = data.getConfigurationSection("players");
        if (players != null) {
            for (String key : players.getKeys(false)) {
                selected.put(UUID.fromString(key), players.getString(key));
            }
        }
        getServer().getPluginManager().registerEvents(this, this);
        var command = getCommand("titles");
        if (command != null) {
            command.setExecutor(this);
            command.setTabCompleter(this);
        }
        Bukkit.getScheduler().runTaskTimer(this, this::refresh, 40L, 100L);
        extras = new Extras(this);
        extras.enable();
        levels = new Levels(this, extras, this::apply);
        levels.enable();
        extras.onDaily(levels::addDaily);
        teams = new Teams(this, this::apply);
        teams.enable();
        new TabList(this, levels, extras).enable();
        hub = new HubManager(this);
        hub.enable();
        WorldProfiles profiles = new WorldProfiles(this, hub);
        profiles.onArrive(extras::arrived);
        getServer().getPluginManager().registerEvents(profiles, this);
        PvpArena arena = new PvpArena(this, hub, profiles);
        getServer().getPluginManager().registerEvents(arena, this);
        arena.prepareWorld();
        oneBlock = new OneBlockManager(this);
        oneBlock.enable();
        warps = new WarpManager(this);
        warps.enable();
        trollMenu = new TrollMenu(this);
        trollMenu.enable();

        for (String cmd : List.of("oasis", "hub", "survival", "oneblock", "skyblock", "pvp", "menu", "warps", "setwarp", "delwarp")) {
            var c = getCommand(cmd);
            if (c != null) {
                c.setExecutor(this);
                c.setTabCompleter(this);
            }
        }
        getLogger().info("Loaded " + titles.size() + " titles.");
    }

    @Override
    public void onDisable() {
        if (trollMenu != null) {
            trollMenu.disable();
        }
        save();
        if (extras != null) {
            extras.save();
        }
        if (levels != null) {
            levels.save();
        }
        if (oneBlock != null) {
            oneBlock.save();
        }
        if (hub != null) {
            hub.save();
        }
        if (warps != null) {
            warps.save();
        }
        if (teams != null) {
            teams.save();
        }
    }

    private void save() {
        YamlConfiguration data = new YamlConfiguration();
        data.set("top-killer", topKiller);
        List<Map<String, Object>> paid = new ArrayList<>();
        topRewardPaid.forEach((entry, time) -> paid.add(Map.of("entry", entry, "time", time)));
        data.set("top-killer-paid", paid);
        selected.forEach((uuid, id) -> data.set("players." + uuid, id));
        try {
            data.save(dataFile);
        } catch (IOException e) {
            getLogger().warning("Could not save titles: " + e.getMessage());
        }
    }

    /** A config section, read from the bundled defaults when the server's config.yml predates it. */
    static ConfigurationSection section(org.bukkit.configuration.Configuration config, String path) {
        if (config.contains(path, true)) {
            return config.getConfigurationSection(path);
        }
        var defaults = config.getDefaults();
        return defaults == null ? null : defaults.getConfigurationSection(path);
    }

    private Scoreboard board() {
        return Bukkit.getScoreboardManager().getMainScoreboard();
    }

    private int kills(String name) {
        Objective objective = board().getObjective(killObjective);
        if (objective == null) {
            return 0;
        }
        Score score = objective.getScore(name);
        return score.isScoreSet() ? score.getScore() : 0;
    }

    private boolean unlocked(Player player, Title title) {
        if (title.permission() != null) {
            return player.hasPermission(title.permission());
        }
        if (title.top()) {
            return player.getName().equals(topKiller);
        }
        return kills(player.getName()) >= title.kills();
    }

    /** The selected title if still unlocked, otherwise the best unlocked earned title, otherwise none. */
    private Title current(Player player) {
        String id = selected.get(player.getUniqueId());
        if ("none".equals(id)) {
            return null;
        }
        Title chosen = id == null ? null : titles.get(id);
        if (chosen != null && unlocked(player, chosen)) {
            return chosen;
        }
        for (Title title : titles.values()) {
            if (!title.free() && unlocked(player, title)) {
                return title;
            }
        }
        return null;
    }

    private void apply(Player player) {
        Title title = current(player);
        Component titlePart = title == null ? Component.empty() : LEGACY.deserialize(title.display() + " ");
        Component prefix = levels == null ? titlePart : levels.prefix(player).append(titlePart);
        if (teams != null) {
            prefix = prefix.append(teams.tag(player));
        }
        Component suffix = player.getName().equals(topKiller) ? LEGACY.deserialize(crown) : Component.empty();
        player.displayName(prefix.append(Component.text(player.getName(), NamedTextColor.WHITE)).append(suffix));

        Scoreboard board = board();
        String teamName = TEAM_PREFIX + player.getName().toLowerCase(Locale.ROOT);
        Team team = board.getTeam(teamName);
        if (team == null) {
            team = board.registerNewTeam(teamName);
        }
        team.prefix(prefix);
        team.suffix(suffix);
        if (!team.hasEntry(player.getName())) {
            team.addEntry(player.getName());
        }
    }

    private void refresh() {
        Objective objective = board().getObjective(killObjective);
        if (objective != null) {
            String best = topKiller;
            int bestKills = best == null ? 0 : kills(best);
            for (String entry : board().getEntries()) {
                Score score = objective.getScore(entry);
                if (score.isScoreSet() && score.getScore() > bestKills) {
                    best = entry;
                    bestKills = score.getScore();
                }
            }
            if (bestKills > 0 && best != null && !best.equals(topKiller)) {
                topKiller = best;
                long now = System.currentTimeMillis();
                Long last = topRewardPaid.get(best);
                // Two players trading the crown back and forth must not farm the reward.
                boolean pay = topReward > 0 && (last == null || now - last >= topRewardCooldownMillis);
                if (pay) {
                    topRewardPaid.put(best, now);
                }
                save();
                Bukkit.broadcast(LEGACY.deserialize("&6&l♛ KILLER KING ♛ &e" + best + " &7is now the top killer with &c"
                        + bestKills + " kills&7!" + (pay ? " Reward: &a$" + topReward : "")));
                if (pay) {
                    Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "eco give " + best + " " + topReward);
                }
            }
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            apply(player);
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Bukkit.getScheduler().runTaskLater(this, () -> apply(event.getPlayer()), 5L);
    }

    /** Arena kills must not count toward titles or the Killer King, so the kill score they add is taken back. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player killer = event.getPlayer().getKiller();
        if (killer == null || killer.equals(event.getPlayer()) || !PvpArena.isPvp(event.getPlayer().getWorld())) {
            return;
        }
        Objective objective = board().getObjective(killObjective);
        if (objective == null) {
            return;
        }
        String entry = killer.getName();
        Score score = objective.getScore(entry);
        int before = score.isScoreSet() ? score.getScore() : 0;
        // The server adds the kill score after this event, so it is undone on the next tick.
        Bukkit.getScheduler().runTask(this, () -> {
            Objective current = board().getObjective(killObjective);
            if (current == null) {
                return;
            }
            Score after = current.getScore(entry);
            if (after.isScoreSet() && after.getScore() > before) {
                after.setScore(after.getScore() - 1);
            }
        });
    }

    /**
     * /oasis setspawn [x y z yaw], /oasis setgate <id> [x y z yaw], /oasis removegate <id>.
     * Without coordinates the sender's own position in the lobby is used.
     */
    private boolean lobbyCommand(CommandSender sender, String[] args) {
        if (args[0].equalsIgnoreCase("setpvpspawn")) {
            World pvp = Bukkit.getWorld(HubManager.PVP_WORLD);
            Location at = null;
            if (args.length >= 5 && pvp != null) {
                try {
                    at = new Location(pvp, Double.parseDouble(args[1]), Double.parseDouble(args[2]),
                            Double.parseDouble(args[3]), Float.parseFloat(args[4]), 0f);
                } catch (NumberFormatException ignored) {
                    // falls through to the usage message
                }
            } else if (sender instanceof Player p && p.getWorld().equals(pvp)) {
                at = p.getLocation();
            }
            if (at == null) {
                sender.sendMessage("§cStand in the PvP arena or give x y z yaw.");
                return true;
            }
            PvpArena.saveSpawn(this, at);
            sender.sendMessage("§aPvP arena spawn set.");
            return true;
        }
        CitadelGates gates = HubManager.citadel();
        World lobby = Bukkit.getWorld(HubManager.LOBBY_WORLD);
        if (gates == null || lobby == null) {
            sender.sendMessage("§cThe citadel lobby is not active.");
            return true;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("removegate")) {
            if (args.length < 2) { sender.sendMessage("§eUsage: /oasis removegate <" + String.join("|", CitadelGates.TYPES.keySet()) + ">"); return true; }
            sender.sendMessage(gates.removeGate(lobby, args[1]) ? "§aGate removed." : "§cNo such gate placed.");
            return true;
        }
        int coordStart = sub.equals("setgate") ? 2 : 1;
        if (sub.equals("setgate") && (args.length < 2 || !CitadelGates.TYPES.containsKey(args[1].toLowerCase(Locale.ROOT)))) {
            sender.sendMessage("§eUsage: /oasis setgate <" + String.join("|", CitadelGates.TYPES.keySet()) + "> [x y z yaw]");
            return true;
        }
        Location at;
        if (args.length >= coordStart + 4) {
            try {
                at = new Location(lobby, Double.parseDouble(args[coordStart]), Double.parseDouble(args[coordStart + 1]),
                        Double.parseDouble(args[coordStart + 2]), Float.parseFloat(args[coordStart + 3]), 0f);
            } catch (NumberFormatException error) {
                sender.sendMessage("§cCoordinates must be numbers.");
                return true;
            }
        } else if (sender instanceof Player p && p.getWorld().equals(lobby)) {
            at = p.getLocation();
        } else {
            sender.sendMessage("§cStand in the lobby or give x y z yaw.");
            return true;
        }
        if (sub.equals("setspawn")) {
            gates.setSpawn(at);
            sender.sendMessage("§aLobby spawn set.");
        } else {
            CitadelGates.Gate gate = gates.setGate(args[1], at);
            sender.sendMessage("§aGate " + gate.id() + " placed at " + gate.x() + " " + gate.y() + " " + gate.z() + ".");
        }
        return true;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String cmdName = command.getName().toLowerCase(Locale.ROOT);

        if (cmdName.equals("oasis")) {
            if (args.length >= 1 && args[0].equalsIgnoreCase("debug")) {
                for (World w : Bukkit.getWorlds()) {
                    sender.sendMessage("WORLD: '" + w.getName() + "' key: '" + w.getKey() + "' UID: " + w.getUID());
                }
                return true;
            }
            if (args.length >= 1 && args[0].equalsIgnoreCase("rebuild")) {
                hub.ensureAllWorldsLoaded();
                hub.buildAllStructures(true);
                sender.sendMessage("§a[OasisCore] All realm structures and Grand Lobby Citadel rebuilt successfully!");
                return true;
            }
            if (args.length >= 1 && List.of("setspawn", "setgate", "removegate", "setpvpspawn").contains(args[0].toLowerCase(Locale.ROOT))) {
                return lobbyCommand(sender, args);
            }
            sender.sendMessage("§eUsage: /oasis <rebuild|setspawn|setgate|removegate>");
            return true;
        }

        if (!(sender instanceof Player player)) {
            sender.sendMessage("Only players can use this command.");
            return true;
        }

        if (cmdName.equals("hub") || cmdName.equals("lobby")) {
            hub.teleportToWorld(player, "lobby", "🏰 LOBBY CITADEL", "Welcome to the central spawn!");
            return true;
        }
        if (cmdName.equals("survival")) {
            hub.teleportToWorld(player, "world", "🌲 Survival SMP", "Entering the main world...");
            return true;
        }
        if (cmdName.equals("oneblock")) {
            hub.teleportToWorld(player, "oneblock", "📦 OneBlock", "Prepare to mine!");
            return true;
        }
        if (cmdName.equals("skyblock")) {
            hub.teleportToWorld(player, "skyblock", "☁️ Skyblock", "Welcome to your island!");
            return true;
        }
        if (cmdName.equals("pvp")) {
            hub.teleportToWorld(player, "pvp", "⚔️ PvP Arena", "Fight for glory!");
            return true;
        }
        if (cmdName.equals("menu") || cmdName.equals("navigator")) {
            hub.openNavigator(player);
            return true;
        }
        if (cmdName.equals("warps") || cmdName.equals("pwarps") || cmdName.equals("pwarp")) {
            warps.openWarpsGui(player, 1, false);
            return true;
        }
        if (cmdName.equals("setwarp") || cmdName.equals("pwarpset") || cmdName.equals("createwarp")) {
            if (args.length < 1) {
                player.sendMessage(Component.text("Usage: /setwarp <name>", NamedTextColor.YELLOW));
                return true;
            }
            warps.createWarp(player, args[0]);
            return true;
        }
        if (cmdName.equals("delwarp") || cmdName.equals("pwarpdel") || cmdName.equals("deletewarp") || cmdName.equals("removewarp")) {
            if (args.length < 1) {
                player.sendMessage(Component.text("Usage: /delwarp <name>", NamedTextColor.YELLOW));
                return true;
            }
            warps.deleteWarp(player, args[0]);
            return true;
        }
        if (cmdName.equals("warp")) {
            if (args.length == 0) {
                warps.openWarpsGui(player, 1, false);
                return true;
            }
            warps.teleportToWarp(player, args[0]);
            return true;
        }

        if (args.length >= 2 && args[0].equalsIgnoreCase("set")) {
            String id = args[1].toLowerCase(Locale.ROOT);
            if (id.equals("none")) {
                selected.put(player.getUniqueId(), "none");
            } else {
                Title title = titles.get(id);
                if (title == null || !unlocked(player, title)) {
                    player.sendMessage(Component.text("That title is locked.", NamedTextColor.RED));
                    return true;
                }
                selected.put(player.getUniqueId(), id);
            }
            save();
            apply(player);
            player.sendMessage(Component.text("Title updated!", NamedTextColor.GREEN));
            return true;
        }
        player.sendMessage(LEGACY.deserialize("&6&l--- Titles ---  &7(your kills: &c" + kills(player.getName()) + "&7)"));
        for (Title title : titles.values()) {
            Component line = LEGACY.deserialize(title.display());
            if (unlocked(player, title)) {
                line = line.append(Component.text("  [Select]", NamedTextColor.GREEN)
                        .clickEvent(ClickEvent.runCommand("/titles set " + title.id()))
                        .hoverEvent(HoverEvent.showText(Component.text("Click to wear this title"))));
            } else {
                String need = title.top() ? "be #1 in kills" : title.permission() != null ? "special title" : title.kills() + " kills";
                line = line.append(Component.text("  locked: " + need, NamedTextColor.DARK_GRAY));
            }
            player.sendMessage(line);
        }
        player.sendMessage(Component.text("[Remove title]", NamedTextColor.GRAY)
                .clickEvent(ClickEvent.runCommand("/titles set none")));
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        String cmd = command.getName().toLowerCase(Locale.ROOT);
        if (cmd.equals("oasis")) {
            if (args.length == 1) {
                out.addAll(List.of("rebuild", "setspawn", "setgate", "removegate", "setpvpspawn"));
            } else if (args.length == 2 && (args[0].equalsIgnoreCase("setgate") || args[0].equalsIgnoreCase("removegate"))) {
                out.addAll(CitadelGates.TYPES.keySet());
            }
            return out;
        }
        if (cmd.equals("warp") || cmd.equals("delwarp")) {
            if (args.length == 1 && warps != null) {
                for (var w : warps.getAllWarps()) {
                    if (w.getName().toLowerCase(Locale.ROOT).startsWith(args[0].toLowerCase(Locale.ROOT))) {
                        out.add(w.getName());
                    }
                }
            }
            return out;
        }
        if (cmd.equals("setwarp")) {
            if (args.length == 1) {
                out.add("<warp_name>");
            }
            return out;
        }
        if (args.length == 1) {
            out.add("set");
        } else if (args.length == 2 && args[0].equalsIgnoreCase("set")) {
            out.add("none");
            out.addAll(titles.keySet());
        }
        return out;
    }
}
