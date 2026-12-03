package net.voidsmp.core;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.world.LootGenerateEvent;
import org.bukkit.inventory.ItemStack;

/** Rolls every naturally generated container loot table one extra time. */
final class BonusLoot implements Listener {

    private static final int EXTRA_ROLLS = 1;

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onLootGenerate(LootGenerateEvent event) {
        if (event.isPlugin() || event.getInventoryHolder() == null) {
            return;
        }
        List<ItemStack> loot = new ArrayList<>(event.getLoot());
        for (int i = 0; i < EXTRA_ROLLS; i++) {
            loot.addAll(event.getLootTable().populateLoot(ThreadLocalRandom.current(), event.getLootContext()));
        }
        event.setLoot(loot);
    }
}
