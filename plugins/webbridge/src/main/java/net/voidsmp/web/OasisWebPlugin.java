package net.voidsmp.web;

import com.destroystokyo.paper.event.server.PaperServerListPingEvent;
import io.papermc.paper.event.player.AsyncChatEvent;
import io.papermc.paper.text.PaperComponents;
import java.io.File;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.regex.Pattern;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.Statistic;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerAdvancementDoneEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.metadata.MetadataValue;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Publishes a public snapshot of the server for the website: online players with their in-game name tags,
 * every known player with their level, and the public chat feed (chat, joins, leaves, deaths, advancements).
 * Commands, private messages and console output are never recorded.
 *
 * The snapshot is served as the MOTD of a status ping whose handshake host is {@link #BRIDGE_HOST}, so the
 * website reaches it through the normal game address without another port or tunnel. Normal pings are untouched.
 * Vanished players and players with the exclude permission are left out of every list.
 */
public final class OasisWebPlugin extends JavaPlugin implements Listener {
    private static final String BRIDGE_HOST = "oasis-web.bridge";
    private static final int MAX_FEED = 80;
    private static final int MAX_TEXT = 220;
    /** The status response is a JSON string limited to 32767 characters, and the snapshot is escaped once more inside it. */
    private static final int MAX_ESCAPED = 28000;
    private static final int MAX_KNOWN = 60;
    /** Three integers in a row, separated by spaces and/or commas, e.g. "120 64 -300" or "120, 64, -300". */
    private static final Pattern COORDINATES = Pattern.compile(
            "(?<![\\w.])[-+]?\\d{1,8}(?:\\s*,\\s*|\\s+)[-+]?\\d{1,8}(?:\\s*,\\s*|\\s+)[-+]?\\d{1,8}(?![\\w.])");
    @SuppressWarnings("deprecation")
    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();

    private record Known(UUID id, String name, long seen, long first, long xp) {}

    private final Deque<String> feed = new ConcurrentLinkedDeque<>();
    /** Last time each player appeared in the public online list, so hidden sessions never refresh "seen". */
    private final Map<UUID, Long> lastVisible = new ConcurrentHashMap<>();
    private final Set<UUID> excluded = ConcurrentHashMap.newKeySet();
    private volatile String snapshot = "{}";
    private volatile List<Known> known = List.of();
    private int bridgePort;
    private String excludePermission;
    private boolean exposeHealth;
    private boolean exposeIdle;
    private boolean exposeDimension;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        bridgePort = getConfig().getInt("bridge-port", 41337);
        excludePermission = getConfig().getString("exclude-permission", "oasisweb.hidden");
        exposeHealth = getConfig().getBoolean("expose-health", false);
        exposeIdle = getConfig().getBoolean("expose-idle", false);
        exposeDimension = getConfig().getBoolean("expose-dimension", true);
        loadExcluded();
        loadFeed();
        Bukkit.getPluginManager().registerEvents(this, this);
        Bukkit.getScheduler().runTaskTimerAsynchronously(this, this::loadKnown, 0L, 1200L);
        Bukkit.getScheduler().runTaskTimer(this, this::refresh, 20L, 100L);
    }

    @Override
    public void onDisable() {
        getDataFolder().mkdirs();
        try {
            Files.write(feedFile().toPath(), new ArrayList<>(feed), StandardCharsets.UTF_8);
        } catch (IOException e) {
            getLogger().warning("Could not save the chat feed: " + e.getMessage());
        }
        try {
            Files.write(excludedFile().toPath(), excluded.stream().map(UUID::toString).toList(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            getLogger().warning("Could not save the excluded player list: " + e.getMessage());
        }
    }

    // ------------------------------------------------------------------ feed

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        if (!isExcluded(event.getPlayer())) {
            push("chat", event.getPlayer().getName(), hideCoordinates(PLAIN.serialize(event.message())));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        if (event.joinMessage() != null && !isExcluded(event.getPlayer())) {
            push("join", event.getPlayer().getName(), null);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        if (!isHidden(player)) {
            lastVisible.put(player.getUniqueId(), System.currentTimeMillis());
        }
        if (event.quitMessage() != null && !isExcluded(player)) {
            push("quit", player.getName(), null);
        }
    }

    /** Remembers the end of the previous session while the player is still offline, as a fallback for a hidden login. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onPreLogin(AsyncPlayerPreLoginEvent event) {
        if (event.getLoginResult() == AsyncPlayerPreLoginEvent.Result.ALLOWED) {
            lastVisible.putIfAbsent(event.getUniqueId(), Bukkit.getOfflinePlayer(event.getUniqueId()).getLastSeen());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) {
        Component message = event.deathMessage();
        if (message != null && !isExcluded(event.getEntity())) {
            push("death", event.getEntity().getName(), PLAIN.serialize(message));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onAdvancement(PlayerAdvancementDoneEvent event) {
        Component message = event.message();
        if (message != null && !isExcluded(event.getPlayer())) {
            push("adv", event.getPlayer().getName(), PLAIN.serialize(message));
        }
    }

    private static String hideCoordinates(String text) {
        return COORDINATES.matcher(text).replaceAll("[hidden]");
    }

    private void push(String kind, String name, String text) {
        StringBuilder entry = new StringBuilder(96).append("{\"t\":").append(System.currentTimeMillis())
                .append(",\"k\":\"").append(kind).append("\",\"n\":").append(quote(name));
        if (text != null) {
            String trimmed = text.length() > MAX_TEXT ? text.substring(0, MAX_TEXT) + "..." : text;
            entry.append(",\"m\":").append(quote(trimmed));
        }
        feed.addLast(entry.append('}').toString());
        while (feed.size() > MAX_FEED) {
            feed.pollFirst();
        }
    }

    private File feedFile() {
        return new File(getDataFolder(), "feed.jsonl");
    }

    private File excludedFile() {
        return new File(getDataFolder(), "excluded.txt");
    }

    /** Permissions of offline players cannot be checked, so excluded players are remembered across restarts. */
    private void loadExcluded() {
        File file = excludedFile();
        if (!file.isFile()) {
            return;
        }
        try {
            for (String line : Files.readAllLines(file.toPath(), StandardCharsets.UTF_8)) {
                try {
                    excluded.add(UUID.fromString(line.trim()));
                } catch (IllegalArgumentException ignored) {
                    // blank or malformed line
                }
            }
        } catch (IOException e) {
            getLogger().warning("Could not read the excluded player list: " + e.getMessage());
        }
    }

    private void loadFeed() {
        File file = feedFile();
        if (!file.isFile()) {
            return;
        }
        try {
            List<String> lines = Files.readAllLines(file.toPath(), StandardCharsets.UTF_8);
            for (String line : lines.subList(Math.max(0, lines.size() - MAX_FEED), lines.size())) {
                if (line.startsWith("{")) {
                    // entries saved before the coordinate filter existed are cleaned on load
                    feed.addLast(line.contains("\"k\":\"chat\"") ? hideCoordinates(line) : line);
                }
            }
        } catch (IOException e) {
            getLogger().warning("Could not read the chat feed: " + e.getMessage());
        }
    }

    // ------------------------------------------------------------------ snapshot

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPing(PaperServerListPingEvent event) {
        InetSocketAddress host = event.getClient().getVirtualHost();
        // tunnels such as playit only pass handshakes for their own host name, so the website marks its ping by port
        if (host != null && (host.getPort() == bridgePort || BRIDGE_HOST.equalsIgnoreCase(host.getHostString()))) {
            event.motd(Component.text(snapshot));
        }
    }

    /** Runs on the main thread every five seconds. */
    private void refresh() {
        long now = System.currentTimeMillis();
        Set<UUID> visible = new HashSet<>();
        StringBuilder out = new StringBuilder(16384).append("{\"v\":1,\"t\":").append(now);
        out.append(",\"tps\":").append(String.format(Locale.ROOT, "%.1f", Math.min(20.0, Bukkit.getTPS()[0])));
        out.append(",\"mspt\":").append(String.format(Locale.ROOT, "%.1f", Bukkit.getAverageTickTime()));
        out.append(",\"max\":").append(Bukkit.getMaxPlayers()).append(",\"online\":[");
        boolean first = true;
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (isHidden(player)) {
                continue;
            }
            visible.add(player.getUniqueId());
            lastVisible.put(player.getUniqueId(), now);
            if (!first) {
                out.append(',');
            }
            first = false;
            out.append("{\"n\":").append(quote(player.getName()))
                    .append(",\"d\":").append(segments(player.displayName()));
            if (exposeDimension) {
                out.append(",\"w\":\"").append(dimension(player.getWorld())).append('"');
            }
            if (exposeHealth) {
                out.append(",\"hp\":").append(Math.round(player.getHealth()));
            }
            out.append(",\"ping\":").append(player.getPing());
            if (exposeIdle) {
                out.append(",\"idle\":").append(player.getIdleDuration().toSeconds());
            }
            out.append(",\"kills\":").append(player.getStatistic(Statistic.PLAYER_KILLS))
                    .append(",\"deaths\":").append(player.getStatistic(Statistic.DEATHS))
                    .append(",\"mins\":").append(player.getStatistic(Statistic.PLAY_ONE_MINUTE) / 1200)
                    .append('}');
        }
        out.append("],\"players\":[");
        String middle = "],\"feed\":[";
        String end = "]}";
        List<String> players = buildKnown(visible, now);
        List<String> entries = new ArrayList<>(feed);

        // the feed is trimmed first (oldest entries go), then the known-player list (least recently seen go)
        int budget = MAX_ESCAPED - escapedLength(out) - escapedLength(middle) - escapedLength(end);
        for (String p : players) {
            budget -= escapedLength(p) + 1;
        }
        while (budget < 0 && !players.isEmpty()) {
            budget += escapedLength(players.removeLast()) + 1;
        }
        Deque<String> kept = new ArrayDeque<>();
        for (int i = entries.size() - 1; i >= 0; i--) {
            budget -= escapedLength(entries.get(i)) + 1;
            if (budget < 0) {
                break;
            }
            kept.addFirst(entries.get(i));
        }
        out.append(String.join(",", players)).append(middle).append(String.join(",", kept)).append(end);
        snapshot = out.toString();
    }

    private List<String> buildKnown(Set<UUID> visible, long now) {
        List<Known> list = new ArrayList<>();
        for (Known k : known) {
            if (excluded.contains(k.id())) {
                continue;
            }
            long seen;
            if (visible.contains(k.id())) {
                seen = now;
            } else if (Bukkit.getPlayer(k.id()) != null) {
                // online but hidden: the server reports the current time for online players, which would reveal them
                seen = lastVisible.getOrDefault(k.id(), k.first());
            } else {
                seen = lastVisible.getOrDefault(k.id(), k.seen());
            }
            list.add(new Known(k.id(), k.name(), seen, k.first(), k.xp()));
        }
        list.sort(Comparator.comparingLong(Known::seen).reversed());
        List<String> out = new ArrayList<>();
        for (int i = 0; i < Math.min(MAX_KNOWN, list.size()); i++) {
            Known k = list.get(i);
            out.add("{\"n\":" + quote(k.name()) + ",\"xp\":" + k.xp() + ",\"seen\":" + k.seen() + ",\"first\":" + k.first() + "}");
        }
        return out;
    }

    /** Runs asynchronously once a minute: reading every player data file and levels.yml is too slow for the main thread. */
    private void loadKnown() {
        Map<UUID, Long> xp = new HashMap<>();
        File levels = new File(getDataFolder().getParentFile(), "OasisCore/levels.yml");
        ConfigurationSection players = YamlConfiguration.loadConfiguration(levels).getConfigurationSection("players");
        if (players != null) {
            for (String key : players.getKeys(false)) {
                try {
                    xp.put(UUID.fromString(key), players.getLong(key + ".xp"));
                } catch (IllegalArgumentException ignored) {
                    // not a player entry
                }
            }
        }
        List<Known> list = new ArrayList<>();
        for (OfflinePlayer p : Bukkit.getOfflinePlayers()) {
            String name = p.getName();
            if (name != null) {
                list.add(new Known(p.getUniqueId(), name, p.getLastSeen(), p.getFirstPlayed(), xp.getOrDefault(p.getUniqueId(), 0L)));
            }
        }
        known = List.copyOf(list);
    }

    // ------------------------------------------------------------------ helpers

    private boolean isHidden(Player player) {
        return vanished(player) || isExcluded(player);
    }

    private boolean isExcluded(Player player) {
        if (!excludePermission.isEmpty() && player.hasPermission(excludePermission)) {
            excluded.add(player.getUniqueId());
            return true;
        }
        excluded.remove(player.getUniqueId());
        return false;
    }

    @SuppressWarnings("deprecation") // vanish plugins publish their state through player metadata
    private static boolean vanished(Player player) {
        for (MetadataValue value : player.getMetadata("vanished")) {
            if (value.asBoolean()) {
                return true;
            }
        }
        return false;
    }

    private static String dimension(World world) {
        return switch (world.getEnvironment()) {
            case NETHER -> "nether";
            case THE_END -> "end";
            default -> "overworld";
        };
    }

    /** Flattens a component into [text, "#rrggbb", bold] runs so the site can redraw the in-game name tag. */
    private static String segments(Component root) {
        StringBuilder out = new StringBuilder("[");
        flatten(root, Style.empty(), out);
        if (out.charAt(out.length() - 1) == ',') {
            out.setLength(out.length() - 1);
        }
        return out.append(']').toString();
    }

    private static void flatten(Component component, Style inherited, StringBuilder out) {
        Style style = component.style().merge(inherited, Style.Merge.Strategy.IF_ABSENT_ON_TARGET);
        String text = component instanceof TextComponent t ? t.content() : PLAIN.serialize(component.children(List.of()));
        if (!text.isEmpty()) {
            TextColor color = style.color();
            out.append('[').append(quote(text)).append(',').append(quote(color == null ? "" : color.asHexString()))
                    .append(',').append(style.decoration(TextDecoration.BOLD) == TextDecoration.State.TRUE ? 1 : 0)
                    .append("],");
        }
        for (Component child : component.children()) {
            flatten(child, style, out);
        }
    }

    /** Length of the value once written as a JSON string, counting the HTML-safe escapes some serializers add. */
    private static int escapedLength(CharSequence value) {
        int length = 2;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '"' || c == '\\' || c == '\n' || c == '\r' || c == '\t' || c == '\b' || c == '\f') {
                length += 2;
            } else if (c < 0x20 || c == '<' || c == '>' || c == '&' || c == '=' || c == '\'' || c == 0x2028 || c == 0x2029) {
                length += 6;
            } else {
                length++;
            }
        }
        return length;
    }

    private static String quote(String value) {
        StringBuilder out = new StringBuilder(value.length() + 2).append('"');
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (c < 0x20) {
                        out.append(String.format(Locale.ROOT, "\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        return out.append('"').toString();
    }
}
