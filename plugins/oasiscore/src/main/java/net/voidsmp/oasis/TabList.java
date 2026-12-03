package net.voidsmp.oasis;

import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.Statistic;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Tab list header (server info) and a personal footer with the viewer's own stats: rank, level progress, kills,
 * deaths, mobs killed, distance travelled, time played, balance, ping and their join number.
 */
final class TabList implements Listener {

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.builder().character('&').hexColors().build();
    private static final List<Statistic> DISTANCE = List.of(
            Statistic.WALK_ONE_CM, Statistic.SPRINT_ONE_CM, Statistic.CROUCH_ONE_CM, Statistic.SWIM_ONE_CM,
            Statistic.WALK_ON_WATER_ONE_CM, Statistic.WALK_UNDER_WATER_ONE_CM, Statistic.CLIMB_ONE_CM, Statistic.FLY_ONE_CM,
            Statistic.AVIATE_ONE_CM, Statistic.HORSE_ONE_CM, Statistic.BOAT_ONE_CM, Statistic.MINECART_ONE_CM,
            Statistic.PIG_ONE_CM, Statistic.STRIDER_ONE_CM, Statistic.FALL_ONE_CM);

    private final JavaPlugin plugin;
    private final Levels levels;
    private final Extras extras;
    private final Map<UUID, Integer> joinNumber = new HashMap<>();

    TabList(JavaPlugin plugin, Levels levels, Extras extras) {
        this.plugin = plugin;
        this.levels = levels;
        this.extras = extras;
    }

    void enable() {
        numberPlayers();
        Bukkit.getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, this::refresh, 30L, 40L);
    }

    /** Join numbers follow first-join time; recomputed only when someone new joins. */
    private void numberPlayers() {
        OfflinePlayer[] all = Bukkit.getOfflinePlayers();
        Arrays.sort(all, Comparator.comparingLong(OfflinePlayer::getFirstPlayed));
        joinNumber.clear();
        for (int i = 0; i < all.length; i++) {
            joinNumber.put(all[i].getUniqueId(), i + 1);
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        if (!joinNumber.containsKey(event.getPlayer().getUniqueId())) {
            numberPlayers();
        }
    }

    private static String duration(int ticks) {
        long minutes = ticks / 20L / 60L;
        long days = minutes / 1440;
        long hours = minutes / 60 % 24;
        return (days > 0 ? days + "d " : "") + hours + "h " + minutes % 60 + "m";
    }

    private static String distance(Player player) {
        long cm = 0;
        for (Statistic stat : DISTANCE) {
            cm += player.getStatistic(stat);
        }
        double km = cm / 100_000.0;
        return km >= 1 ? String.format("%.1f km", km) : (cm / 100) + " m";
    }

    private static String pingColor(int ping) {
        return ping < 80 ? "&a" : ping < 160 ? "&e" : ping < 300 ? "&6" : "&c";
    }

    private static String tpsColor(double tps) {
        return tps >= 19 ? "&a" : tps >= 16 ? "&e" : "&c";
    }

    private void refresh() {
        int online = Bukkit.getOnlinePlayers().size();
        double tps = Math.min(20.0, Bukkit.getTPS()[0]);
        String title = plugin.getConfig().getString("tab-list.title", "");
        String address = plugin.getConfig().getString("tab-list.address", "");
        Component header = LEGACY.deserialize(
                (title.isEmpty() ? "" : title + "\n")
                + (address.isEmpty() ? "" : "&7" + address + "\n")
                + "&7Online &a" + online + "&8/&7" + Bukkit.getMaxPlayers() + "   &7TPS " + tpsColor(tps) + String.format("%.1f", tps) + "\n");
        for (Player player : Bukkit.getOnlinePlayers()) {
            UUID id = player.getUniqueId();
            long total = levels.xp(id);
            int level = Levels.levelOf(total);
            Levels.Rank rank = Levels.rankOf(level);
            String progress;
            if (level >= Levels.MAX_LEVEL) {
                progress = "&6MAX";
            } else {
                long from = Levels.xpFor(level);
                long need = Levels.xpFor(level + 1) - from;
                int filled = (int) Math.min(15, (total - from) * 15 / need);
                progress = "&a" + "|".repeat(filled) + "&8" + "|".repeat(15 - filled) + " &7" + (total - from) + "/" + need + " XP";
            }
            int ping = player.getPing();
            Component footer = LEGACY.deserialize(
                    "\n" + rank.color() + rank.name() + " &7Level &f" + level + "  " + progress + "\n"
                    + "&c⚔ &7Players killed &f" + player.getStatistic(Statistic.PLAYER_KILLS)
                    + "   &4☠ &7Deaths &f" + player.getStatistic(Statistic.DEATHS)
                    + "   &2☣ &7Mobs killed &f" + player.getStatistic(Statistic.MOB_KILLS) + "\n"
                    + "&b➹ &7Travelled &f" + distance(player)
                    + "   &e⌚ &7Played &f" + duration(player.getStatistic(Statistic.PLAY_ONE_MINUTE))
                    + "   &a$ &7Balance &f" + extras.money(extras.balance(player)) + "\n"
                    + "&7Ping " + pingColor(ping) + ping + "ms"
                    + "   &7Player &f#" + joinNumber.getOrDefault(id, 0) + "\n"
                    + "&8/daily  /shop  /ah  /level  /titles  /team  /tpa");
            player.sendPlayerListHeaderAndFooter(header, footer);
        }
    }
}
