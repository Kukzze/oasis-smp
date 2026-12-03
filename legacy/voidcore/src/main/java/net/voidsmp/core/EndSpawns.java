package net.voidsmp.core;

import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.EntityType;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;

/** Replaces a share of natural Endermen in the outer End with Void mobs. */
final class EndSpawns implements Listener {

    private static final double CENTRAL_ISLAND_RADIUS = 250.0;
    private static final double KNIGHT_CHANCE = 0.15;
    private static final double STALKER_CHANCE = 0.10;

    private final VoidMobs mobs;

    EndSpawns(VoidMobs mobs) {
        this.mobs = mobs;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSpawn(CreatureSpawnEvent event) {
        Location location = event.getLocation();
        if (event.getEntityType() != EntityType.ENDERMAN
                || event.getSpawnReason() != CreatureSpawnEvent.SpawnReason.NATURAL
                || location.getWorld().getEnvironment() != World.Environment.THE_END
                || Math.hypot(location.getX(), location.getZ()) < CENTRAL_ISLAND_RADIUS) {
            return;
        }

        double roll = ThreadLocalRandom.current().nextDouble();
        if (roll < KNIGHT_CHANCE) {
            event.setCancelled(true);
            mobs.spawn(location, VoidMobs.Kind.KNIGHT);
        } else if (roll < KNIGHT_CHANCE + STALKER_CHANCE) {
            event.setCancelled(true);
            mobs.spawn(location, VoidMobs.Kind.STALKER);
        }
    }
}
