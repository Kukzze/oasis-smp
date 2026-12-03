package net.voidsmp.blastguard;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Wither;
import org.bukkit.entity.WitherSkull;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.hanging.HangingBreakEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;

/**
 * Stops explosions from breaking blocks in the configured worlds. Creepers, TNT, beds and respawn anchors still
 * damage entities as usual; only terrain, builds and hanging items (frames, paintings) are protected.
 */
public final class BlastGuardPlugin extends JavaPlugin implements Listener, CommandExecutor {

    private final Set<String> protectedWorlds = new HashSet<>();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        loadWorlds();
        getServer().getPluginManager().registerEvents(this, this);
        var command = getCommand("blastguard");
        if (command != null) {
            command.setExecutor(this);
        }
    }

    private void loadWorlds() {
        reloadConfig();
        List<String> worlds = getConfig().getStringList("protected-worlds");
        protectedWorlds.clear();
        protectedWorlds.addAll(worlds);
        getLogger().info("Explosions cannot break blocks in: " + protectedWorlds);
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (args.length != 1 || !args[0].equalsIgnoreCase("reload")) {
            return false;
        }
        loadWorlds();
        sender.sendMessage("BlastGuard reloaded. Protected worlds: " + protectedWorlds);
        return true;
    }

    private boolean isProtected(World world) {
        return world != null && protectedWorlds.contains(world.getName());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        if (isProtected(event.getLocation().getWorld())) {
            event.blockList().clear();
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        if (isProtected(event.getBlock().getWorld())) {
            event.blockList().clear();
        }
    }

    /** A wither tears through the blocks around it without an explosion event. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onWitherBreak(EntityChangeBlockEvent event) {
        if ((event.getEntity() instanceof Wither || event.getEntity() instanceof WitherSkull) && isProtected(event.getBlock().getWorld())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHangingBreak(HangingBreakEvent event) {
        if (event.getCause() == HangingBreakEvent.RemoveCause.EXPLOSION && isProtected(event.getEntity().getWorld())) {
            event.setCancelled(true);
        }
    }
}
