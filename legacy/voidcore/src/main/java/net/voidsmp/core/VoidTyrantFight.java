package net.voidsmp.core;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BossBar;
import org.bukkit.boss.DragonBattle;
import org.bukkit.entity.EnderCrystal;
import org.bukkit.entity.EnderDragon;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Firework;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityRemoveEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

/** Runs the four-phase Void Tyrant encounter on top of the vanilla dragon fight. */
final class VoidTyrantFight implements Listener {

    private static final double BASE_HEALTH = 500.0;
    private static final double HEALTH_PER_PLAYER = 250.0;
    private static final double MAX_HEALTH = 2000.0;
    private static final double ARENA_RADIUS = 220.0;
    private static final int MAX_MINIONS = 18;
    private static final int PILLAR_COUNT = 10;
    private static final double PILLAR_RADIUS = 42.0;

    private static final String[] PHASE_NAMES = {"Awakening", "Crystal Rebirth", "Void Storm", "Last Stand"};
    private static final BarColor[] PHASE_COLORS = {BarColor.PURPLE, BarColor.BLUE, BarColor.PINK, BarColor.RED};

    private final JavaPlugin plugin;
    private final VoidMobs mobs;
    private final NamespacedKey tyrantKey;
    private final Set<UUID> participants = new HashSet<>();
    private final Set<UUID> minions = new HashSet<>();
    private final Set<UUID> defeated = new HashSet<>();

    private BukkitTask task;
    private EnderDragon dragon;
    private int phase;
    private int scaledFor;
    private long seconds;

    VoidTyrantFight(JavaPlugin plugin, VoidMobs mobs) {
        this.plugin = plugin;
        this.mobs = mobs;
        this.tyrantKey = new NamespacedKey(plugin, "void_tyrant");
    }

