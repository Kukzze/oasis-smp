package net.voidsmp.vehicles;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Registry;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Snowball;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.entity.EntityRemoveEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;

/**
 * Craftable vehicles: an Interaction entity is the seat and click box, an ItemDisplay rides it and shows the
 * resource-pack model. Only driven vehicles are simulated; parked ones are plain persistent entities.
 */
public final class VehiclesPlugin extends JavaPlugin implements Listener, TabCompleter {
    private final Map<String, VehicleType> types = new LinkedHashMap<>();
    private final Map<UUID, Vehicle> active = new HashMap<>();
    /** root uuid -> registry entry (owner, type, last known world and block position) */
    private final Map<UUID, Entry> registry = new HashMap<>();
    /** owner uuid -> serialized vehicle items waiting for the owner to come online */
    private final Map<UUID, List<String>> pending = new HashMap<>();
    /** Purged vehicles whose chunks were not loaded; they are removed when they load. */
    private final Set<UUID> purged = new java.util.HashSet<>();
    private final Map<UUID, Long> lastPlace = new HashMap<>();
    /** Game time of each player's last vehicle click, so that click does not also place a held vehicle. */
    private final Map<UUID, Long> lastClick = new HashMap<>();
    private File registryFile;
    private boolean dirty;

    private NamespacedKey kItem;
    private NamespacedKey kRole;
    private NamespacedKey kType;
    private NamespacedKey kOwner;
    private NamespacedKey kLocked;
    private NamespacedKey kHp;
    private NamespacedKey kStack;
    private NamespacedKey kRoot;
    private NamespacedKey kSeat;

    /** Smallest allowed scale, so a seat stand's box is a few pixels big and never collides with anything. */
    private static final double STAND_SCALE = 0.0625;
    /** Ticks a shell or missile may fly before it blows up on its own. */
    private static final int SHOT_LIFETIME = 100;

    /** A vehicle weapon from the config. {@code vehicles} entries are type ids, or prefixes ending in '*'. */
    private record Weapon(String name, List<String> vehicles, double speed, boolean gravity, float power, int cooldown, double vehicleDamage, String sound, boolean smokeTrail) {
        boolean fits(String typeId) {
            for (String v : vehicles) {
                if (v.endsWith("*") ? typeId.startsWith(v.substring(0, v.length() - 1)) : typeId.equals(v)) return true;
            }
            return false;
        }
    }

    /** A shell or missile in flight. */
    private record Shot(Weapon weapon, UUID shooter, UUID vehicle, long born) {}

    private final List<Weapon> weapons = new ArrayList<>();
    /** Game time of the last shot, per vehicle, so changing drivers does not reset the reload. */
    private final Map<UUID, Long> lastShot = new HashMap<>();
    private final Map<UUID, Long> lastHit = new HashMap<>();
    /** Riders moving from a passenger seat to the driver's seat; their dismount is not a real exit. */
    private final Set<UUID> switching = new java.util.HashSet<>();
    /** Ticks between two melee hits on vehicles by the same player. */
    private static final int HIT_COOLDOWN = 10;
    private final Map<UUID, Shot> shots = new HashMap<>();
    /** Set while a shot explodes, so the explosion spares the people inside the vehicle that fired it. */
    private Shot detonating;

    private int maxPerPlayer;
    private int maxTotal;
    private Set<String> disabledWorlds;
    private Set<String> weaponsDisabledWorlds = Set.of();
    private float yawOffset;
    private double speedMultiplier;
    private boolean sounds;
    private boolean particles;

    private record Entry(UUID owner, String type, String world, int x, int z) {}

    private record Sfx(String key, float volume, float lowPitch, float highPitch, int interval) {}

    private static final Map<String, Sfx> SOUNDS = Map.ofEntries(
            Map.entry("engine", new Sfx("minecraft:block.note_block.didgeridoo", 0.22f, 0.5f, 0.85f, 6)),
            Map.entry("engine_hi", new Sfx("minecraft:block.note_block.didgeridoo", 0.22f, 0.65f, 1.15f, 5)),
            Map.entry("engine_lo", new Sfx("minecraft:block.note_block.didgeridoo", 0.26f, 0.5f, 0.65f, 7)),
            Map.entry("hum", new Sfx("minecraft:block.beacon.ambient", 0.45f, 1.2f, 2.0f, 30)),
            Map.entry("boat", new Sfx("minecraft:entity.boat.paddle_water", 0.5f, 0.8f, 1.3f, 12)),
            Map.entry("fan", new Sfx("minecraft:entity.phantom.flap", 0.35f, 1.4f, 2.0f, 4)),
            Map.entry("prop", new Sfx("minecraft:entity.phantom.flap", 0.3f, 1.6f, 2.0f, 3)),
            Map.entry("jet", new Sfx("minecraft:item.firecharge.use", 0.22f, 0.5f, 0.9f, 8)),
            Map.entry("rotor", new Sfx("minecraft:entity.ender_dragon.flap", 0.35f, 1.3f, 1.6f, 6)),
            Map.entry("buzz", new Sfx("minecraft:entity.bee.loop", 0.45f, 1.2f, 1.6f, 20)),
            Map.entry("magic", new Sfx("minecraft:block.amethyst_block.chime", 0.6f, 0.8f, 1.4f, 15)),
            Map.entry("ufo", new Sfx("minecraft:block.beacon.ambient", 0.5f, 1.6f, 2.0f, 30)),
            Map.entry("burner", new Sfx("minecraft:block.fire.ambient", 0.7f, 0.8f, 1.1f, 15)));
    private static final Map<String, String> FX = Map.of(
            "smoke", "smoke", "flame", "flame", "spark", "electric_spark", "magic", "end_rod",
            "glow", "glow", "cloud", "cloud", "splash", "splash");

    // ------------------------------------------------------------------ lifecycle
    @Override
    public void onEnable() {
        kItem = new NamespacedKey("voidsmp", "vehicle");
        kRole = new NamespacedKey(this, "role");
        kType = new NamespacedKey(this, "type");
        kOwner = new NamespacedKey(this, "owner");
        kLocked = new NamespacedKey(this, "locked");
        kHp = new NamespacedKey(this, "hp");
        kStack = new NamespacedKey(this, "item");
        kRoot = new NamespacedKey(this, "root");
        kSeat = new NamespacedKey(this, "seat");
        saveDefaultConfig();
        loadSettings();
        loadTypes();
        registryFile = new File(getDataFolder(), "registry.yml");
        loadRegistry();
        getServer().getPluginManager().registerEvents(this, this);
        var cmd = getCommand("vehicles");
        if (cmd != null) {
            cmd.setExecutor(this);
            cmd.setTabCompleter(this);
        }
        getServer().getScheduler().runTaskTimer(this, this::tickAll, 1L, 1L);
        getServer().getScheduler().runTaskTimer(this, () -> { if (dirty) saveRegistry(); }, 200L, 200L);
        getLogger().info("Loaded " + types.size() + " vehicle types, " + registry.size() + " placed vehicles");
    }

    @Override
    public void onDisable() {
        for (Vehicle v : new ArrayList<>(active.values())) {
            // airborne vehicles are set down first, so riders do not log back in mid-air
            List<Player> riders = v.riders();
            if (!v.onGround && v.root.isValid()) {
                RayTraceResult ground = v.root.getWorld().rayTraceBlocks(new Location(v.root.getWorld(), v.x, v.y, v.z), new Vector(0, -1, 0), v.y - v.root.getWorld().getMinHeight(), FluidCollisionMode.ALWAYS, true);
                if (ground != null) v.y = ground.getHitPosition().getY() + 0.01;
            }
            park(v);
            for (Player p : riders) {
                if (p.isOnline() && !p.isInsideVehicle()) p.teleport(new Location(v.root.getWorld(), v.x, v.y + 0.1, v.z, p.getLocation().getYaw(), p.getLocation().getPitch()));
            }
        }
        active.clear();
        saveRegistry();
    }

