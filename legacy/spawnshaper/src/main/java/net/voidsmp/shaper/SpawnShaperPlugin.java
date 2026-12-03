package net.voidsmp.shaper;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Level;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

/**
 * One-off world shaping for the spawn town.
 *
 * <ul>
 * <li>{@code shape scan <x> <z> <radius> [base=<y>] [ignore=a,b]}: measure only and write before.png</li>
 * <li>{@code shape run <x> <z> <radius> [base=<y>] [ignore=a,b]}: build the plateau</li>
 * <li>{@code shape cave <x> <z>}: stronghold, cavern, dungeons and a spiral way down</li>
 * <li>{@code shape stop}</li>
 * </ul>
 *
 * Every job runs a slice of work each tick within a fixed time budget, so the server keeps ticking.
 */
public final class SpawnShaperPlugin extends JavaPlugin {

    /** A long job that does a slice of work every tick until it reports that it is finished. */
    interface Job {
        boolean step(long deadline);
    }

    private static final long BUDGET_NANOS = 25_000_000L;

    private BukkitTask task;

    @Override
    public void onDisable() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String mode = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "";
        if (mode.equals("stop")) {
            onDisable();
            sender.sendMessage("Shaper stopped.");
            return true;
        }
        if (task != null) {
            sender.sendMessage("A job is already running.");
            return true;
        }
        Map<String, String> options = new HashMap<>();
        for (int k = 1; k < args.length; k++) {
            int eq = args[k].indexOf('=');
            if (eq > 0) {
                options.put(args[k].substring(0, eq).toLowerCase(Locale.ROOT), args[k].substring(eq + 1));
            }
        }
        World world = Bukkit.getWorlds().get(0);
        try {
            Job job = switch (mode) {
                case "scan", "run" -> new Plateau(getLogger(), getDataFolder(), world,
                        Integer.parseInt(args[1]), Integer.parseInt(args[2]), Integer.parseInt(args[3]),
                        options.containsKey("base") ? Integer.parseInt(options.get("base")) : Terrain.NONE,
                        options.getOrDefault("ignore", ""), mode.equals("run"));
                case "cave" -> new Cave(this, world, Integer.parseInt(args[1]), Integer.parseInt(args[2]));
                default -> null;
            };
            if (job == null) {
                usage(sender);
                return true;
            }
            start(job);
            sender.sendMessage("Started " + mode + ".");
        } catch (IndexOutOfBoundsException | IllegalArgumentException e) {
            usage(sender);
        }
        return true;
    }

    private static void usage(CommandSender sender) {
        sender.sendMessage("Usage: shape <scan|run> <x> <z> <radius> [base=<y>] [ignore=a,b] | shape cave <x> <z> | shape stop");
    }

    private void start(Job job) {
        task = Bukkit.getScheduler().runTaskTimer(this, () -> {
            boolean done;
            try {
                done = job.step(System.nanoTime() + BUDGET_NANOS);
            } catch (RuntimeException e) {
                getLogger().log(Level.SEVERE, "Job failed", e);
                done = true;
            }
            if (done && task != null) {
                task.cancel();
                task = null;
            }
        }, 1L, 1L);
    }
}