    void start() {
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 40L, 20L);
    }

    void shutdown() {
        if (task != null) {
            task.cancel();
        }
        clearMinions();
    }

    private void tick() {
        if (dragon != null && isDying(dragon)) {
            victory();
            return;
        }
        if (dragon != null && !dragon.isValid()) {
            release();
        }
        if (dragon == null) {
            dragon = findDragon();
            if (dragon == null) {
                return;
            }
            adopt();
        }

        seconds++;
        List<Player> targets = targets();
        if (participants.isEmpty() && !targets.isEmpty()) {
            showTitle("The Void Tyrant Awakens", "Destroy the crystals. Survive the storm.", NamedTextColor.DARK_PURPLE);
            playSound(Sound.ENTITY_ENDER_DRAGON_GROWL);
        }
        targets.forEach(player -> participants.add(player.getUniqueId()));
        scaleHealth(Math.max(1, participants.size()));
        advancePhase();
        if (!targets.isEmpty()) {
            runAttacks(targets);
        }
    }

    private EnderDragon findDragon() {
        for (World world : Bukkit.getWorlds()) {
            if (world.getEnvironment() != World.Environment.THE_END) {
                continue;
            }
            for (EnderDragon candidate : world.getEntitiesByClass(EnderDragon.class)) {
                if (candidate.isValid() && !isDying(candidate) && !defeated.contains(candidate.getUniqueId())) {
                    return candidate;
                }
            }
        }
        return null;
    }

    private void adopt() {
        boolean fresh = !dragon.getPersistentDataContainer().has(tyrantKey, PersistentDataType.BOOLEAN);
        dragon.getPersistentDataContainer().set(tyrantKey, PersistentDataType.BOOLEAN, true);
        participants.clear();
        seconds = 0;
        scaledFor = fresh ? 0 : (int) Math.round((maxHealth() - BASE_HEALTH) / HEALTH_PER_PLAYER);
        phase = phaseFor(healthFraction());
        dragon.customName(Component.text("Void Tyrant", NamedTextColor.DARK_PURPLE));
        updateBar();
    }

    private void release() {
        clearMinions();
        dragon = null;
        phase = 0;
    }

    private void scaleHealth(int players) {
        if (players <= scaledFor) {
            return;
        }
        double fraction = healthFraction();
        double target = Math.min(MAX_HEALTH, BASE_HEALTH + HEALTH_PER_PLAYER * players);
        AttributeInstance attribute = dragon.getAttribute(Attribute.MAX_HEALTH);
        if (attribute == null) {
            return;
        }
        attribute.setBaseValue(target);
        dragon.setHealth(Math.min(attribute.getValue(), attribute.getValue() * fraction));
        scaledFor = players;
    }

    private void advancePhase() {
        int next = phaseFor(healthFraction());
        if (next <= phase) {
            return;
        }
        phase = next;
        updateBar();
        showTitle("Phase " + phase + ": " + PHASE_NAMES[phase - 1], "", NamedTextColor.LIGHT_PURPLE);
        playSound(Sound.ENTITY_WITHER_SPAWN);

        List<Player> targets = targets();
        switch (phase) {
            case 2 -> {
                respawnCrystals(4);
                spawnWave(targets, VoidMobs.Kind.KNIGHT);
            }
            case 3 -> spawnWave(targets, VoidMobs.Kind.SHADE);
            case 4 -> {
                respawnCrystals(2);
                spawnWave(targets, VoidMobs.Kind.STALKER);
                targets.stream().findAny().ifPresent(player -> {
                    Location ground = groundNear(player);
                    if (ground != null) {
                        minions.add(mobs.spawn(ground, VoidMobs.Kind.HERALD).getUniqueId());
                    }
                });
            }
            default -> { }
        }
    }

    private void runAttacks(List<Player> targets) {
        switch (phase) {
            case 1 -> {
                if (every(12)) targets.forEach(this::meteor);
            }
            case 2 -> {
                if (every(9)) targets.forEach(this::meteor);
                if (every(20)) shockwave(targets);
                if (every(45)) spawnWave(targets, VoidMobs.Kind.KNIGHT);
            }
            case 3 -> {
                if (every(7)) targets.forEach(this::meteor);
                if (every(5)) targets.forEach(this::lightning);
                if (every(30)) gravityWell(targets);
                if (every(33)) targets.forEach(VoidTyrantFight::darkness);
                if (every(40)) spawnWave(targets, VoidMobs.Kind.SHADE);
            }
            case 4 -> {
                if (every(4)) targets.forEach(this::meteor);
                if (every(3)) targets.forEach(this::lightning);
                if (every(15)) shockwave(targets);
                if (every(30)) spawnWave(targets, VoidMobs.Kind.STALKER);
            }
            default -> { }
        }
    }

    private boolean every(int interval) {
        return seconds % interval == 0;
    }

    private void meteor(Player target) {
        Location impact = target.getLocation();
        World world = impact.getWorld();
        EnderDragon source = dragon;
        int[] pulses = {0};
        Bukkit.getScheduler().runTaskTimer(plugin, warning -> {
            if (++pulses[0] > 8) {
                warning.cancel();
                world.createExplosion(impact, 3.5f, false, false, source);
                return;
            }
            for (int i = 0; i < 16; i++) {
                double angle = Math.PI * 2 * i / 16;
                Location point = impact.clone().add(Math.cos(angle) * 3, 0.2, Math.sin(angle) * 3);
                world.spawnParticle(Particle.REVERSE_PORTAL, point, 3, 0.05, 0.05, 0.05, 0.0);
            }
        }, 0L, 5L);
    }

    private void lightning(Player target) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        Location strike = target.getLocation().add(random.nextDouble(-4, 4), 0, random.nextDouble(-4, 4));
        target.getWorld().strikeLightningEffect(strike);
        if (target.getLocation().distanceSquared(strike) <= 6.25) {
            target.damage(6.0, dragon);
        }
    }

    private void shockwave(List<Player> targets) {
        Location center = new Location(dragon.getWorld(), 0.5, targets.getFirst().getY(), 0.5);
        center.getWorld().playSound(center, Sound.ENTITY_GENERIC_EXPLODE, 2.0f, 0.5f);
        for (Player player : targets) {
            Vector away = player.getLocation().toVector().subtract(center.toVector()).setY(0);
            if (away.lengthSquared() < 3600.0 && away.lengthSquared() > 0.01) {
                player.setVelocity(away.normalize().multiply(1.1).setY(0.5));
            }
        }
    }

    private void gravityWell(List<Player> targets) {
        Location anchor = targets.get(ThreadLocalRandom.current().nextInt(targets.size())).getLocation();
        int[] pulses = {0};
        Bukkit.getScheduler().runTaskTimer(plugin, pull -> {
            if (++pulses[0] > 6) {
                pull.cancel();
                return;
            }
            anchor.getWorld().spawnParticle(Particle.PORTAL, anchor, 80, 3.0, 1.0, 3.0, 1.0);
            for (Player player : targets) {
                if (!player.isOnline() || player.getWorld() != anchor.getWorld()) {
                    continue;
                }
                Vector pullVector = anchor.toVector().subtract(player.getLocation().toVector());
                if (pullVector.lengthSquared() < 1600.0 && pullVector.lengthSquared() > 1.0) {
                    player.setVelocity(player.getVelocity().add(pullVector.normalize().multiply(0.35)));
                }
            }
        }, 0L, 10L);
    }

    private static void darkness(Player player) {
        player.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, 60, 0, false, false));
    }

    private void spawnWave(List<Player> targets, VoidMobs.Kind kind) {
        minions.removeIf(id -> {
            Entity entity = Bukkit.getEntity(id);
            return entity == null || !entity.isValid();
        });
        for (Player player : targets) {
            for (int i = 0; i < 2 && minions.size() < MAX_MINIONS; i++) {
                Location ground = groundNear(player);
                if (ground == null) {
                    continue;
                }
                Location spawn = kind == VoidMobs.Kind.SHADE ? ground.add(0, 12, 0) : ground;
                LivingEntity mob = mobs.spawn(spawn, kind);
                mob.getWorld().spawnParticle(Particle.REVERSE_PORTAL, mob.getLocation(), 40, 0.5, 1.0, 0.5, 0.05);
                minions.add(mob.getUniqueId());
            }
        }
    }

    private static Location groundNear(Player player) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        World world = player.getWorld();
        for (int attempt = 0; attempt < 10; attempt++) {
            double angle = random.nextDouble(Math.PI * 2);
            double radius = random.nextDouble(7.0, 14.0);
            int x = (int) Math.floor(player.getX() + Math.cos(angle) * radius);
            int z = (int) Math.floor(player.getZ() + Math.sin(angle) * radius);
            Block top = world.getHighestBlockAt(x, z);
            if (top.getY() > world.getMinHeight() && top.getType().isSolid()) {
                return top.getLocation().add(0.5, 1.0, 0.5);
            }
        }
        return null;
    }

    private void respawnCrystals(int count) {
        World world = dragon.getWorld();
        List<Location> tops = new ArrayList<>();
        for (int i = 0; i < PILLAR_COUNT; i++) {
            double angle = 2.0 * (-Math.PI + (Math.PI / PILLAR_COUNT) * i);
            int x = (int) Math.floor(PILLAR_RADIUS * Math.cos(angle));
            int z = (int) Math.floor(PILLAR_RADIUS * Math.sin(angle));
            for (int y = 130; y >= 60; y--) {
                if (world.getBlockAt(x, y, z).getType() == Material.BEDROCK) {
                    tops.add(new Location(world, x + 0.5, y + 1.0, z + 0.5));
                    break;
                }
            }
        }
        Collections.shuffle(tops);
        int placed = 0;
        for (Location top : tops) {
            if (placed >= count) {
                return;
            }
            if (world.getNearbyEntitiesByType(EnderCrystal.class, top, 1.5).isEmpty()) {
                world.spawn(top, EnderCrystal.class, crystal -> crystal.setShowingBottom(true));
                world.strikeLightningEffect(top);
                placed++;
            }
        }
    }

    private void victory() {
        World world = dragon.getWorld();
        defeated.add(dragon.getUniqueId());
        clearMinions();
        showTitle("The Void Tyrant Has Fallen", "The End is yours.", NamedTextColor.GOLD);
        Bukkit.broadcast(Component.text("The Void Tyrant has been defeated!", NamedTextColor.GOLD));

        for (UUID id : participants) {
            Player player = Bukkit.getPlayer(id);
            if (player != null) {
                reward(player);
                if (player.getWorld() == world) {
                    celebrate(player);
                }
            }
        }
        participants.clear();
        dragon = null;
        phase = 0;
    }

    private static void reward(Player player) {
        player.giveExp(1500);
        List<ItemStack> items = List.of(
                new ItemStack(Material.ELYTRA),
                new ItemStack(Material.NETHERITE_INGOT, 2),
                new ItemStack(Material.TOTEM_OF_UNDYING),
                new ItemStack(Material.ENCHANTED_GOLDEN_APPLE, 2));
        for (ItemStack item : items) {
            player.getInventory().addItem(item).values()
                    .forEach(left -> player.getWorld().dropItemNaturally(player.getLocation(), left));
        }
    }

    private static void celebrate(Player player) {
        for (int i = 0; i < 4; i++) {
            Location spot = player.getLocation().add(i * 2.0 - 3.0, 1.0, 3.0 - i * 2.0);
            player.getWorld().spawn(spot, Firework.class, firework -> {
                FireworkMeta meta = firework.getFireworkMeta();
                meta.addEffect(FireworkEffect.builder()
                        .with(FireworkEffect.Type.BALL_LARGE)
                        .withColor(Color.PURPLE)
                        .withFade(Color.WHITE)
                        .trail(true)
                        .build());
                meta.setPower(1);
                firework.setFireworkMeta(meta);
            });
        }
    }

    /** Catches deaths that skip the dying animation, such as /kill. */
    @EventHandler
    public void onDragonRemoved(EntityRemoveEvent event) {
        if (dragon != null && event.getCause() == EntityRemoveEvent.Cause.DEATH
                && event.getEntity().getUniqueId().equals(dragon.getUniqueId())) {
            victory();
        }
    }

    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent event) {
        if (dragon != null && event.getPlayer().getWorld() == dragon.getWorld()) {
            event.setKeepInventory(true);
            event.getDrops().clear();
            event.setKeepLevel(true);
            event.setDroppedExp(0);
        }
    }

    private List<Player> targets() {
        List<Player> targets = new ArrayList<>();
        for (Player player : dragon.getWorld().getPlayers()) {
            boolean vulnerable = player.getGameMode() == GameMode.SURVIVAL || player.getGameMode() == GameMode.ADVENTURE;
            if (vulnerable && !player.isDead() && !player.hasMetadata("vanished")
                    && Math.hypot(player.getX(), player.getZ()) <= ARENA_RADIUS) {
                targets.add(player);
            }
        }
        return targets;
    }

    private void updateBar() {
        DragonBattle battle = dragon.getWorld().getEnderDragonBattle();
        if (battle == null || phase < 1) {
            return;
        }
        BossBar bar = battle.getBossBar();
        bar.setTitle("Void Tyrant - " + PHASE_NAMES[phase - 1]);
        bar.setColor(PHASE_COLORS[phase - 1]);
    }

    private void showTitle(String title, String subtitle, NamedTextColor color) {
        Title display = Title.title(
                Component.text(title, color),
                Component.text(subtitle, NamedTextColor.GRAY),
                Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(3), Duration.ofSeconds(1)));
        dragon.getWorld().getPlayers().forEach(player -> player.showTitle(display));
    }

    private void playSound(Sound sound) {
        dragon.getWorld().getPlayers().forEach(player -> player.playSound(player.getLocation(), sound, 1.0f, 0.8f));
    }

    private void clearMinions() {
        for (UUID id : minions) {
            Entity entity = Bukkit.getEntity(id);
            if (entity != null) {
                entity.remove();
            }
        }
        minions.clear();
    }

    private static boolean isDying(EnderDragon candidate) {
        return candidate.getHealth() <= 0.0 || candidate.getPhase() == EnderDragon.Phase.DYING;
    }

    private static int phaseFor(double fraction) {
        if (fraction > 0.70) {
            return 1;
        }
        if (fraction > 0.40) {
            return 2;
        }
        return fraction > 0.15 ? 3 : 4;
    }

    private double maxHealth() {
        AttributeInstance attribute = dragon.getAttribute(Attribute.MAX_HEALTH);
        return attribute == null ? 200.0 : attribute.getValue();
    }

    private double healthFraction() {
        return dragon.getHealth() / maxHealth();
    }

    String status() {
        if (dragon == null) {
            return "Void Tyrant: no active fight.";
        }
        return String.format("Void Tyrant: phase %d, health %.0f/%.0f, participants %d, minions %d",
                phase, dragon.getHealth(), maxHealth(), participants.size(), minions.size());
    }

    String summon() {
        if (dragon != null) {
            return "The Void Tyrant is already active.";
        }
        for (World world : Bukkit.getWorlds()) {
            if (world.getEnvironment() != World.Environment.THE_END) {
                continue;
            }
            DragonBattle battle = world.getEnderDragonBattle();
            if (battle == null) {
                return "The End has no dragon battle.";
            }
            if (battle.getEnderDragon() != null && !isDying(battle.getEnderDragon())) {
                return "The dragon is still alive; the fight starts when players arrive.";
            }
            Location portal = battle.getEndPortalLocation();
            if (portal == null) {
                return "The exit portal has not generated yet.";
            }
            List<EnderCrystal> crystals = new ArrayList<>();
            int[][] offsets = {{3, 0}, {-3, 0}, {0, 3}, {0, -3}};
            for (int[] offset : offsets) {
                Location spot = portal.clone().add(offset[0] + 0.5, 1.0, offset[1] + 0.5);
                crystals.add(world.spawn(spot, EnderCrystal.class, crystal -> crystal.setShowingBottom(false)));
            }
            if (!battle.initiateRespawn(crystals)) {
                crystals.forEach(Entity::remove);
                return "The dragon could not be respawned right now.";
            }
            return "The Void Tyrant is being summoned at the exit portal.";
        }
        return "No End world is loaded.";
    }

    String forcePhase(int requested) {
        if (dragon == null) {
            return "Void Tyrant: no active fight.";
        }
        double[] fractions = {0.65, 0.35, 0.10};
        dragon.setHealth(maxHealth() * fractions[requested - 2]);
        return "Void Tyrant health set for phase " + requested + ".";
    }
}