    private void loadSettings() {
        reloadConfig();
        var c = getConfig();
        maxPerPlayer = c.getInt("max-per-player", 3);
        maxTotal = c.getInt("max-total", 200);
        disabledWorlds = new java.util.HashSet<>(c.getStringList("disabled-worlds"));
        weaponsDisabledWorlds = new java.util.HashSet<>(c.getStringList("weapons-disabled-worlds"));
        yawOffset = (float) c.getDouble("model-yaw-offset", 0);
        speedMultiplier = c.getDouble("speed-multiplier", 1.0);
        sounds = c.getBoolean("sounds", true);
        particles = c.getBoolean("particles", true);
        weapons.clear();
        ConfigurationSection ws = c.getConfigurationSection("weapons");
        if (ws != null) {
            for (String key : ws.getKeys(false)) {
                ConfigurationSection s = ws.getConfigurationSection(key);
                if (s == null) continue;
                weapons.add(new Weapon(s.getString("name", key), s.getStringList("vehicles"), s.getDouble("speed", 2.5),
                        s.getBoolean("gravity", true), (float) s.getDouble("power", 2.0), Math.max(1, s.getInt("cooldown-ticks", 40)),
                        s.getDouble("vehicle-damage", 10), s.getString("sound", "minecraft:entity.generic.explode"), s.getBoolean("smoke-trail", true)));
            }
        }
    }

    private Weapon weaponFor(VehicleType t) {
        for (Weapon w : weapons) if (w.fits(t.id)) return w;
        return null;
    }

    /** Loads types.json (a copy in the data folder overrides the bundled one). On failure the old types are kept. */
    private void loadTypes() {
        File override = new File(getDataFolder(), "types.json");
        Map<String, VehicleType> loaded = new LinkedHashMap<>();
        try (Reader r = override.isFile() ? Files.newBufferedReader(override.toPath(), StandardCharsets.UTF_8)
                : new InputStreamReader(getResource("types.json"), StandardCharsets.UTF_8)) {
            JsonObject root = JsonParser.parseReader(r).getAsJsonObject();
            for (var e : root.getAsJsonArray("types")) {
                try {
                    VehicleType t = new VehicleType(e.getAsJsonObject());
                    loaded.put(t.id, t);
                } catch (RuntimeException ex) {
                    getLogger().warning("Skipping a broken vehicle type: " + ex.getMessage());
                }
            }
        } catch (IOException | RuntimeException ex) {
            getLogger().log(Level.SEVERE, "Could not load vehicle types; keeping the previous ones", ex);
            return;
        }
        types.clear();
        types.putAll(loaded);
    }

