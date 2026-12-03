package net.voidsmp.oasis;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.regex.Pattern;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.AreaEffectCloud;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.ThrownPotion;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PotionSplashEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.projectiles.ProjectileSource;
import org.bukkit.scheduler.BukkitTask;

/**
 * Player teams (clans): create, invite, accept or deny, leave, kick, transfer, disband, info and list. Teams have a
 * short coloured tag shown before member names, a private team chat, friendly fire protection in the Survival realm,
 * a shared team home in the Survival realm and optional GriefPrevention trust on the leader's claims.
 * <p>
 * Data lives in plugins/OasisCore/teams.yml. Scoreboard teams are not used: the main scoreboard already holds one
 * team per player for the rank and title prefixes, so the team tag is added to that prefix instead.
 */
final class Teams implements Listener, TabExecutor {

    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9]{3,16}");
    private static final Pattern TAG = Pattern.compile("[A-Za-z0-9]{2,5}");
    private static final long INVITE_MILLIS = 120_000L;
    private static final List<String> SUBCOMMANDS = List.of("create", "invite", "accept", "deny", "leave", "kick",
            "transfer", "disband", "info", "list", "chat", "sethome", "home", "tag", "color", "trust");
    /** Vanilla /team subcommands that operators get forwarded to minecraft:team. */
    private static final Set<String> VANILLA = Set.of("add", "remove", "empty", "join", "modify");
    private static final Map<String, NamedTextColor> COLORS = new LinkedHashMap<>();
    private static final List<String> BLOCKED = List.of(
            "fuck", "fuk", "fck", "shit", "bitch", "cunt", "nigg", "nigr", "fag", "pussy", "whore", "slut", "porn",
            "penis", "vagina", "asshole", "bastard", "retard", "nazi", "hitler", "kys", "rapist", "molest", "dildo",
            "boob", "tits", "cum", "jizz", "wank", "twat", "chutiya", "chutia", "madarchod", "maderchod", "behenchod",
            "bhenchod", "bhosdi", "bsdk", "gandu", "randi", "lund", "lauda", "loda", "harami", "kamina");
    private static final Set<String> RESERVED = Set.of("admin", "admins", "owner", "staff", "mod", "mods",
            "moderator", "server", "oasis", "console", "none", "null", "team", "teams");

    static {
        COLORS.put("red", NamedTextColor.RED);
        COLORS.put("darkred", NamedTextColor.DARK_RED);
        COLORS.put("gold", NamedTextColor.GOLD);
        COLORS.put("yellow", NamedTextColor.YELLOW);
        COLORS.put("green", NamedTextColor.GREEN);
        COLORS.put("darkgreen", NamedTextColor.DARK_GREEN);
        COLORS.put("aqua", NamedTextColor.AQUA);
        COLORS.put("darkaqua", NamedTextColor.DARK_AQUA);
        COLORS.put("blue", NamedTextColor.BLUE);
        COLORS.put("darkblue", NamedTextColor.DARK_BLUE);
        COLORS.put("purple", NamedTextColor.LIGHT_PURPLE);
        COLORS.put("darkpurple", NamedTextColor.DARK_PURPLE);
        COLORS.put("white", NamedTextColor.WHITE);
        COLORS.put("gray", NamedTextColor.GRAY);
    }

    private static final class Team {
        final String name;
        String tag;
        String color;
        UUID leader;
        final Set<UUID> members = new LinkedHashSet<>();
        Location home;
        boolean trust;
        final Set<String> granted = new HashSet<>();

        Team(String name, UUID leader) {
            this.name = name;
            this.leader = leader;
            this.members.add(leader);
        }

        String id() {
            return name.toLowerCase(Locale.ROOT);
        }

        NamedTextColor textColor() {
            return COLORS.getOrDefault(color, NamedTextColor.AQUA);
        }
    }

    private record Warmup(BukkitTask task, Location start) {
    }

    private final JavaPlugin plugin;
    private final Consumer<Player> refreshName;
    private final File file;
    private final Map<String, Team> teams = new LinkedHashMap<>();
    private final Map<UUID, Team> memberOf = new HashMap<>();
    /** Invitee -> (team id -> expiry time). */
    private final Map<UUID, Map<String, Long>> invites = new HashMap<>();
    /** Read from the async chat thread. */
    private final Set<UUID> teamChat = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private final Map<UUID, Warmup> warmups = new HashMap<>();
    private int maxSize;
    private int warmupSeconds;

    Teams(JavaPlugin plugin, Consumer<Player> refreshName) {
        this.plugin = plugin;
        this.refreshName = refreshName;
        this.file = new File(plugin.getDataFolder(), "teams.yml");
    }

    void enable() {
        maxSize = Math.max(2, plugin.getConfig().getInt("teams.max-size", 8));
        warmupSeconds = Math.max(0, plugin.getConfig().getInt("teams.home-warmup-seconds", 5));
        load();
        Bukkit.getPluginManager().registerEvents(this, plugin);
        for (String name : List.of("team", "tc")) {
            var command = plugin.getCommand(name);
            if (command != null) {
                command.setExecutor(this);
                command.setTabCompleter(this);
            }
        }
        plugin.getLogger().info("Loaded " + teams.size() + " teams.");
    }

    // ------------------------------------------------------------------ data

    private void load() {
        YamlConfiguration data = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection section = data.getConfigurationSection("teams");
        if (section == null) {
            return;
        }
        for (String key : section.getKeys(false)) {
            ConfigurationSection t = section.getConfigurationSection(key);
            if (t == null) {
                continue;
            }
            try {
                Team team = new Team(t.getString("name", key), UUID.fromString(t.getString("leader", "")));
                team.tag = t.getString("tag", defaultTag(team.name));
                team.color = t.getString("color", "aqua");
                for (String member : t.getStringList("members")) {
                    team.members.add(UUID.fromString(member));
                }
                team.trust = t.getBoolean("trust", false);
                team.granted.addAll(t.getStringList("granted"));
                ConfigurationSection home = t.getConfigurationSection("home");
                if (home != null) {
                    World world = Bukkit.getWorld(home.getString("world", ""));
                    if (world != null) {
                        team.home = new Location(world, home.getDouble("x"), home.getDouble("y"), home.getDouble("z"),
                                (float) home.getDouble("yaw"), (float) home.getDouble("pitch"));
                    }
                }
                teams.put(team.id(), team);
                for (UUID member : team.members) {
                    memberOf.put(member, team);
                }
            } catch (IllegalArgumentException e) {
                plugin.getLogger().warning("Skipping broken team entry " + key + ": " + e.getMessage());
            }
        }
    }

    void save() {
        YamlConfiguration data = new YamlConfiguration();
        for (Team team : teams.values()) {
            String path = "teams." + team.id() + ".";
            data.set(path + "name", team.name);
            data.set(path + "tag", team.tag);
            data.set(path + "color", team.color);
            data.set(path + "leader", team.leader.toString());
            data.set(path + "members", team.members.stream().map(UUID::toString).toList());
            data.set(path + "trust", team.trust);
            data.set(path + "granted", new ArrayList<>(team.granted));
            if (team.home != null && team.home.getWorld() != null) {
                data.set(path + "home.world", team.home.getWorld().getName());
                data.set(path + "home.x", team.home.getX());
                data.set(path + "home.y", team.home.getY());
                data.set(path + "home.z", team.home.getZ());
                data.set(path + "home.yaw", (double) team.home.getYaw());
                data.set(path + "home.pitch", (double) team.home.getPitch());
            }
        }
        try {
            data.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save teams: " + e.getMessage());
        }
    }

    // ------------------------------------------------------------------ helpers used by the name formatter

    /** The coloured "[TAG] " shown before a member's name, or an empty component. */
    Component tag(Player player) {
        Team team = memberOf.get(player.getUniqueId());
        if (team == null) {
            return Component.empty();
        }
        return Component.text("[", NamedTextColor.DARK_GRAY)
                .append(Component.text(team.tag, team.textColor()))
                .append(Component.text("] ", NamedTextColor.DARK_GRAY));
    }

    // ------------------------------------------------------------------ validation

    private static String defaultTag(String name) {
        return name.substring(0, Math.min(4, name.length())).toUpperCase(Locale.ROOT);
    }

    private static boolean offensive(String text) {
        String s = text.toLowerCase(Locale.ROOT)
                .replace('0', 'o').replace('1', 'i').replace('3', 'e').replace('4', 'a')
                .replace('5', 's').replace('7', 't').replace('8', 'b').replace('9', 'g');
        for (String word : BLOCKED) {
            if (s.contains(word)) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ messaging

    private static void info(CommandSender to, String text) {
        to.sendMessage(Component.text(text, NamedTextColor.YELLOW));
    }

    private static void ok(CommandSender to, String text) {
        to.sendMessage(Component.text(text, NamedTextColor.GREEN));
    }

    private static void error(CommandSender to, String text) {
        to.sendMessage(Component.text(text, NamedTextColor.RED));
    }

    private static Component label(Team team) {
        return Component.text("[", NamedTextColor.DARK_GRAY).append(Component.text(team.tag, team.textColor()))
                .append(Component.text("] ", NamedTextColor.DARK_GRAY));
    }

    private void broadcast(Team team, Component message) {
        Component line = Component.text("Team ", NamedTextColor.GOLD).append(label(team)).append(message);
        for (UUID id : team.members) {
            Player member = Bukkit.getPlayer(id);
            if (member != null) {
                member.sendMessage(line);
            }
        }
    }

    private void broadcast(Team team, String text) {
        broadcast(team, Component.text(text, NamedTextColor.GRAY));
    }

    private static String nameOf(UUID id) {
        Player online = Bukkit.getPlayer(id);
        if (online != null) {
            return online.getName();
        }
        String name = Bukkit.getOfflinePlayer(id).getName();
        return name == null ? id.toString().substring(0, 8) : name;
    }

    private void refresh(UUID id) {
        Player player = Bukkit.getPlayer(id);
        if (player != null) {
            refreshName.accept(player);
        }
    }

    private void syncTrust(Team team) {
        if (!team.trust && team.granted.isEmpty()) {
            return;
        }
        if (!Bukkit.getPluginManager().isPluginEnabled("GriefPrevention")) {
            return;
        }
        try {
            TeamTrust.sync(team.leader, team.members, team.trust, team.granted);
        } catch (RuntimeException | LinkageError e) {
            plugin.getLogger().warning("Could not update claim trust for team " + team.name + ": " + e);
        }
    }

    private static boolean inSurvival(Player player) {
        return WorldProfiles.SURVIVAL.equals(WorldProfiles.group(player.getWorld()));
    }

    private Team findTeam(String name) {
        return name == null ? null : teams.get(name.toLowerCase(Locale.ROOT));
    }

    /** A member of the team matched by name, online or offline. */
    private static UUID findMember(Team team, String name) {
        for (UUID id : team.members) {
            if (nameOf(id).equalsIgnoreCase(name)) {
                return id;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ commands

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equalsIgnoreCase("tc")) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage("Only players can use team chat.");
                return true;
            }
            if (args.length == 0) {
                info(player, "Usage: /tc <message>   (or /team chat to toggle team chat)");
                return true;
            }
            teamMessage(player, String.join(" ", args));
            return true;
        }

        // Console, RCON and command blocks keep the vanilla command that this one shadows.
        if (!(sender instanceof Player player)) {
            Bukkit.dispatchCommand(sender, "minecraft:team" + (args.length == 0 ? "" : " " + String.join(" ", args)));
            return true;
        }
        if (args.length == 0 || args[0].equalsIgnoreCase("help")) {
            help(player);
            return true;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (VANILLA.contains(sub) && player.hasPermission("minecraft.command.team")) {
            player.performCommand("minecraft:team " + String.join(" ", args));
            return true;
        }
        switch (sub) {
            case "create" -> create(player, args);
            case "invite" -> invite(player, args);
            case "accept", "join" -> accept(player, args);
            case "deny", "decline" -> deny(player, args);
            case "leave", "quit" -> leave(player);
            case "kick" -> kick(player, args);
            case "transfer" -> transfer(player, args);
            case "disband" -> disband(player, args);
            case "info" -> info(player, args);
            case "list" -> list(player);
            case "chat" -> toggleChat(player);
            case "sethome" -> setHome(player);
            case "home" -> home(player);
            case "tag" -> setTag(player, args);
            case "color", "colour" -> setColor(player, args);
            case "trust" -> trust(player, args);
            default -> help(player);
        }
        return true;
    }

    private void help(Player player) {
        player.sendMessage(Component.text("--- Teams ---", NamedTextColor.GOLD));
        String[][] lines = {
                {"/team create <name>", "Start a team"},
                {"/team invite <player>", "Invite a player"},
                {"/team accept | deny", "Answer an invite"},
                {"/team info [team]", "Show a team"},
                {"/team list", "All teams"},
                {"/team chat", "Toggle team chat"},
                {"/tc <message>", "Send one team message"},
                {"/team home", "Teleport to the team home (Survival)"},
                {"/team leave", "Leave your team"},
                {"/team kick | transfer <player>", "Leader only"},
                {"/team sethome | tag | color | trust | disband", "Leader only"}};
        for (String[] line : lines) {
            player.sendMessage(Component.text(line[0], NamedTextColor.YELLOW)
                    .append(Component.text("  " + line[1], NamedTextColor.GRAY)));
        }
        if (player.hasPermission("minecraft.command.team")) {
            player.sendMessage(Component.text("Vanilla scoreboard teams: /minecraft:team", NamedTextColor.DARK_GRAY));
        }
    }

    private Team requireTeam(Player player) {
        Team team = memberOf.get(player.getUniqueId());
        if (team == null) {
            error(player, "You are not in a team. Start one with /team create <name>.");
        }
        return team;
    }

    private Team requireLeader(Player player) {
        Team team = requireTeam(player);
        if (team != null && !team.leader.equals(player.getUniqueId())) {
            error(player, "Only the team leader can do that.");
            return null;
        }
        return team;
    }

    private void create(Player player, String[] args) {
        if (memberOf.containsKey(player.getUniqueId())) {
            error(player, "You are already in a team. Leave it first.");
            return;
        }
        if (args.length < 2) {
            info(player, "Usage: /team create <name>");
            return;
        }
        String name = args[1];
        if (!NAME.matcher(name).matches()) {
            error(player, "Team names are 3-16 letters or numbers, with no spaces or symbols.");
            return;
        }
        if (offensive(name) || RESERVED.contains(name.toLowerCase(Locale.ROOT))) {
            error(player, "That team name is not allowed.");
            return;
        }
        if (teams.containsKey(name.toLowerCase(Locale.ROOT))) {
            error(player, "A team with that name already exists.");
            return;
        }
        Team team = new Team(name, player.getUniqueId());
        String tag = defaultTag(name);
        team.tag = offensive(tag) ? "TEAM" : tag;
        List<String> palette = new ArrayList<>(COLORS.keySet());
        team.color = palette.get(Math.floorMod(team.id().hashCode(), palette.size()));
        teams.put(team.id(), team);
        memberOf.put(player.getUniqueId(), team);
        invites.remove(player.getUniqueId());
        save();
        refreshName.accept(player);
        ok(player, "Team " + name + " created. Invite players with /team invite <player>.");
        info(player, "Change the tag with /team tag <2-5 letters> and the colour with /team color <colour>.");
    }

    private void invite(Player player, String[] args) {
        Team team = requireLeader(player);
        if (team == null) {
            return;
        }
        if (args.length < 2) {
            info(player, "Usage: /team invite <player>");
            return;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null || !player.canSee(target)) {
            error(player, "That player is not online.");
            return;
        }
        if (target.equals(player)) {
            error(player, "You are already in your team.");
            return;
        }
        if (memberOf.containsKey(target.getUniqueId())) {
            error(player, target.getName() + " is already in a team.");
            return;
        }
        if (team.members.size() >= maxSize) {
            error(player, "Your team is full (" + maxSize + " players).");
            return;
        }
        invites.computeIfAbsent(target.getUniqueId(), k -> new LinkedHashMap<>())
                .put(team.id(), System.currentTimeMillis() + INVITE_MILLIS);
        broadcast(team, player.getName() + " invited " + target.getName() + " to the team.");
        target.sendMessage(Component.text(player.getName() + " invited you to team ", NamedTextColor.YELLOW)
                .append(label(team)).append(Component.text(team.name + ". ", NamedTextColor.WHITE))
                .append(Component.text("[Accept]", NamedTextColor.GREEN)
                        .clickEvent(ClickEvent.runCommand("/team accept " + team.name))
                        .hoverEvent(HoverEvent.showText(Component.text("Join " + team.name))))
                .append(Component.text(" "))
                .append(Component.text("[Deny]", NamedTextColor.RED)
                        .clickEvent(ClickEvent.runCommand("/team deny " + team.name))
                        .hoverEvent(HoverEvent.showText(Component.text("Decline the invite")))));
        target.sendMessage(Component.text("The invite expires in " + INVITE_MILLIS / 1000 + " seconds.",
                NamedTextColor.GRAY));
    }

    /** Live invites for a player, with expired ones dropped. */
    private Map<String, Long> invitesFor(UUID id) {
        Map<String, Long> mine = invites.get(id);
        if (mine == null) {
            return Map.of();
        }
        long now = System.currentTimeMillis();
        mine.entrySet().removeIf(e -> e.getValue() < now || !teams.containsKey(e.getKey()));
        if (mine.isEmpty()) {
            invites.remove(id);
            return Map.of();
        }
        return mine;
    }

    /** The invited team named in args[1], or the only/latest one when no name is given. */
    private Team pickInvite(Player player, String[] args) {
        Map<String, Long> mine = invitesFor(player.getUniqueId());
        if (mine.isEmpty()) {
            error(player, "You have no team invites.");
            return null;
        }
        String id;
        if (args.length >= 2) {
            id = args[1].toLowerCase(Locale.ROOT);
            if (!mine.containsKey(id)) {
                error(player, "You have no invite from that team.");
                return null;
            }
        } else {
            id = null;
            for (String key : mine.keySet()) {
                id = key;
            }
        }
        return teams.get(id);
    }

    private void accept(Player player, String[] args) {
        if (memberOf.containsKey(player.getUniqueId())) {
            error(player, "You are already in a team. Leave it first.");
            return;
        }
        Team team = pickInvite(player, args);
        if (team == null) {
            return;
        }
        if (team.members.size() >= maxSize) {
            error(player, "That team is full.");
            return;
        }
        invites.remove(player.getUniqueId());
        team.members.add(player.getUniqueId());
        memberOf.put(player.getUniqueId(), team);
        syncTrust(team);
        save();
        refreshName.accept(player);
        broadcast(team, player.getName() + " joined the team.");
    }

    private void deny(Player player, String[] args) {
        Team team = pickInvite(player, args);
        if (team == null) {
            return;
        }
        invites.get(player.getUniqueId()).remove(team.id());
        info(player, "You declined the invite from " + team.name + ".");
        Player leader = Bukkit.getPlayer(team.leader);
        if (leader != null) {
            info(leader, player.getName() + " declined your team invite.");
        }
    }

    private void removeMember(Team team, UUID id) {
        team.members.remove(id);
        memberOf.remove(id);
        teamChat.remove(id);
        cancelWarmup(id, null);
        syncTrust(team);
        save();
        refresh(id);
    }

    private void leave(Player player) {
        Team team = requireTeam(player);
        if (team == null) {
            return;
        }
        if (team.leader.equals(player.getUniqueId())) {
            if (team.members.size() > 1) {
                error(player, "You lead this team. Use /team transfer <player> first, or /team disband.");
                return;
            }
            disbandNow(team);
            ok(player, "You left and the team " + team.name + " was disbanded.");
            return;
        }
        removeMember(team, player.getUniqueId());
        ok(player, "You left " + team.name + ".");
        broadcast(team, player.getName() + " left the team.");
    }

    private void kick(Player player, String[] args) {
        Team team = requireLeader(player);
        if (team == null) {
            return;
        }
        if (args.length < 2) {
            info(player, "Usage: /team kick <player>");
            return;
        }
        UUID target = findMember(team, args[1]);
        if (target == null) {
            error(player, "That player is not in your team.");
            return;
        }
        if (target.equals(player.getUniqueId())) {
            error(player, "You cannot kick yourself. Use /team leave or /team disband.");
            return;
        }
        String name = nameOf(target);
        removeMember(team, target);
        broadcast(team, name + " was kicked from the team.");
        Player kicked = Bukkit.getPlayer(target);
        if (kicked != null) {
            error(kicked, "You were kicked from " + team.name + ".");
        }
    }

    private void transfer(Player player, String[] args) {
        Team team = requireLeader(player);
        if (team == null) {
            return;
        }
        if (args.length < 2) {
            info(player, "Usage: /team transfer <player>");
            return;
        }
        UUID target = findMember(team, args[1]);
        if (target == null || target.equals(player.getUniqueId())) {
            error(player, "Pick another member of your team.");
            return;
        }
        // Claim trust follows the leader: drop it from the old leader's claims, then grant it on the new leader's.
        boolean trust = team.trust;
        team.trust = false;
        syncTrust(team);
        team.leader = target;
        team.trust = trust;
        syncTrust(team);
        save();
        broadcast(team, nameOf(target) + " is now the team leader.");
    }

    private void disband(Player player, String[] args) {
        Team team = requireLeader(player);
        if (team == null) {
            return;
        }
        if (args.length < 2 || !args[1].equalsIgnoreCase("confirm")) {
            player.sendMessage(Component.text("This deletes " + team.name + " for everyone. ", NamedTextColor.RED)
                    .append(Component.text("[Confirm]", NamedTextColor.DARK_RED)
                            .clickEvent(ClickEvent.runCommand("/team disband confirm"))
                            .hoverEvent(HoverEvent.showText(Component.text("Disband the team")))));
            info(player, "Or type /team disband confirm");
            return;
        }
        broadcast(team, "The team was disbanded by " + player.getName() + ".");
        disbandNow(team);
    }

    private void disbandNow(Team team) {
        team.trust = false;
        syncTrust(team);
        teams.remove(team.id());
        for (UUID id : team.members) {
            memberOf.remove(id);
            teamChat.remove(id);
            cancelWarmup(id, null);
        }
        for (Map<String, Long> pending : invites.values()) {
            pending.remove(team.id());
        }
        save();
        for (UUID id : team.members) {
            refresh(id);
        }
    }

    private void info(Player player, String[] args) {
        Team team = args.length >= 2 ? findTeam(args[1]) : memberOf.get(player.getUniqueId());
        if (team == null) {
            error(player, args.length >= 2 ? "No team with that name." : "You are not in a team. Try /team info <team>.");
            return;
        }
        boolean own = team.members.contains(player.getUniqueId());
        player.sendMessage(Component.text("--- ", NamedTextColor.GOLD).append(label(team))
                .append(Component.text(team.name + " ---", NamedTextColor.GOLD)));
        player.sendMessage(Component.text("Leader: ", NamedTextColor.GRAY)
                .append(Component.text(nameOf(team.leader), NamedTextColor.WHITE)));
        Component members = Component.text("Members (" + team.members.size() + "/" + maxSize + "): ", NamedTextColor.GRAY);
        boolean first = true;
        for (UUID id : team.members) {
            if (!first) {
                members = members.append(Component.text(", ", NamedTextColor.DARK_GRAY));
            }
            first = false;
            boolean online = Bukkit.getPlayer(id) != null;
            members = members.append(Component.text(nameOf(id), online ? NamedTextColor.GREEN : NamedTextColor.GRAY));
        }
        player.sendMessage(members);
        if (own) {
            player.sendMessage(Component.text("Home: ", NamedTextColor.GRAY)
                    .append(Component.text(team.home == null ? "not set" : "set (/team home)", NamedTextColor.WHITE)));
            player.sendMessage(Component.text("Claim trust: ", NamedTextColor.GRAY)
                    .append(Component.text(team.trust ? "on" : "off", NamedTextColor.WHITE)));
        }
    }

    private void list(Player player) {
        if (teams.isEmpty()) {
            info(player, "There are no teams yet. Start one with /team create <name>.");
            return;
        }
        player.sendMessage(Component.text("--- Teams (" + teams.size() + ") ---", NamedTextColor.GOLD));
        List<Team> sorted = new ArrayList<>(teams.values());
        sorted.sort((a, b) -> b.members.size() != a.members.size() ? b.members.size() - a.members.size()
                : a.name.compareToIgnoreCase(b.name));
        for (Team team : sorted) {
            long online = team.members.stream().filter(id -> Bukkit.getPlayer(id) != null).count();
            player.sendMessage(label(team).append(Component.text(team.name, NamedTextColor.WHITE)
                            .clickEvent(ClickEvent.runCommand("/team info " + team.name))
                            .hoverEvent(HoverEvent.showText(Component.text("Show team info"))))
                    .append(Component.text("  " + team.members.size() + " members, " + online + " online",
                            NamedTextColor.GRAY)));
        }
    }

    private void toggleChat(Player player) {
        if (requireTeam(player) == null) {
            return;
        }
        if (teamChat.remove(player.getUniqueId())) {
            ok(player, "Team chat off. Your messages go to everyone.");
        } else {
            teamChat.add(player.getUniqueId());
            ok(player, "Team chat on. Your messages only go to your team. Type /team chat again to switch back.");
        }
    }

    private void teamMessage(Player player, String message) {
        Team team = memberOf.get(player.getUniqueId());
        if (team == null) {
            teamChat.remove(player.getUniqueId());
            error(player, "You are not in a team.");
            return;
        }
        Component line = Component.text("[Team] ", NamedTextColor.GOLD)
                .append(Component.text(player.getName(), team.textColor()))
                .append(Component.text(": ", NamedTextColor.DARK_GRAY))
                .append(Component.text(message, NamedTextColor.WHITE));
        for (UUID id : team.members) {
            Player member = Bukkit.getPlayer(id);
            if (member != null) {
                member.sendMessage(line);
            }
        }
        plugin.getLogger().info("[Team " + team.name + "] " + player.getName() + ": " + message);
    }

    private void setHome(Player player) {
        Team team = requireLeader(player);
        if (team == null) {
            return;
        }
        if (!inSurvival(player)) {
            error(player, "The team home can only be set in the Survival realm.");
            return;
        }
        team.home = player.getLocation().clone();
        save();
        broadcast(team, player.getName() + " set the team home. Use /team home to go there.");
    }

    private void home(Player player) {
        Team team = requireTeam(player);
        if (team == null) {
            return;
        }
        if (team.home == null || team.home.getWorld() == null) {
            error(player, "Your team has no home yet. The leader can set one with /team sethome.");
            return;
        }
        if (!inSurvival(player)) {
            error(player, "The team home only works inside the Survival realm. Go there with /survival first.");
            return;
        }
        if (warmups.containsKey(player.getUniqueId())) {
            info(player, "You are already teleporting.");
            return;
        }
        if (warmupSeconds == 0) {
            player.teleportAsync(team.home);
            return;
        }
        info(player, "Teleporting to the team home in " + warmupSeconds + " seconds. Do not move or take damage.");
        UUID id = player.getUniqueId();
        BukkitTask task = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            warmups.remove(id);
            Player p = Bukkit.getPlayer(id);
            Team current = memberOf.get(id);
            if (p == null || current == null || current.home == null || current.home.getWorld() == null) {
                return;
            }
            if (!inSurvival(p)) {
                error(p, "Teleport cancelled: you left the Survival realm.");
                return;
            }
            p.teleportAsync(current.home).thenAccept(done -> {
                if (done) {
                    ok(p, "Welcome to the team home.");
                }
            });
        }, warmupSeconds * 20L);
        warmups.put(id, new Warmup(task, player.getLocation().clone()));
    }

    private void cancelWarmup(UUID id, String reason) {
        Warmup warmup = warmups.remove(id);
        if (warmup == null) {
            return;
        }
        warmup.task().cancel();
        Player player = Bukkit.getPlayer(id);
        if (player != null && reason != null) {
            error(player, "Teleport cancelled: " + reason + ".");
        }
    }

    private void setTag(Player player, String[] args) {
        Team team = requireLeader(player);
        if (team == null) {
            return;
        }
        if (args.length < 2 || !TAG.matcher(args[1]).matches()) {
            info(player, "Usage: /team tag <2-5 letters or numbers>");
            return;
        }
        if (offensive(args[1])) {
            error(player, "That tag is not allowed.");
            return;
        }
        team.tag = args[1].toUpperCase(Locale.ROOT);
        save();
        team.members.forEach(this::refresh);
        broadcast(team, "The team tag is now " + team.tag + ".");
    }

    private void setColor(Player player, String[] args) {
        Team team = requireLeader(player);
        if (team == null) {
            return;
        }
        String color = args.length < 2 ? "" : args[1].toLowerCase(Locale.ROOT).replace("_", "");
        if (!COLORS.containsKey(color)) {
            info(player, "Usage: /team color <" + String.join("|", COLORS.keySet()) + ">");
            return;
        }
        team.color = color;
        save();
        team.members.forEach(this::refresh);
        broadcast(team, "The team colour is now " + color + ".");
    }

    private void trust(Player player, String[] args) {
        Team team = requireLeader(player);
        if (team == null) {
            return;
        }
        if (!Bukkit.getPluginManager().isPluginEnabled("GriefPrevention")) {
            error(player, "Claim trust is not available on this server.");
            return;
        }
        boolean on = args.length < 2 ? !team.trust : args[1].equalsIgnoreCase("on");
        if (args.length >= 2 && !args[1].equalsIgnoreCase("on") && !args[1].equalsIgnoreCase("off")) {
            info(player, "Usage: /team trust [on|off]");
            return;
        }
        team.trust = on;
        syncTrust(team);
        save();
        if (on) {
            broadcast(team, "Teammates can now build on all of " + nameOf(team.leader) + "'s claims.");
            info(player, "New claims are picked up the next time you run /team trust on or rejoin.");
        } else {
            broadcast(team, "Team trust on " + nameOf(team.leader) + "'s claims was removed.");
        }
    }

    // ------------------------------------------------------------------ tab completion

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (command.getName().equalsIgnoreCase("tc") || !(sender instanceof Player player)) {
            return List.of();
        }
        List<String> out = new ArrayList<>();
        Team team = memberOf.get(player.getUniqueId());
        if (args.length == 1) {
            out.addAll(SUBCOMMANDS);
        } else if (args.length == 2) {
            switch (args[0].toLowerCase(Locale.ROOT)) {
                case "create" -> out.add("<name>");
                case "invite" -> {
                    for (Player online : Bukkit.getOnlinePlayers()) {
                        if (!memberOf.containsKey(online.getUniqueId()) && player.canSee(online)) {
                            out.add(online.getName());
                        }
                    }
                }
                case "accept", "join", "deny", "decline" -> {
                    for (String id : invitesFor(player.getUniqueId()).keySet()) {
                        Team invited = teams.get(id);
                        if (invited != null) {
                            out.add(invited.name);
                        }
                    }
                }
                case "kick", "transfer" -> {
                    if (team != null) {
                        for (UUID id : team.members) {
                            if (!id.equals(player.getUniqueId())) {
                                out.add(nameOf(id));
                            }
                        }
                    }
                }
                case "info" -> teams.values().forEach(t -> out.add(t.name));
                case "color", "colour" -> out.addAll(COLORS.keySet());
                case "trust" -> out.addAll(List.of("on", "off"));
                case "tag" -> out.add("<tag>");
                case "disband" -> out.add("confirm");
                default -> {
                }
            }
        }
        String typed = args[args.length - 1].toLowerCase(Locale.ROOT);
        out.removeIf(s -> !s.startsWith("<") && !s.toLowerCase(Locale.ROOT).startsWith(typed));
        return out;
    }

    // ------------------------------------------------------------------ events

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        Player player = event.getPlayer();
        if (!teamChat.contains(player.getUniqueId())) {
            return;
        }
        event.setCancelled(true);
        String message = PlainTextComponentSerializer.plainText().serialize(event.message());
        Bukkit.getScheduler().runTask(plugin, () -> teamMessage(player, message));
    }

    /** The player behind a damage source: the attacker itself, a projectile's shooter or a potion cloud's owner. */
    private static Player attacker(Entity damager) {
        if (damager instanceof Player player) {
            return player;
        }
        ProjectileSource source = null;
        if (damager instanceof Projectile projectile) {
            source = projectile.getShooter();
        } else if (damager instanceof AreaEffectCloud cloud) {
            source = cloud.getSource();
        }
        return source instanceof Player player ? player : null;
    }

    private boolean teammates(Player a, Player b) {
        if (a == null || b == null || a.equals(b)) {
            return false;
        }
        Team team = memberOf.get(a.getUniqueId());
        return team != null && team == memberOf.get(b.getUniqueId());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFriendlyFire(EntityDamageByEntityEvent event) {
        if (event.getEntity() instanceof Player victim && inSurvival(victim)
                && teammates(attacker(event.getDamager()), victim)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSplash(PotionSplashEvent event) {
        ThrownPotion potion = event.getPotion();
        if (!(potion.getShooter() instanceof Player thrower)) {
            return;
        }
        boolean harmful = potion.getEffects().stream()
                .anyMatch(e -> e.getType().getEffectCategory() == PotionEffectType.Category.HARMFUL);
        if (!harmful) {
            return;
        }
        for (LivingEntity hit : event.getAffectedEntities()) {
            if (hit instanceof Player victim && inSurvival(victim) && teammates(thrower, victim)) {
                event.setIntensity(victim, 0);
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Warmup warmup = warmups.get(event.getPlayer().getUniqueId());
        if (warmup == null) {
            return;
        }
        Location to = event.getTo();
        Location start = warmup.start();
        if (to.getWorld() != start.getWorld() || to.getBlockX() != start.getBlockX()
                || to.getBlockY() != start.getBlockY() || to.getBlockZ() != start.getBlockZ()) {
            cancelWarmup(event.getPlayer().getUniqueId(), "you moved");
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player player && warmups.containsKey(player.getUniqueId())) {
            cancelWarmup(player.getUniqueId(), "you took damage");
        }
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent event) {
        cancelWarmup(event.getPlayer().getUniqueId(), "you changed world");
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        cancelWarmup(event.getPlayer().getUniqueId(), null);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Team team = memberOf.get(event.getPlayer().getUniqueId());
        if (team != null && team.trust && team.leader.equals(event.getPlayer().getUniqueId())) {
            // Picks up claims the leader made since the last sync.
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                syncTrust(team);
                save();
            }, 40L);
        }
    }
}
