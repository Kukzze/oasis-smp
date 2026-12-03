package net.voidsmp.core;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;

final class VoidBossCommand implements CommandExecutor {

    private final VoidTyrantFight fight;

    VoidBossCommand(VoidTyrantFight fight) {
        this.fight = fight;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            return false;
        }
        switch (args[0].toLowerCase(java.util.Locale.ROOT)) {
            case "status" -> sender.sendMessage(fight.status());
            case "summon" -> sender.sendMessage(fight.summon());
            case "phase" -> {
                if (args.length != 2 || !args[1].matches("[2-4]")) {
                    return false;
                }
                sender.sendMessage(fight.forcePhase(Integer.parseInt(args[1])));
            }
            default -> {
                return false;
            }
        }
        return true;
    }
}
