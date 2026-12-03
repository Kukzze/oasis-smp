package net.voidsmp.core;

import java.util.Objects;
import org.bukkit.Bukkit;
import org.bukkit.GameRules;
import org.bukkit.World;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;

public final class VoidCorePlugin extends JavaPlugin {

    private VoidTyrantFight fight;
    private OneBlock oneBlock;

    @Override
    public ChunkGenerator getDefaultWorldGenerator(String worldName, String id) {
        return new VoidGenerator();
    }

    @Override
    public void onEnable() {
        VoidMobs mobs = new VoidMobs(this);
        fight = new VoidTyrantFight(this, mobs);
        GodVillage village = new GodVillage(this);
        oneBlock = new OneBlock(this, village);
        SkyCitadel citadel = new SkyCitadel(this);
        ImageArt images = new ImageArt(this);

        PluginManager plugins = getServer().getPluginManager();
        plugins.registerEvents(new CommandGate(), this);
        plugins.registerEvents(new EndSpawns(mobs), this);
        plugins.registerEvents(new BonusLoot(), this);
        plugins.registerEvents(fight, this);
        plugins.registerEvents(oneBlock, this);
        plugins.registerEvents(village, this);
        plugins.registerEvents(citadel, this);
        plugins.registerEvents(images, this);

        Objects.requireNonNull(getCommand("voidboss")).setExecutor(new VoidBossCommand(fight));
        Objects.requireNonNull(getCommand("oneblock")).setExecutor(new OneBlockCommand(oneBlock, citadel, images));

        // Loaded at STARTUP to provide the world generator, so world setup waits for the first tick.
        Bukkit.getScheduler().runTask(this, () -> {
            for (World world : Bukkit.getWorlds()) {
                world.setGameRule(GameRules.KEEP_INVENTORY, true);
                world.setGameRule(GameRules.RESPAWN_RADIUS, 0);
            }
            fight.start();
            oneBlock.start();
            citadel.start();
            images.start();
        });
    }

    @Override
    public void onDisable() {
        if (fight != null) {
            fight.shutdown();
        }
        if (oneBlock != null) {
            oneBlock.save();
        }
    }
}
