package net.voidsmp.oasis;

import java.util.Set;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.plugin.java.JavaPlugin;

public final class OasisVoidPlugin extends JavaPlugin {
    private static final Set<String> REALMS = Set.of("lobby", "oneblock", "skyblock", "pvp");

    @Override
    public ChunkGenerator getDefaultWorldGenerator(String name, String id) {
        return REALMS.contains(name) || (name.startsWith("minecraft:") && REALMS.contains(name.substring(10)))
                ? new VoidChunkGenerator() : null;
    }
}
