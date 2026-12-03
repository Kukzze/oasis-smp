package net.voidsmp.oasis;

import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Axis;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.data.Orientable;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.TextDisplay;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Lobby spawn and realm gates inside the pasted citadel. Positions live in plugins/OasisCore/lobby.yml
 * and are set in game with /oasis setspawn and /oasis setgate.
 */
final class CitadelGates {

    record Type(String world, String title, String subtitle, Material trim, String label) {}

    /** A placed gate: centre column, base Y (feet level) and the axis the portal plane runs along. */
    record Gate(String id, int x, int y, int z, Axis axis) {}

    static final Map<String, Type> TYPES = new LinkedHashMap<>();
    static {
        TYPES.put("survival", new Type(HubManager.SURVIVAL_WORLD, "Survival SMP", "Resuming at your saved location...",
                Material.MOSSY_STONE_BRICKS, "§a§lSURVIVAL SMP"));
        TYPES.put("oneblock", new Type(HubManager.ONEBLOCK_WORLD, "OneBlock", "Prepare to mine!",
                Material.GOLD_BLOCK, "§6§lONEBLOCK"));
        TYPES.put("skyblock", new Type(HubManager.SKYBLOCK_WORLD, "Skyblock", "Welcome to your floating island!",
                Material.PRISMARINE_BRICKS, "§b§lSKYBLOCK"));
        TYPES.put("pvp", new Type(HubManager.PVP_WORLD, "PvP Arena", "Choose your kit and fight!",
                Material.RED_NETHER_BRICKS, "§c§lPVP ARENA"));
    }

    /** First-version gates that were built in the hollow under the courtyard; removed on upgrade. */
    private static final Gate[] LEGACY = {
            new Gate("survival", -6, 0, -6, Axis.X), new Gate("oneblock", 3, 0, 8, Axis.Z),
            new Gate("skyblock", -6, 0, 22, Axis.X), new Gate("pvp", -18, 0, 8, Axis.Z)};

    private static final String TAG = "oasis_gate_label";

    private final JavaPlugin plugin;
    private final File file;
    private final Map<String, Gate> gates = new LinkedHashMap<>();
    private Location spawn;