    // ------------------------------------------------------------------ registry
    private void loadRegistry() {
        registry.clear();
        pending.clear();
        if (!registryFile.isFile()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(registryFile);
        ConfigurationSection vs = y.getConfigurationSection("vehicles");
        if (vs != null) {
            for (String k : vs.getKeys(false)) {
                ConfigurationSection s = vs.getConfigurationSection(k);
                if (s == null) continue;
                try {
                    registry.put(UUID.fromString(k), new Entry(UUID.fromString(s.getString("owner", "")), s.getString("type", ""), s.getString("world", ""), s.getInt("x"), s.getInt("z")));
                } catch (IllegalArgumentException ignored) {
                    // a damaged entry; skip it
                }
            }
        }
        purged.clear();
        for (String id : y.getStringList("purged")) {
            try {
                purged.add(UUID.fromString(id));
            } catch (IllegalArgumentException ignored) {
                // skip
            }
        }
        ConfigurationSection ps = y.getConfigurationSection("pending");
        if (ps != null) for (String k : ps.getKeys(false)) {
            try {
                pending.put(UUID.fromString(k), new ArrayList<>(ps.getStringList(k)));
            } catch (IllegalArgumentException ignored) {
                // skip
            }
        }
    }

    private void saveRegistry() {
        YamlConfiguration y = new YamlConfiguration();
        for (var e : registry.entrySet()) {
            String p = "vehicles." + e.getKey();
            Entry en = e.getValue();
            y.set(p + ".owner", en.owner().toString());
            y.set(p + ".type", en.type());
            y.set(p + ".world", en.world());
            y.set(p + ".x", en.x());
            y.set(p + ".z", en.z());
        }
        for (var e : pending.entrySet()) if (!e.getValue().isEmpty()) y.set("pending." + e.getKey(), e.getValue());
        if (!purged.isEmpty()) y.set("purged", purged.stream().map(UUID::toString).toList());
        try {
            getDataFolder().mkdirs();
            y.save(registryFile);
            dirty = false;
        } catch (IOException ex) {
            getLogger().log(Level.WARNING, "Could not save the vehicle registry", ex);
        }
    }

    private void track(Interaction root) {
        PersistentDataContainer pdc = root.getPersistentDataContainer();
        String owner = pdc.get(kOwner, PersistentDataType.STRING);
        String type = pdc.get(kType, PersistentDataType.STRING);
        if (owner == null || type == null) return;
        Location l = root.getLocation();
        try {
            registry.put(root.getUniqueId(), new Entry(UUID.fromString(owner), type, l.getWorld().getName(), l.getBlockX(), l.getBlockZ()));
            dirty = true;
        } catch (IllegalArgumentException ignored) {
            // bad owner id
        }
    }

    private List<Map.Entry<UUID, Entry>> ownedBy(UUID owner) {
        List<Map.Entry<UUID, Entry>> out = new ArrayList<>();
        for (var e : registry.entrySet()) if (e.getValue().owner().equals(owner)) out.add(e);
        return out;
    }

    /** Drops registry entries whose chunk is loaded but whose vehicle no longer exists. */
    private void prune(UUID owner) {
        for (Iterator<Map.Entry<UUID, Entry>> it = registry.entrySet().iterator(); it.hasNext();) {
            var e = it.next();
            if (owner != null && !e.getValue().owner().equals(owner)) continue;
            World w = Bukkit.getWorld(e.getValue().world());
            if (w == null) {
                // an unloaded world keeps its vehicles; a deleted one frees the owner's slots
                if (!new File(Bukkit.getWorldContainer(), e.getValue().world()).isDirectory()) {
                    it.remove();
                    dirty = true;
                }
                continue;
            }
            if (w.isChunkLoaded(e.getValue().x() >> 4, e.getValue().z() >> 4) && Bukkit.getEntity(e.getKey()) == null) {
                it.remove();
                dirty = true;
            }
        }
    }

    // ------------------------------------------------------------------ entity helpers
    private String role(Entity e) {
        return e.getPersistentDataContainer().get(kRole, PersistentDataType.STRING);
    }

    /** The root Interaction of the vehicle this entity belongs to, or null. */
    private Interaction rootOf(Entity e) {
        if (e == null) return null;
        String r = role(e);
        if (r == null) return null;
        if (r.equals("root") && e instanceof Interaction i) return i;
        if (r.equals("hull") || r.equals("model")) {
            // parked models ride the root; driven ones ride the driver's carrier
            Entity v = e.getVehicle();
            if (v == null) return null;
            String vr = role(v);
            return "root".equals(vr) || "carrier".equals(vr) ? rootOf(v) : null;
        }
        if (r.equals("seat") || r.equals("carrier")) {
            String id = e.getPersistentDataContainer().get(kRoot, PersistentDataType.STRING);
            if (id == null) return null;
            try {
                return Bukkit.getEntity(UUID.fromString(id)) instanceof Interaction i ? i : null;
            } catch (IllegalArgumentException ex) {
                return null;
            }
        }
        return null;
    }

    private VehicleType typeOf(Interaction root) {
        String t = root.getPersistentDataContainer().get(kType, PersistentDataType.STRING);
        return t == null ? null : types.get(t);
    }

    private UUID ownerOf(Interaction root) {
        String o = root.getPersistentDataContainer().get(kOwner, PersistentDataType.STRING);
        try {
            return o == null ? null : UUID.fromString(o);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private boolean locked(Interaction root) {
        return root.getPersistentDataContainer().getOrDefault(kLocked, PersistentDataType.BYTE, (byte) 0) == 1;
    }

    private ItemDisplay modelOf(Interaction root) {
        for (Entity e : root.getPassengers()) if (e instanceof ItemDisplay d && "model".equals(role(d))) return d;
        return null;
    }

    private Interaction hullOf(Interaction root) {
        for (Entity e : root.getPassengers()) if (e instanceof Interaction i && "hull".equals(role(i))) return i;
        return null;
    }

    private String typeIdOf(ItemStack item) {
        if (item == null || item.getType() != Material.CARROT_ON_A_STICK || !item.hasItemMeta()) return null;
        String id = item.getItemMeta().getPersistentDataContainer().get(kItem, PersistentDataType.STRING);
        return id != null && types.containsKey(id) ? id : null;
    }

    private ItemStack modelStack(VehicleType t, boolean moving) {
        ItemStack s = new ItemStack(Material.CARROT_ON_A_STICK);
        ItemMeta m = s.getItemMeta();
        m.setItemModel(NamespacedKey.fromString(t.model));
        CustomModelDataComponent c = m.getCustomModelDataComponent();
        c.setFlags(List.of(moving));
        m.setCustomModelDataComponent(c);
        s.setItemMeta(m);
        return s;
    }

    private ItemStack itemFor(VehicleType t) {
        try {
            return Bukkit.getItemFactory().createItemStack(t.item);
        } catch (IllegalArgumentException ex) {
            getLogger().log(Level.WARNING, "Could not build the item for " + t.id, ex);
            return new ItemStack(Material.CARROT_ON_A_STICK);
        }
    }

    private ItemStack storedItem(Interaction root, VehicleType t) {
        byte[] b = root.getPersistentDataContainer().get(kStack, PersistentDataType.BYTE_ARRAY);
        if (b != null) {
            try {
                return ItemStack.deserializeBytes(b);
            } catch (RuntimeException ignored) {
                // fall back to a fresh item
            }
        }
        return t != null ? itemFor(t) : null;
    }

    private ItemDisplay spawnModel(Interaction root, VehicleType t) {
        ItemDisplay d = root.getWorld().spawn(root.getLocation().clone().add(0, t.attach, 0), ItemDisplay.class, e -> {
            e.setPersistent(true);
            e.setItemStack(modelStack(t, false));
            e.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            e.setBillboard(Display.Billboard.FIXED);
            e.setViewRange(t.view);
            e.setShadowRadius(t.shadow);
            e.setShadowStrength(0.6f);
            e.setRotation(0, 0);
            e.getPersistentDataContainer().set(kRole, PersistentDataType.STRING, "model");
        });
        root.addPassenger(d);
        Vehicle.applyTransform(d, t, new org.joml.Quaternionf().rotateY((float) Math.toRadians(-root.getLocation().getYaw())), yawOffset, 0);
        return d;
    }

    private void ensureHull(Interaction root, VehicleType t) {
        if (hullOf(root) != null) return;
        Interaction h = root.getWorld().spawn(root.getLocation().clone().add(0, t.attach, 0), Interaction.class, e -> {
            e.setPersistent(true);
            e.setInteractionWidth(t.hullWidth);
            e.setInteractionHeight(t.hullHeight);
            e.setResponsive(true);
            e.getPersistentDataContainer().set(kRole, PersistentDataType.STRING, "hull");
        });
        root.addPassenger(h);
    }

    private void removeHull(Interaction root) {
        Interaction h = hullOf(root);
        if (h != null) h.remove();
    }

    /**
     * Spawns an invisible, tiny, non-persistent armor stand that a rider sits on. {@code top} is where the rider's
     * seat point should be. Armor stands have physics, so {@link Vehicle#steer} can move them with velocity.
     */
    private ArmorStand spawnStand(Interaction root, String role, int seat, double x, double top, double z) {
        World w = root.getWorld();
        ArmorStand s = w.spawn(new Location(w, x, top, z, 0, 0), ArmorStand.class, e -> {
            e.setPersistent(false);
            e.setInvisible(true);
            e.setInvulnerable(true);
            e.setSilent(true);
            e.setSmall(true);
            e.setBasePlate(false);
            e.setGravity(true);
            e.setCollidable(false);
            e.setDisabledSlots(EquipmentSlot.HAND, EquipmentSlot.OFF_HAND, EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);
            AttributeInstance scale = e.getAttribute(Attribute.SCALE);
            if (scale != null) scale.setBaseValue(STAND_SCALE);
            PersistentDataContainer pdc = e.getPersistentDataContainer();
            pdc.set(kRole, PersistentDataType.STRING, role);
            pdc.set(kRoot, PersistentDataType.STRING, root.getUniqueId().toString());
            pdc.set(kSeat, PersistentDataType.INTEGER, seat);
        });
        s.teleport(new Location(w, x, top - s.getHeight(), z, 0, 0));
        return s;
    }

    /** Removes a vehicle's seat stands, with the riders getting off. The model is removed too when asked. */
    private void removeStands(Vehicle v, boolean removeModel) {
        for (ArmorStand s : v.seats.values()) {
            if (!s.isValid()) continue;
            s.eject();
            s.remove();
        }
        v.seats.clear();
        if (v.carrier.isValid()) {
            v.carrier.eject();
            v.carrier.remove();
        }
        if (removeModel && v.model.isValid()) v.model.remove();
    }

    @EventHandler(ignoreCancelled = true)
    public void onStandUse(PlayerArmorStandManipulateEvent event) {
        if (role(event.getRightClicked()) != null) event.setCancelled(true);
    }

    // ------------------------------------------------------------------ placing
    @EventHandler(priority = EventPriority.HIGH)
    public void onUse(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        String id = typeIdOf(event.getItem());
        if (id == null) return;
        // another plugin (a claim or region plugin) already refused this use
        boolean refused = event.useItemInHand() == org.bukkit.event.Event.Result.DENY;
        event.setUseItemInHand(org.bukkit.event.Event.Result.DENY);
        event.setUseInteractedBlock(org.bukkit.event.Event.Result.DENY);
        event.setCancelled(true);
        Player p = event.getPlayer();
        if (refused) return;
        if (event.getHand() == EquipmentSlot.OFF_HAND && typeIdOf(p.getInventory().getItemInMainHand()) != null) return;
        if (!p.hasPermission("vehicles.use")) { tell(p, "You are not allowed to use vehicles.", NamedTextColor.RED); return; }
        long now = p.getWorld().getGameTime();
        Long last = lastPlace.get(p.getUniqueId());
        if (last != null && now - last < 10) return;
        Long clicked = lastClick.get(p.getUniqueId());
        if (clicked != null && now - clicked < 4) return;
        lastPlace.put(p.getUniqueId(), now);
        place(p, types.get(id), event.getHand() == null ? EquipmentSlot.HAND : event.getHand());
    }

    private void place(Player p, VehicleType t, EquipmentSlot hand) {
        if (p.isInsideVehicle()) { tell(p, "Get out of your current ride first.", NamedTextColor.RED); return; }
        if (disabledWorlds.contains(p.getWorld().getName())) { tell(p, "Vehicles are not allowed in this world.", NamedTextColor.RED); return; }
        if (!p.hasPermission("vehicles.bypass.limit")) {
            if (ownedBy(p.getUniqueId()).size() >= maxPerPlayer) prune(p.getUniqueId());
            if (ownedBy(p.getUniqueId()).size() >= maxPerPlayer) {
                tell(p, "You already have " + maxPerPlayer + " vehicles out. Pick one up first (/vehicles shows them).", NamedTextColor.RED);
                return;
            }
            if (registry.size() >= maxTotal) prune(null);
            if (registry.size() >= maxTotal) { tell(p, "The server has too many vehicles out right now.", NamedTextColor.RED); return; }
        }
        RayTraceResult hit = p.rayTraceBlocks(5.5, t.floats ? FluidCollisionMode.ALWAYS : FluidCollisionMode.NEVER);
        if (hit == null || hit.getHitBlock() == null) { tell(p, "Look at the ground where the vehicle should go.", NamedTextColor.YELLOW); return; }
        Vector pos = hit.getHitPosition();
        if (hit.getHitBlockFace() != null && hit.getHitBlockFace() != org.bukkit.block.BlockFace.UP) {
            pos.add(hit.getHitBlockFace().getDirection().multiply(0.3));
            RayTraceResult down = p.getWorld().rayTraceBlocks(new Location(p.getWorld(), pos.getX(), pos.getY() + 0.6, pos.getZ()), new Vector(0, -1, 0), 4, t.floats ? FluidCollisionMode.ALWAYS : FluidCollisionMode.NEVER, true);
            if (down == null) { tell(p, "There is no ground there.", NamedTextColor.YELLOW); return; }
            pos = down.getHitPosition();
        }
        float yaw = p.getLocation().getYaw();
        Location at = new Location(p.getWorld(), pos.getX(), pos.getY() + 0.01, pos.getZ(), yaw, 0);
        Vehicle probe = new Vehicle(dummyRoot(at), null, t, null);
        if (probe.blocked(p.getWorld(), at.getX(), at.getY() + 0.05, at.getZ(), yaw)) {
            tell(p, "Not enough room for the " + t.name + " here.", NamedTextColor.RED);
            return;
        }
        ItemStack inHand = p.getInventory().getItem(hand);
        if (!canBuild(p, at.getBlock(), hand, inHand)) {
            tell(p, "You cannot place a vehicle here.", NamedTextColor.RED);
            return;
        }
        ItemStack stored = inHand.clone();
        stored.setAmount(1);
        Interaction root = p.getWorld().spawn(at, Interaction.class, e -> {
            e.setPersistent(true);
            e.setInteractionWidth(Math.min(t.hullWidth, (float) Math.max(0.6, t.colHalfWidth * 2)));
            e.setInteractionHeight((float) Math.max(0.15, t.attach));
            e.setResponsive(true);
            e.setRotation(yaw, 0);
            PersistentDataContainer pdc = e.getPersistentDataContainer();
            pdc.set(kRole, PersistentDataType.STRING, "root");
            pdc.set(kType, PersistentDataType.STRING, t.id);
            pdc.set(kOwner, PersistentDataType.STRING, p.getUniqueId().toString());
            pdc.set(kHp, PersistentDataType.INTEGER, t.hp);
            pdc.set(kStack, PersistentDataType.BYTE_ARRAY, stored.serializeAsBytes());
        });
        spawnModel(root, t);
        ensureHull(root, t);
        track(root);
        if (p.getGameMode() != GameMode.CREATIVE) {
            inHand.setAmount(inHand.getAmount() - 1);
            p.getInventory().setItem(hand, inHand.getAmount() > 0 ? inHand : null);
        }
        p.getWorld().playSound(at, "minecraft:block.anvil.place", 0.4f, 1.6f);
        tell(p, t.name + " placed. Right-click to get in, sneak + right-click to pick it up.", NamedTextColor.GREEN);
    }

    /**
     * Asks protection plugins whether the player may build here by firing a block place event that is never carried
     * out. Claim and region plugins cancel it inside areas the player has no rights in.
     */
    private boolean canBuild(Player p, org.bukkit.block.Block at, EquipmentSlot hand, ItemStack item) {
        org.bukkit.block.Block below = at.getRelative(org.bukkit.block.BlockFace.DOWN);
        org.bukkit.event.block.BlockPlaceEvent probe = new org.bukkit.event.block.BlockPlaceEvent(at, at.getState(), below, item, p, true, hand);
        getServer().getPluginManager().callEvent(probe);
        return !probe.isCancelled() && probe.canBuild();
    }

    /** A stand-in for collision probing before the real entity exists. */
    private Interaction dummyRoot(Location at) {
        return (Interaction) java.lang.reflect.Proxy.newProxyInstance(Interaction.class.getClassLoader(), new Class<?>[] {Interaction.class}, (proxy, m, args) -> switch (m.getName()) {
            case "getLocation" -> at.clone();
            case "getWorld" -> at.getWorld();
            case "hashCode" -> System.identityHashCode(proxy);
            case "equals" -> proxy == args[0];
            default -> null;
        });
    }

    // ------------------------------------------------------------------ getting in, picking up
    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEntityEvent event) {
        Interaction root = rootOf(event.getRightClicked());
        if (root == null) return;
        event.setCancelled(true);
        lastClick.put(event.getPlayer().getUniqueId(), event.getPlayer().getWorld().getGameTime());
        if (event.getHand() != EquipmentSlot.HAND) return;
        use(event.getPlayer(), root);
    }

    private void use(Player p, Interaction root) {
        VehicleType t = typeOf(root);
        UUID owner = ownerOf(root);
        boolean isOwner = p.getUniqueId().equals(owner);
        boolean admin = p.hasPermission("vehicles.admin");
        if (t == null) {
            // its type was removed from types.json: let the owner take the stored item back
            if (!p.isSneaking() || !(isOwner || admin)) { tell(p, "This vehicle type no longer exists. Its owner can sneak + right-click to pick it up.", NamedTextColor.YELLOW); return; }
            ItemStack item = storedItem(root, null);
            destroy(root);
            if (item != null) for (ItemStack left : p.getInventory().addItem(item).values()) p.getWorld().dropItemNaturally(p.getLocation(), left);
            return;
        }
        if (riding(p, root)) return;
        if (!p.hasPermission("vehicles.use")) { tell(p, "You are not allowed to use vehicles.", NamedTextColor.RED); return; }
        if (p.isSneaking()) {
            if (!isOwner && !admin) { tell(p, "Only the owner can pick this up.", NamedTextColor.RED); return; }
            pickUp(p, root, t);
            return;
        }
        if (locked(root) && !isOwner && !admin) { tell(p, "This " + t.name + " is locked.", NamedTextColor.RED); return; }
        if (p.isInsideVehicle()) p.leaveVehicle();
        Vehicle v = activate(root, t);
        if (v.driver() == null) {
            if (!v.carrier.addPassenger(p)) {
                if (!v.hasRiders()) park(v);
                return;
            }
            tell(p, controls(t), NamedTextColor.GRAY);
            return;
        }
        for (int i = 1; i < t.seats.size(); i++) {
            ArmorStand s = v.seats.get(i);
            if (s != null && s.isValid() && !s.getPassengers().isEmpty()) continue;
            if (s == null || !s.isValid()) {
                Location l = root.getLocation();
                s = spawnStand(root, "seat", i, l.getX(), l.getY() + t.seats.get(i)[1], l.getZ());
                v.seats.put(i, s);
                v.sync(yawOffset);
            }
            if (!s.addPassenger(p)) return;
            return;
        }
        tell(p, "This " + t.name + " is full.", NamedTextColor.YELLOW);
    }

    private boolean riding(Player p, Interaction root) {
        Entity v = p.getVehicle();
        return v != null && (v.equals(root) || root.equals(rootOf(v)));
    }

    private String controls(VehicleType t) {
        String base = switch (t.mode) {
            case PLANE -> "W to speed up, steer with the mouse, look up to take off. Shift on the ground to get out.";
            case FLY -> "W/S to fly, A/D to strafe, Space to climb, Shift to descend. Shift on the ground to get out.";
            default -> "W/S to drive, steer with the mouse" + (t.boost > 1 ? ", sprint to boost" : "") + ". Shift to get out.";
        };
        Weapon w = weaponFor(t);
        return w == null ? base : base + " Left-click to fire the " + w.name() + ".";
    }

    /** Starts simulating a vehicle: the model moves from the root onto a new driver's carrier. */
    private Vehicle activate(Interaction root, VehicleType t) {
        Vehicle v = active.get(root.getUniqueId());
        if (v != null) return v;
        ItemDisplay model = modelOf(root);
        if (model == null) model = spawnModel(root, t);
        removeHull(root);
        Location l = root.getLocation();
        ArmorStand carrier = spawnStand(root, "carrier", 0, l.getX(), l.getY() + t.attach, l.getZ());
        root.removePassenger(model);
        carrier.addPassenger(model);
        model.setRotation(0, 0);
        v = new Vehicle(root, model, t, carrier);
        active.put(root.getUniqueId(), v);
        return v;
    }

    /** Stops simulating a vehicle and leaves it parked: the root gets its model and hull back. */
    // Riders must stay mounted through these teleports.
    @SuppressWarnings("removal")
    private void park(Vehicle v) {
        active.remove(v.root.getUniqueId());
        removeStands(v, !v.root.isValid());
        if (!v.root.isValid()) return;
        v.speed = 0;
        v.root.teleport(new Location(v.root.getWorld(), v.x, v.y, v.z, v.yaw, 0), io.papermc.paper.entity.TeleportFlag.EntityState.RETAIN_PASSENGERS);
        ItemDisplay model = v.model;
        if (model.isValid()) {
            model.leaveVehicle();
            v.root.addPassenger(model);
            model.setRotation(0, 0);
            model.setItemStack(modelStack(v.type, false));
            Vehicle.applyTransform(model, v.type, v.orientation(), yawOffset, 3);
        } else spawnModel(v.root, v.type);
        v.moving = false;
        ensureHull(v.root, v.type);
        track(v.root);
    }

    private void pickUp(Player p, Interaction root, VehicleType t) {
        for (Entity e : root.getPassengers()) if (e instanceof Player) { tell(p, "Someone is still inside.", NamedTextColor.RED); return; }
        Vehicle v = active.get(root.getUniqueId());
        if (v != null && v.hasRiders()) { tell(p, "Someone is still inside.", NamedTextColor.RED); return; }
        ItemStack item = storedItem(root, t);
        destroy(root);
        if (item != null) {
            for (ItemStack left : p.getInventory().addItem(item).values()) p.getWorld().dropItemNaturally(p.getLocation(), left);
        }
        p.getWorld().playSound(p.getLocation(), "minecraft:entity.item.pickup", 0.6f, 0.8f);
        tell(p, "Picked up the " + t.name + ".", NamedTextColor.GREEN);
    }

    /** Removes every entity of a vehicle and forgets it. */
    private void destroy(Interaction root) {
        Vehicle v = active.remove(root.getUniqueId());
        if (v != null) removeStands(v, true);
        for (Entity e : new ArrayList<>(root.getPassengers())) {
            root.removePassenger(e);
            if (!(e instanceof Player)) e.remove();
        }
        root.remove();
        registry.remove(root.getUniqueId());
        lastShot.remove(root.getUniqueId());
        dirty = true;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDismount(EntityDismountEvent event) {
        if (!(event.getEntity() instanceof Player p) || !isEnabled()) return;
        Entity from = event.getDismounted();
        Interaction root = rootOf(from);
        if (root == null) return;
        Vehicle v = active.get(root.getUniqueId());
        boolean driverSeat = from.equals(root) || "carrier".equals(role(from));
        if (switching.contains(p.getUniqueId())) return;
        // nobody steps out of a flying vehicle in mid-air by pressing sneak
        if (v != null && v.type.flies() && !v.onGround && event.isCancellable() && p.getCurrentInput().isSneak()) {
            event.setCancelled(true);
            return;
        }
        getServer().getScheduler().runTask(this, () -> afterDismount(p, root, from, driverSeat));
    }

    private void afterDismount(Player p, Interaction root, Entity from, boolean driverSeat) {
        if (!driverSeat && "seat".equals(role(from)) && from.getPassengers().isEmpty()) {
            Vehicle v = active.get(root.getUniqueId());
            if (v != null) v.seats.values().removeIf(s -> s.equals(from));
            from.remove();
        }
        // Only a rider who simply got out is moved beside the vehicle. Someone who teleported away, died or changed
        // worlds is already far from it and is left where they are.
        if (p.isOnline() && !p.isDead() && !p.isInsideVehicle() && root.isValid() && p.getWorld().equals(root.getWorld())) {
            VehicleType t = typeOf(root);
            Location rl = root.getLocation();
            if (t != null && p.getLocation().distanceSquared(rl) < Math.pow(t.colHalfLength + 3, 2)) {
                double yr = Math.toRadians(rl.getYaw());
                double side = t.colHalfWidth + 0.7;
                Location seat = rl.clone().add(0, t.attach + 0.5, 0);
                for (int sign : new int[] {1, -1}) {
                    Location out = new Location(rl.getWorld(), rl.getX() - Math.cos(yr) * side * sign, rl.getY() + 0.1, rl.getZ() - Math.sin(yr) * side * sign, p.getLocation().getYaw(), p.getLocation().getPitch());
                    if (out.getWorld().hasCollisionsIn(p.getBoundingBox().shift(out.toVector().subtract(p.getLocation().toVector())))) continue;
                    // never put anyone on the far side of a wall
                    Vector toOut = out.clone().add(0, 0.5, 0).toVector().subtract(seat.toVector());
                    if (toOut.lengthSquared() > 1e-6 && out.getWorld().rayTraceBlocks(seat, toOut.clone().normalize(), toOut.length(), FluidCollisionMode.NEVER, true) != null) continue;
                    p.teleport(out);
                    break;
                }
            }
        }
        Vehicle v = active.get(root.getUniqueId());
        if (driverSeat && v != null && v.driver() == null && v.hasRiders()) {
            for (Player r : v.riders()) tell(r, "The driver got out. Use /vehicles drive to take the controls.", NamedTextColor.YELLOW);
        }
        if (v != null && v.driver() == null && !v.hasRiders() && (v.onGround || !v.type.flies())) park(v);
    }

    /** Vehicle parts never travel through portals or gateways on their own; the vehicle would split across worlds. */
    @EventHandler(ignoreCancelled = true)
    public void onPortal(org.bukkit.event.entity.EntityPortalEvent event) {
        if (role(event.getEntity()) != null) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPartTeleport(org.bukkit.event.entity.EntityTeleportEvent event) {
        Entity e = event.getEntity();
        if (role(e) == null || event.getTo() == null || event.getTo().getWorld() == null) return;
        if (!event.getTo().getWorld().equals(e.getWorld())) event.setCancelled(true);
    }

    // ------------------------------------------------------------------ damage, locking
    @EventHandler(priority = EventPriority.HIGH)
    public void onAttack(PrePlayerAttackEntityEvent event) {
        Player p = event.getPlayer();
        if (tryFire(p)) {
            event.setCancelled(true);
            return;
        }
        Interaction root = rootOf(event.getAttacked());
        if (root == null) return;
        event.setCancelled(true);
        if (riding(p, root)) return;
        VehicleType t = typeOf(root);
        if (t == null) return;
        if (p.getUniqueId().equals(ownerOf(root))) {
            if (p.isSneaking()) setLock(p, root, t, !locked(root));
            else p.sendActionBar(Component.text("Sneak + left-click to lock or unlock, sneak + right-click to pick up", NamedTextColor.GRAY));
            return;
        }
        long now = p.getWorld().getGameTime();
        Long lastHit = this.lastHit.get(p.getUniqueId());
        if (lastHit != null && now - lastHit < HIT_COOLDOWN) return;
        this.lastHit.put(p.getUniqueId(), now);
        double dmg = 1;
        AttributeInstance a = p.getAttribute(org.bukkit.attribute.Attribute.ATTACK_DAMAGE);
        if (a != null) dmg = Math.max(1, a.getValue() * Math.max(0.2, p.getAttackCooldown()));
        damage(root, t, dmg);
    }

    // ------------------------------------------------------------------ weapons
    @EventHandler(priority = EventPriority.LOW)
    public void onSwing(PlayerInteractEvent event) {
        Action a = event.getAction();
        if (a != Action.LEFT_CLICK_AIR && a != Action.LEFT_CLICK_BLOCK) return;
        if (tryFire(event.getPlayer())) event.setCancelled(true);
    }

    /** The active vehicle this player is driving, or null. */
    private Vehicle drivenBy(Player p) {
        Entity seat = p.getVehicle();
        if (seat == null || !"carrier".equals(role(seat))) return null;
        Interaction root = rootOf(seat);
        Vehicle v = root == null ? null : active.get(root.getUniqueId());
        return v != null && p.equals(v.driver()) ? v : null;
    }

    /** Fires the driven vehicle's weapon. Returns true when the click belonged to an armed vehicle. */
    private boolean tryFire(Player p) {
        Vehicle v = drivenBy(p);
        if (v == null) return false;
        Weapon weapon = weaponFor(v.type);
        if (weapon == null) return false;
        World w = p.getWorld();
        if (!p.hasPermission("vehicles.weapons")) return true;
        if (Boolean.FALSE.equals(w.getGameRuleValue(org.bukkit.GameRules.PVP)) || weaponsDisabledWorlds.contains(w.getName())) {
            p.sendActionBar(Component.text("Weapons are disabled here.", NamedTextColor.RED));
            return true;
        }
        long now = w.getGameTime();
        Long last = lastShot.get(v.root.getUniqueId());
        if (last != null && now - last < weapon.cooldown()) return true;
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection();
        // ground vehicles cannot aim steeply into the ground they stand on
        if (!v.type.flies() && dir.getY() < -0.35) dir.setY(-0.35).normalize();
        double clearance = Math.max(v.type.colHalfLength, v.type.colHalfWidth) + 1.5 + Math.abs(v.speed);
        if (w.rayTraceBlocks(eye, dir, clearance, FluidCollisionMode.NEVER, true) != null) {
            p.sendActionBar(Component.text("No room to fire here.", NamedTextColor.RED));
            return true;
        }
        lastShot.put(v.root.getUniqueId(), now);
        Location from = eye.clone().add(dir.clone().multiply(clearance));
        Vector velocity = dir.clone().multiply(weapon.speed());
        Snowball shell = w.spawn(from, Snowball.class, e -> {
            e.setShooter(p);
            e.setItem(new ItemStack(Material.FIRE_CHARGE));
            e.setGravity(weapon.gravity());
            e.setPersistent(false);
            e.setVelocity(velocity);
        });
        shots.put(shell.getUniqueId(), new Shot(weapon, p.getUniqueId(), v.root.getUniqueId(), now));
        w.playSound(from, weapon.sound(), org.bukkit.SoundCategory.PLAYERS, 1.6f, 1.2f);
        w.spawnParticle(Particle.LARGE_SMOKE, from, 8, 0.2, 0.2, 0.2, 0.02);
        w.spawnParticle(Particle.FLAME, from, 6, 0.15, 0.15, 0.15, 0.03);
        return true;
    }

    private void tickShots() {
        for (Iterator<Map.Entry<UUID, Shot>> it = shots.entrySet().iterator(); it.hasNext();) {
            var e = it.next();
            Entity pr = Bukkit.getEntity(e.getKey());
            if (pr == null || !pr.isValid()) {
                it.remove();
                continue;
            }
            Shot shot = e.getValue();
            Location at = pr.getLocation();
            if (shot.weapon().smokeTrail()) at.getWorld().spawnParticle(Particle.SMOKE, at, 2, 0.05, 0.05, 0.05, 0.01);
            at.getWorld().spawnParticle(Particle.FLAME, at, 1, 0.03, 0.03, 0.03, 0.0);
            if (at.getWorld().getGameTime() - shot.born() > SHOT_LIFETIME) {
                it.remove();
                pr.remove();
                detonate(shot, at);
            }
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onShotHit(ProjectileHitEvent event) {
        Projectile pr = event.getEntity();
        Shot shot = shots.get(pr.getUniqueId());
        if (shot == null) return;
        event.setCancelled(true);
        Entity hit = event.getHitEntity();
        if (hit != null) {
            // fly through the shooter and the vehicle that fired
            if (hit.getUniqueId().equals(shot.shooter())) return;
            Interaction r = rootOf(hit);
            if (r != null && r.getUniqueId().equals(shot.vehicle())) return;
        }
        shots.remove(pr.getUniqueId());
        Location at = pr.getLocation();
        pr.remove();
        detonate(shot, at);
    }

    /** An explosion that hurts players, mobs and vehicles but never breaks blocks or starts fires. */
    private void detonate(Shot shot, Location at) {
        World w = at.getWorld();
        Weapon weapon = shot.weapon();
        detonating = shot;
        try {
            w.createExplosion(Bukkit.getPlayer(shot.shooter()), at, weapon.power(), false, false);
        } finally {
            detonating = null;
        }
        double radius = weapon.power() * 2;
        for (Entity e : w.getNearbyEntities(at, radius, radius, radius)) {
            if (!(e instanceof Interaction i) || !"root".equals(role(i)) || i.getUniqueId().equals(shot.vehicle()) || !i.isValid()) continue;
            VehicleType t = typeOf(i);
            if (t == null) continue;
            double dmg = weapon.vehicleDamage() * Math.max(0, 1 - i.getLocation().distance(at) / radius);
            if (dmg >= 1) damage(i, t, dmg);
        }
    }

    /**
     * Vehicle shots only hurt living things. Dropped items, item frames, paintings, armor stands and end crystals are
     * spared (a crystal would set off a real, block-breaking explosion), and so are the riders of the firing vehicle.
     */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBlast(EntityDamageEvent event) {
        Shot shot = detonating;
        if (shot == null) return;
        Entity e = event.getEntity();
        if (!(e instanceof org.bukkit.entity.LivingEntity) || e instanceof ArmorStand) {
            event.setCancelled(true);
            return;
        }
        if (!(e instanceof Player p)) return;
        Entity seat = p.getVehicle();
        Interaction r = seat == null ? null : rootOf(seat);
        if (r != null && r.getUniqueId().equals(shot.vehicle())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBlastHanging(org.bukkit.event.hanging.HangingBreakEvent event) {
        if (detonating != null) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onProjectile(ProjectileHitEvent event) {
        Interaction root = rootOf(event.getHitEntity());
        if (root == null) return;
        Projectile pr = event.getEntity();
        if (pr.getShooter() instanceof Player p && riding(p, root)) return;
        VehicleType t = typeOf(root);
        if (t != null) damage(root, t, 4);
    }

    private void damage(Interaction root, VehicleType t, double amount) {
        PersistentDataContainer pdc = root.getPersistentDataContainer();
        int hp = pdc.getOrDefault(kHp, PersistentDataType.INTEGER, t.hp);
        hp -= (int) Math.ceil(amount);
        Location l = root.getLocation().add(0, t.attach, 0);
        root.getWorld().spawnParticle(Particle.CRIT, l, 6, 0.3, 0.3, 0.3, 0.1);
        root.getWorld().playSound(l, "minecraft:entity.iron_golem.hurt", 0.6f, 1.4f);
        if (hp > 0) {
            pdc.set(kHp, PersistentDataType.INTEGER, hp);
            return;
        }
        wreck(root, t);
    }

    /** Destroys the vehicle without touching any blocks and gives the item back to its owner. */
    private void wreck(Interaction root, VehicleType t) {
        Location l = root.getLocation().add(0, t.attach, 0);
        root.getWorld().spawnParticle(Particle.EXPLOSION, l, 3, 0.6, 0.4, 0.6, 0);
        root.getWorld().spawnParticle(Particle.LARGE_SMOKE, l, 20, 0.8, 0.6, 0.8, 0.02);
        root.getWorld().playSound(l, "minecraft:entity.generic.explode", 1f, 1f);
        UUID owner = ownerOf(root);
        ItemStack item = storedItem(root, t);
        Vehicle v = active.get(root.getUniqueId());
        if (v != null) for (Player p : v.riders()) tell(p, "The " + t.name + " was wrecked!", NamedTextColor.RED);
        destroy(root);
        if (item == null || owner == null) return;
        Player o = Bukkit.getPlayer(owner);
        if (o != null) {
            for (ItemStack left : o.getInventory().addItem(item).values()) o.getWorld().dropItemNaturally(o.getLocation(), left);
            tell(o, "Your " + t.name + " was wrecked. It has been returned to your inventory.", NamedTextColor.GOLD);
        } else {
            pending.computeIfAbsent(owner, k -> new ArrayList<>()).add(Base64.getEncoder().encodeToString(item.serializeAsBytes()));
            dirty = true;
        }
    }

    private void setLock(Player p, Interaction root, VehicleType t, boolean lock) {
        root.getPersistentDataContainer().set(kLocked, PersistentDataType.BYTE, (byte) (lock ? 1 : 0));
        root.getWorld().playSound(root.getLocation(), lock ? "minecraft:block.iron_door.close" : "minecraft:block.iron_door.open", 0.6f, 1.4f);
        tell(p, t.name + (lock ? " locked. Only you can get in." : " unlocked."), NamedTextColor.GREEN);
    }

    @EventHandler
    public void onQuit(org.bukkit.event.player.PlayerQuitEvent event) {
        lastPlace.remove(event.getPlayer().getUniqueId());
        lastClick.remove(event.getPlayer().getUniqueId());
        lastHit.remove(event.getPlayer().getUniqueId());
        switching.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        List<String> list = pending.remove(event.getPlayer().getUniqueId());
        if (list == null || list.isEmpty()) return;
        dirty = true;
        Player p = event.getPlayer();
        for (String s : list) {
            try {
                ItemStack item = ItemStack.deserializeBytes(Base64.getDecoder().decode(s));
                for (ItemStack left : p.getInventory().addItem(item).values()) p.getWorld().dropItemNaturally(p.getLocation(), left);
            } catch (RuntimeException ignored) {
                // a damaged item; skip it
            }
        }
        tell(p, "Your wrecked vehicles were returned to your inventory.", NamedTextColor.GOLD);
    }

    // ------------------------------------------------------------------ chunk loads and removals
    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent event) {
        for (Entity e : event.getEntities()) {
            String r = role(e);
            if (r == null) continue;
            switch (r) {
                case "hull" -> { if (!(e.getVehicle() instanceof Interaction)) e.remove(); }
                case "model" -> {
                    // older builds let root teleports turn the model entity; its rotation comes from the transform
                    if (!(e.getVehicle() instanceof Interaction)) e.remove();
                    else e.setRotation(0, 0);
                }
                case "seat", "carrier" -> e.remove();
                case "root" -> {
                    Interaction root = (Interaction) e;
                    if (purged.remove(root.getUniqueId())) {
                        dirty = true;
                        for (Entity pass : new ArrayList<>(root.getPassengers())) if (!(pass instanceof Player)) pass.remove();
                        root.remove();
                        continue;
                    }
                    VehicleType t = typeOf(root);
                    if (t == null) continue;
                    if (modelOf(root) == null) spawnModel(root, t);
                    if (!registry.containsKey(root.getUniqueId())) track(root);
                    // a crash while driving leaves the root without its click box
                    if (!active.containsKey(root.getUniqueId())) ensureHull(root, t);
                }
                default -> { }
            }
        }
    }

    @EventHandler
    public void onRemove(EntityRemoveEvent event) {
        Entity e = event.getEntity();
        if (!(e instanceof Interaction root) || !"root".equals(role(e))) return;
        EntityRemoveEvent.Cause c = event.getCause();
        if (c == EntityRemoveEvent.Cause.UNLOAD || c == EntityRemoveEvent.Cause.PLUGIN || c == EntityRemoveEvent.Cause.PLAYER_QUIT) return;
        Vehicle v = active.remove(root.getUniqueId());
        if (v != null) removeStands(v, true);
        if (registry.remove(root.getUniqueId()) != null) dirty = true;
        for (Entity pass : new ArrayList<>(root.getPassengers())) if (!(pass instanceof Player)) pass.remove();
    }

    // ------------------------------------------------------------------ the tick loop (driven vehicles only)
    private void tickAll() {
        if (!shots.isEmpty()) tickShots();
        if (active.isEmpty()) return;
        for (Vehicle v : new ArrayList<>(active.values())) {
            if (!v.root.isValid()) {
                active.remove(v.root.getUniqueId());
                removeStands(v, true);
                continue;
            }
            if (!v.model.isValid() || !v.carrier.isValid()) {
                park(v);
                continue;
            }
            Player driver = v.driver();
            if (driver == null && !v.hasRiders() && (v.onGround || !v.type.flies()) && Math.abs(v.speed) < 0.01) {
                park(v);
                continue;
            }
            double crash = v.tick(driver, speedMultiplier);
            if (v.y < v.root.getWorld().getMinHeight() - 8) {
                wreck(v.root, v.type);
                continue;
            }
            v.sync(yawOffset);
            boolean moving = driver != null && (v.type.flies() || Math.abs(v.speed) > 0.02);
            if (moving != v.moving) {
                v.moving = moving;
                v.model.setItemStack(modelStack(v.type, moving));
            }
            if (crash > 1) {
                damage(v.root, v.type, crash);
                if (!v.root.isValid()) continue;
            }
            if (driver != null) effects(v, driver);
        }
    }

    private void effects(Vehicle v, Player driver) {
        VehicleType t = v.type;
        double ratio = Math.min(1, Math.abs(v.speed) / t.speed);
        Location at = new Location(v.root.getWorld(), v.x, v.y + t.attach, v.z);
        if (sounds) {
            Sfx s = SOUNDS.get(t.sound);
            if (s != null && v.ticks % s.interval() == 0) at.getWorld().playSound(at, s.key(), org.bukkit.SoundCategory.NEUTRAL, s.volume(), (float) (s.lowPitch() + (s.highPitch() - s.lowPitch()) * ratio));
        }
        if (particles && v.ticks % 4 == 0 && (v.moving && (ratio > 0.05 || t.flies()))) {
            String key = FX.get(t.fx);
            Particle p = key == null ? null : Registry.PARTICLE_TYPE.get(NamespacedKey.minecraft(key));
            if (p != null && p.getDataType() == Void.class) {
                double yr = Math.toRadians(v.yaw);
                double back = t.colHalfLength + 0.2;
                double bx = v.x - Math.cos(yr) * t.colX + Math.sin(yr) * (t.colZ + back);
                double bz = v.z - Math.sin(yr) * t.colX - Math.cos(yr) * (t.colZ + back);
                Location ex = new Location(at.getWorld(), bx, v.y + Math.min(0.5, t.colHeight * 0.3), bz);
                at.getWorld().spawnParticle(p, ex, 1, 0.08, 0.05, 0.08, 0.01);
            }
        }
        if (v.ticks % 4 == 0) {
            int hp = v.root.getPersistentDataContainer().getOrDefault(kHp, PersistentDataType.INTEGER, t.hp);
            Component bar = Component.text(t.name + "  ", NamedTextColor.GOLD)
                    .append(Component.text(Math.round(Math.abs(v.speed) * 72) + " km/h", NamedTextColor.WHITE))
                    .append(Component.text("   Health " + hp + "/" + t.hp, hp * 3 < t.hp ? NamedTextColor.RED : NamedTextColor.GREEN));
            if (t.flies()) bar = bar.append(Component.text("   Altitude " + Math.round(v.y), NamedTextColor.AQUA));
            if (locked(v.root)) bar = bar.append(Component.text("   Locked", NamedTextColor.GRAY));
            Weapon weapon = weaponFor(t);
            if (weapon != null) {
                Long last = lastShot.get(v.root.getUniqueId());
                long left = last == null ? 0 : weapon.cooldown() - (driver.getWorld().getGameTime() - last);
                bar = bar.append(left <= 0
                        ? Component.text("   " + weapon.name() + " ready", NamedTextColor.YELLOW)
                        : Component.text(String.format(Locale.ROOT, "   Reloading %.1fs", left / 20.0), NamedTextColor.RED));
            }
            driver.sendActionBar(bar);
        }
    }

    // ------------------------------------------------------------------ commands
    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, String[] args) {
        String sub = args.length == 0 ? "list" : args[0].toLowerCase(Locale.ROOT);
        boolean admin = sender.hasPermission("vehicles.admin");
        switch (sub) {
            case "list" -> {
                if (!(sender instanceof Player p)) { sender.sendMessage("Players only."); return true; }
                prune(p.getUniqueId());
                var mine = ownedBy(p.getUniqueId());
                tell(p, "Your vehicles (" + mine.size() + "/" + maxPerPlayer + "):", NamedTextColor.GOLD);
                int n = 1;
                for (var e : mine) {
                    VehicleType t = types.get(e.getValue().type());
                    String where = e.getValue().world();
                    if (p.getWorld().getName().equals(where)) {
                        double d = Math.hypot(p.getLocation().getX() - e.getValue().x(), p.getLocation().getZ() - e.getValue().z());
                        where = Math.round(d) + " blocks away";
                    } else where = "in " + where;
                    p.sendMessage(Component.text(" " + n++ + ". " + (t != null ? t.name : e.getValue().type()) + " - " + where, NamedTextColor.YELLOW));
                }
                p.sendMessage(Component.text("Commands: /vehicles enter, drive, pickup, lock, unlock", NamedTextColor.GRAY));
            }
            case "enter", "pickup", "lock", "unlock" -> {
                if (!(sender instanceof Player p)) { sender.sendMessage("Players only."); return true; }
                Interaction root = p.getVehicle() != null ? rootOf(p.getVehicle()) : null;
                if (root == null) root = nearest(p, sub.equals("enter") ? null : p.getUniqueId());
                if (root == null) { tell(p, sub.equals("enter") ? "No vehicle within 6 blocks." : "No vehicle of yours within 6 blocks.", NamedTextColor.RED); return true; }
                // entering by command must not reach a vehicle behind a wall
                if (sub.equals("enter") && !riding(p, root) && !p.hasLineOfSight(root)) { tell(p, "You cannot reach that vehicle from here.", NamedTextColor.RED); return true; }
                VehicleType t = typeOf(root);
                if (t == null) return true;
                boolean mine = p.getUniqueId().equals(ownerOf(root)) || admin;
                switch (sub) {
                    case "enter" -> use(p, root);
                    case "pickup" -> { if (mine) pickUp(p, root, t); else tell(p, "Only the owner can pick this up.", NamedTextColor.RED); }
                    default -> { if (mine) setLock(p, root, t, sub.equals("lock")); else tell(p, "Only the owner can lock this.", NamedTextColor.RED); }
                }
            }
            case "drive" -> {
                if (!(sender instanceof Player p)) { sender.sendMessage("Players only."); return true; }
                takeWheel(p);
            }
            case "give" -> {
                if (!admin) { sender.sendMessage(Component.text("No permission.", NamedTextColor.RED)); return true; }
                if (args.length < 3) { sender.sendMessage("Usage: /vehicles give <player> <type>"); return true; }
                Player target = Bukkit.getPlayerExact(args[1]);
                VehicleType t = types.get(args[2]);
                if (target == null || t == null) { sender.sendMessage("Unknown player or vehicle type."); return true; }
                for (ItemStack left : target.getInventory().addItem(itemFor(t)).values()) target.getWorld().dropItemNaturally(target.getLocation(), left);
                sender.sendMessage("Gave " + t.name + " to " + target.getName() + ".");
            }
            case "types" -> {
                if (!admin) { sender.sendMessage(Component.text("No permission.", NamedTextColor.RED)); return true; }
                sender.sendMessage(types.size() + " vehicle types: " + String.join(", ", types.keySet()));
            }
            case "purge" -> {
                if (!admin) { sender.sendMessage(Component.text("No permission.", NamedTextColor.RED)); return true; }
                if (args.length < 2) { sender.sendMessage("Usage: /vehicles purge <player>"); return true; }
                var off = Bukkit.getOfflinePlayerIfCached(args[1]);
                if (off == null) { sender.sendMessage("Unknown player."); return true; }
                int removed = 0;
                for (var e : ownedBy(off.getUniqueId())) {
                    if (Bukkit.getEntity(e.getKey()) instanceof Interaction root) { destroy(root); removed++; }
                    else {
                        // removed as soon as its chunk loads
                        registry.remove(e.getKey());
                        purged.add(e.getKey());
                    }
                }
                dirty = true;
                sender.sendMessage("Removed " + removed + " loaded vehicles of " + args[1] + " and cleared their records.");
            }
            case "reload" -> {
                if (!admin) { sender.sendMessage(Component.text("No permission.", NamedTextColor.RED)); return true; }
                loadSettings();
                loadTypes();
                sender.sendMessage("Vehicles reloaded: " + types.size() + " types.");
            }
            default -> sender.sendMessage(Component.text("Usage: /vehicles [list|enter|drive|pickup|lock|unlock]", NamedTextColor.YELLOW));
        }
        return true;
    }

    /** Moves a passenger into the empty driver's seat, for example when the driver has left a flying vehicle. */
    private void takeWheel(Player p) {
        Entity seat = p.getVehicle();
        Interaction root = seat == null || !"seat".equals(role(seat)) ? null : rootOf(seat);
        Vehicle v = root == null ? null : active.get(root.getUniqueId());
        if (v == null) { tell(p, "Sit in a vehicle's passenger seat first.", NamedTextColor.RED); return; }
        if (v.driver() != null) { tell(p, "Someone is already driving.", NamedTextColor.RED); return; }
        if (!p.hasPermission("vehicles.use")) { tell(p, "You are not allowed to use vehicles.", NamedTextColor.RED); return; }
        if (locked(root) && !p.getUniqueId().equals(ownerOf(root)) && !p.hasPermission("vehicles.admin")) { tell(p, "This " + v.type.name + " is locked.", NamedTextColor.RED); return; }
        switching.add(p.getUniqueId());
        try {
            seat.removePassenger(p);
            if (!v.carrier.addPassenger(p)) seat.addPassenger(p);
        } finally {
            switching.remove(p.getUniqueId());
        }
        if (seat.getPassengers().isEmpty()) {
            v.seats.values().removeIf(s -> s.equals(seat));
            seat.remove();
        }
        if (p.equals(v.driver())) tell(p, controls(v.type), NamedTextColor.GRAY);
    }

    private Interaction nearest(Player p, UUID owner) {
        Interaction best = null;
        double bd = Double.MAX_VALUE;
        for (Entity e : p.getNearbyEntities(6, 4, 6)) {
            if (!(e instanceof Interaction i) || !"root".equals(role(i))) continue;
            if (owner != null && !owner.equals(ownerOf(i)) && !p.hasPermission("vehicles.admin")) continue;
            double d = e.getLocation().distanceSquared(p.getLocation());
            if (d < bd) { bd = d; best = i; }
        }
        return best;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, String[] args) {
        List<String> opts = new ArrayList<>(List.of("list", "enter", "drive", "pickup", "lock", "unlock"));
        if (sender.hasPermission("vehicles.admin")) opts.addAll(List.of("give", "types", "purge", "reload"));
        if (args.length == 1) return opts.stream().filter(s -> s.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
        if (args.length == 3 && args[0].equalsIgnoreCase("give")) return types.keySet().stream().filter(s -> s.startsWith(args[2])).toList();
        if (args.length == 2 && (args[0].equalsIgnoreCase("give") || args[0].equalsIgnoreCase("purge"))) return null;
        return Collections.emptyList();
    }

    private static void tell(Player p, String msg, NamedTextColor color) {
        p.sendMessage(Component.text(msg, color));
    }
}
