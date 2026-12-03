package net.voidsmp.core;

import java.io.IOException;
import java.util.List;
import java.util.Locale;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;

final class SkyIslandsCommand implements CommandExecutor {

    private final SkyIslands islands;

    SkyIslandsCommand(SkyIslands islands) {
        this.islands = islands;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length != 1) {
            return false;
        }
        try {
            switch (args[0].toLowerCase(Locale.ROOT)) {
                case "build" -> {
                    World overworld = Bukkit.getWorlds().getFirst();
                    sender.sendMessage(islands.build(overworld, sender::sendMessage));
                }
                case "list" -> {
                    List<String> lines = islands.list();
                    sender.sendMessage(lines.isEmpty() ? "No sky islands have been built." : String.join("\n", lines));
                }
                default -> {
                    return false;
                }
            }
        } catch (IOException e) {
            sender.sendMessage("Sky islands failed: " + e.getMessage());
        }
        return true;
    }
}
