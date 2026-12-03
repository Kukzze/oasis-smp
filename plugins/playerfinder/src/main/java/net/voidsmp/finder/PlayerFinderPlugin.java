package net.voidsmp.finder;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;

/** Keeps every player's tab-list entry showing their dimension and ping (optionally coordinates) and adds a /where overview. */
public final class PlayerFinderPlugin extends JavaPlugin implements CommandExecutor {

    private static final String[] DIRECTIONS = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};

    private final Set<String> hiddenWorlds = new HashSet<>();
    private boolean tabCoordinates;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        tabCoordinates = getConfig().getBoolean("tab-coordinates", false);
        for (String name : getConfig().getStringList("hidden-worlds")) {
            hiddenWorlds.add(name.toLowerCase(Locale.ROOT));
        }
        var command = getCommand("where");
        if (command != null) {
            command.setExecutor(this);
        }
        Bukkit.getScheduler().runTaskTimer(this, this::refreshTabList, 20L, 40L);
    }

    @Override
    public void onDisable() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            player.playerListName(null);
        }
    }

    private void refreshTabList() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            Location at = player.getLocation();
            // displayName carries the player's title (set by OasisCore); it is the plain name otherwise
            Component entry = player.displayName()
                    .append(Component.text("  " + dimensionTag(at.getWorld()), dimensionColor(at.getWorld())));
            if (tabCoordinates && !isHidden(at.getWorld())) {
                entry = entry.append(Component.text(" " + coordinates(at), NamedTextColor.GRAY));
            }
            player.playerListName(entry.append(Component.text("  " + player.getPing() + "ms", pingColor(player.getPing()))));
        }
    }

    private static NamedTextColor pingColor(int ping) {
        return ping < 80 ? NamedTextColor.GREEN : ping < 160 ? NamedTextColor.YELLOW : ping < 300 ? NamedTextColor.GOLD : NamedTextColor.RED;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        List<? extends Player> players = Bukkit.getOnlinePlayers().stream()
                .filter(target -> !(sender instanceof Player self && !self.canSee(target)))
                .toList();
        sender.sendMessage(Component.text("Players online (" + players.size() + ")", NamedTextColor.AQUA, TextDecoration.BOLD));
        for (Player target : players) {
            Location at = target.getLocation();
            Component line = Component.text(" " + target.getName(), NamedTextColor.WHITE)
                    .append(Component.text("  " + dimensionTag(at.getWorld()), dimensionColor(at.getWorld())));
            if (isHidden(at.getWorld())) {
                sender.sendMessage(line);
                continue;
            }
            line = line.append(Component.text(" " + coordinates(at), NamedTextColor.GRAY));
            if (sender instanceof Player self && !self.equals(target)) {
                line = line.append(relative(self.getLocation(), at));
            }
            sender.sendMessage(line);
        }
        return true;
    }

    private static Component relative(Location from, Location to) {
        if (!from.getWorld().equals(to.getWorld())) {
            return Component.text("  (other dimension)", NamedTextColor.DARK_GRAY);
        }
        double dx = to.getX() - from.getX();
        double dz = to.getZ() - from.getZ();
        long distance = Math.round(Math.hypot(dx, dz));
        double angle = Math.toDegrees(Math.atan2(-dx, dz));
        int sector = Math.floorMod((int) Math.round(angle / 45.0), 8);
        return Component.text("  " + distance + "m " + DIRECTIONS[sector], NamedTextColor.YELLOW);
    }

    private static String coordinates(Location at) {
        return at.getBlockX() + " " + at.getBlockY() + " " + at.getBlockZ();
    }

    private boolean isHidden(World world) {
        return hiddenWorlds.contains(world.getName().toLowerCase(Locale.ROOT));
    }

    private String dimensionTag(World world) {
        if (isHidden(world)) {
            String name = world.getName();
            return "[" + Character.toUpperCase(name.charAt(0)) + name.substring(1) + "]";
        }
        return switch (world.getEnvironment()) {
            case NETHER -> "[Nether]";
            case THE_END -> "[End]";
            default -> "[World]";
        };
    }

    private static NamedTextColor dimensionColor(World world) {
        return switch (world.getEnvironment()) {
            case NETHER -> NamedTextColor.RED;
            case THE_END -> NamedTextColor.LIGHT_PURPLE;
            default -> NamedTextColor.GREEN;
        };
    }
}
