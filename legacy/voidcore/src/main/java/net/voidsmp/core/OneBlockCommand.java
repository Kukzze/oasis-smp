package net.voidsmp.core;

import java.util.Locale;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;

final class OneBlockCommand implements CommandExecutor {

    private final OneBlock oneBlock;
    private final SkyCitadel citadel;
    private final ImageArt images;

    OneBlockCommand(OneBlock oneBlock, SkyCitadel citadel, ImageArt images) {
        this.oneBlock = oneBlock;
        this.citadel = citadel;
        this.images = images;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            return false;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "status" -> sender.sendMessage(oneBlock.status());
            case "village" -> sender.sendMessage(oneBlock.buildVillage());
            case "image" -> {
                if (args.length != 5) {
                    return false;
                }
                org.bukkit.entity.Player target = org.bukkit.Bukkit.getPlayerExact(args[4]);
                if (target == null) {
                    sender.sendMessage("Player " + args[4] + " is not online.");
                    return true;
                }
                try {
                    sender.sendMessage(images.giveMaps(args[1], Integer.parseInt(args[2]), Integer.parseInt(args[3]), target));
                } catch (java.io.IOException | NumberFormatException e) {
                    sender.sendMessage("Image map failed: " + e.getMessage());
                }
            }
            case "skyart" -> {
                if (args.length != 2) {
                    return false;
                }
                try {
                    sender.sendMessage(images.skyArt(args[1], org.bukkit.Bukkit.getWorlds().getFirst()));
                } catch (java.io.IOException e) {
                    sender.sendMessage("Sky art failed: " + e.getMessage());
                }
            }
            case "citadel" -> sender.sendMessage(citadel.build(org.bukkit.Bukkit.getWorlds().getFirst()));
            case "phase", "fastmine", "lucky" -> {
                if (args.length != 2) {
                    return false;
                }
                int value;
                try {
                    value = Integer.parseInt(args[1]);
                } catch (NumberFormatException e) {
                    return false;
                }
                if (sub.equals("phase") && value >= 1 && value <= OneBlock.phaseCount()) {
                    sender.sendMessage(oneBlock.jumpTo(value));
                } else if (sub.equals("lucky") && value >= 0 && value <= 120) {
                    sender.sendMessage(oneBlock.lucky(value));
                } else if (sub.equals("fastmine") && value >= 0 && value <= 120) {
                    sender.sendMessage(oneBlock.fastMine(value));
                } else {
                    return false;
                }
            }
            default -> {
                return false;
            }
        }
        return true;
    }
}