    CitadelGates(JavaPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "lobby.yml");
    }

    Location spawn() {
        return spawn == null ? null : spawn.clone();
    }

    Map<String, Gate> gates() {
        return gates;
    }

    void load(World world) {
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
        if (!yml.getBoolean("legacy-gates-removed")) {
            removeLegacy(world);
            yml.set("legacy-gates-removed", true);
            saveYaml(yml);
        }
        if (yml.isConfigurationSection("spawn")) {
            ConfigurationSection s = yml.getConfigurationSection("spawn");
            spawn = new Location(world, s.getDouble("x"), s.getDouble("y"), s.getDouble("z"), (float) s.getDouble("yaw"), 0f);
        }
        gates.clear();
        ConfigurationSection g = yml.getConfigurationSection("gates");
        if (g != null) {
            for (String id : g.getKeys(false)) {
                ConfigurationSection s = g.getConfigurationSection(id);
                if (s == null || !TYPES.containsKey(id)) continue;
                gates.put(id, new Gate(id, s.getInt("x"), s.getInt("y"), s.getInt("z"), Axis.valueOf(s.getString("axis", "X"))));
            }
        }
    }

    private void save() {
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
        if (spawn != null) {
            yml.set("spawn.x", spawn.getX());
            yml.set("spawn.y", spawn.getY());
            yml.set("spawn.z", spawn.getZ());
            yml.set("spawn.yaw", (double) spawn.getYaw());
        }
        yml.set("gates", null);
        for (Gate gate : gates.values()) {
            String p = "gates." + gate.id() + ".";
            yml.set(p + "x", gate.x());
            yml.set(p + "y", gate.y());
            yml.set(p + "z", gate.z());
            yml.set(p + "axis", gate.axis().name());
        }
        saveYaml(yml);
    }

    private void saveYaml(YamlConfiguration yml) {
        try {
            yml.save(file);
        } catch (IOException error) {
            plugin.getLogger().severe("Could not save lobby.yml: " + error);
        }
    }

    void setSpawn(Location location) {
        spawn = location.clone();
        spawn.setPitch(0f);
        location.getWorld().setSpawnLocation(spawn);
        save();
    }

    /**
     * Places (or moves) a gate 3 blocks in front of the given location, facing back towards it.
     * Returns the placed gate.
     */
    Gate setGate(String id, Location from) {
        id = id.toLowerCase(Locale.ROOT);
        World world = from.getWorld();
        Gate old = gates.remove(id);
        if (old != null) remove(world, old);
        double yawRad = Math.toRadians(from.getYaw());
        double dx = -Math.sin(yawRad), dz = Math.cos(yawRad);
        boolean facingZ = Math.abs(dz) >= Math.abs(dx);
        int cx = (int) Math.floor(from.getX() + (facingZ ? 0 : Math.signum(dx) * 3));
        int cz = (int) Math.floor(from.getZ() + (facingZ ? Math.signum(dz) * 3 : 0));
        Gate gate = new Gate(id, cx, (int) Math.floor(from.getY() + 0.01), cz, facingZ ? Axis.X : Axis.Z);
        build(world, gate);
        gates.put(id, gate);
        save();
        return gate;
    }

    boolean removeGate(World world, String id) {
        Gate old = gates.remove(id.toLowerCase(Locale.ROOT));
        if (old == null) return false;
        remove(world, old);
        save();
        return true;
    }

    private static void build(World world, Gate gate) {
        Type type = TYPES.get(gate.id());
        boolean alongX = gate.axis() == Axis.X;
        int base = gate.y();
        for (int a = -3; a <= 3; a++) {
            for (int h = -1; h <= 7; h++) {
                Material mat;
                if (h == 7 && Math.abs(a) == 3) mat = Material.AIR;
                else if (h == -1 || Math.abs(a) == 3 || h >= 6) mat = type.trim();
                else if (Math.abs(a) == 2 || h == 0 || h == 5) mat = Material.OBSIDIAN;
                else mat = Material.NETHER_PORTAL;
                var block = world.getBlockAt(alongX ? gate.x() + a : gate.x(), base + h, alongX ? gate.z() : gate.z() + a);
                if (mat == Material.NETHER_PORTAL) {
                    Orientable portal = (Orientable) Material.NETHER_PORTAL.createBlockData();
                    portal.setAxis(gate.axis());
                    block.setBlockData(portal, false);
                } else {
                    block.setType(mat, false);
                }
            }
        }
        world.getBlockAt(gate.x(), base + 8, gate.z()).setType(Material.LANTERN, false);
        world.spawn(new Location(world, gate.x() + 0.5, base + 9.2, gate.z() + 0.5), TextDisplay.class, display -> {
            display.text(LegacyComponentSerializer.legacySection().deserialize(type.label() + "\n§7Walk through"));
            display.setBillboard(Display.Billboard.CENTER);
            display.setPersistent(true);
            display.addScoreboardTag(TAG);
            display.addScoreboardTag(TAG + "_" + gate.id());
        });
    }

    /** Restores the gate's footprint from the citadel schematic and removes its label. */
    private void remove(World world, Gate gate) {
        boolean alongX = gate.axis() == Axis.X;
        int minX = alongX ? gate.x() - 3 : gate.x() - 1, maxX = alongX ? gate.x() + 3 : gate.x() + 1;
        int minZ = alongX ? gate.z() - 1 : gate.z() - 3, maxZ = alongX ? gate.z() + 1 : gate.z() + 3;
        CitadelPaster.restore(plugin, world, minX, gate.y() - 1, minZ, maxX, gate.y() + 9, maxZ);
        for (Entity e : world.getNearbyEntities(new Location(world, gate.x() + 0.5, gate.y() + 9, gate.z() + 0.5), 3, 4, 3)) {
            if (e.getScoreboardTags().contains(TAG)) e.remove();
        }
    }

    /** The old fixed gates sat on whatever floor the scan found; restore a tall box around each. */
    private void removeLegacy(World world) {
        for (Gate g : LEGACY) {
            boolean alongX = g.axis() == Axis.X;
            int minX = alongX ? g.x() - 3 : g.x() - 1, maxX = alongX ? g.x() + 3 : g.x() + 1;
            int minZ = alongX ? g.z() - 1 : g.z() - 3, maxZ = alongX ? g.z() + 1 : g.z() + 3;
            CitadelPaster.restore(plugin, world, minX, CitadelPaster.ORIGIN_Y, minZ, maxX, CitadelPaster.ORIGIN_Y + 200, maxZ);
        }
        for (Entity e : world.getEntities()) {
            if (e.getScoreboardTags().contains(TAG)) e.remove();
        }
    }

    /** The gate whose portal is closest to the location, within 4 blocks. */
    Gate nearest(Location loc) {
        Gate best = null;
        double bestDist = 16;
        for (Gate gate : gates.values()) {
            double dx = loc.getX() - (gate.x() + 0.5), dz = loc.getZ() - (gate.z() + 0.5);
            double d = dx * dx + dz * dz;
            if (d < bestDist && Math.abs(loc.getY() - gate.y()) < 6) {
                bestDist = d;
                best = gate;
            }
        }
        return best;
    }
}
