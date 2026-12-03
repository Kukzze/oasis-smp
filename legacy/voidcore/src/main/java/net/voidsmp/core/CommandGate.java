package net.voidsmp.core;

import java.util.Locale;
import java.util.Set;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerCommandSendEvent;

/** Restricts every command to operators, except the skin command. */
final class CommandGate implements Listener {

    private static final Set<String> PUBLIC_COMMANDS = Set.of("skin");

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        if (event.getPlayer().isOp() || PUBLIC_COMMANDS.contains(label(event.getMessage()))) {
            return;
        }
        event.setCancelled(true);
        event.getPlayer().sendMessage(Component.text("Only operators can use commands.", NamedTextColor.RED));
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onCommandList(PlayerCommandSendEvent event) {
        if (!event.getPlayer().isOp()) {
            event.getCommands().retainAll(PUBLIC_COMMANDS);
        }
    }

    private static String label(String message) {
        String body = message.startsWith("/") ? message.substring(1) : message;
        int space = body.indexOf(' ');
        String label = space < 0 ? body : body.substring(0, space);
        return label.toLowerCase(Locale.ROOT);
    }
}
