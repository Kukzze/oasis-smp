package net.voidsmp.oasis;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Chicken;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

/**
 * Owner-only troll menu. Every troll is harmless and temporary: no items, blocks or
 * inventories are destroyed, and every timed effect is undone when the target quits
 * or the plugin disables.
 */
final class TrollMenu implements Listener, TabExecutor {

    static final String PERMISSION = "oasis.troll";
    private static final int PAGE_SIZE = 45;
    private static final int[] TROLL_SLOTS = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25};
    private static final int SLOT_TARGET = 4;
    private static final int SLOT_BACK = 27;
    private static final int SLOT_STOP = 31;

    private record Troll(String id, String name, Material icon, String description, Consumer<Player> action) {}

    private static final class PickerHolder implements InventoryHolder {
        private final int page;
        private final List<UUID> targets = new ArrayList<>();
        private Inventory inventory;

        PickerHolder(int page) {
            this.page = page;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private static final class MenuHolder implements InventoryHolder {
        private final UUID target;
        private Inventory inventory;

        MenuHolder(UUID target) {
            this.target = target;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    /** Temporary state for one trolled player. */
    private static final class Session {
        final List<BukkitTask> tasks = new ArrayList<>();
        final List<Entity> entities = new ArrayList<>();
        long frozenUntil;
        long noFallUntil;
        long nauseaUntil;
    }

    private final JavaPlugin plugin;
    private final NamespacedKey trollKey;
    private final Map<String, Troll> trolls = new LinkedHashMap<>();
    private final Map<UUID, Session> sessions = new HashMap<>();

    TrollMenu(JavaPlugin plugin) {
        this.plugin = plugin;
        this.trollKey = new NamespacedKey(plugin, "troll_entity");
        define();
    }

    void enable() {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        var command = plugin.getCommand("troll");
        if (command != null) {
            command.setExecutor(this);
            command.setTabCompleter(this);
        }
    }

    void disable() {
        for (UUID id : new ArrayList<>(sessions.keySet())) {
            clear(id);
        }
    }

    // --- Troll definitions ---

    private void define() {
        add("hiss", "Creeper Hiss", Material.CREEPER_HEAD, "Plays a creeper fuse right behind them.", p -> {
            Location behind = p.getLocation().subtract(p.getLocation().getDirection().setY(0).normalize().multiply(1.5));
            p.playSound(behind, Sound.ENTITY_CREEPER_PRIMED, 1f, 1f);
        });
        add("explosion", "Fake Explosion", Material.TNT, "Explosion sound and particles only they can see.", p -> {
            Location at = p.getLocation().add(0, 1, 0);
            p.playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 1f, 1f);
            p.spawnParticle(Particle.EXPLOSION_EMITTER, at, 1);
        });
        add("freeze", "Freeze", Material.PACKED_ICE, "Locks their position for 10 seconds.", p -> {
            Session s = session(p);
            s.frozenUntil = System.currentTimeMillis() + 10_000L;
            s.noFallUntil = Math.max(s.noFallUntil, s.frozenUntil + 3_000L);
            p.playSound(p.getLocation(), Sound.BLOCK_GLASS_BREAK, 1f, 0.6f);
            later(p, 200L, t -> t.setFallDistance(0f));
        });
        add("launch", "Launch", Material.FIREWORK_ROCKET, "Sends them flying. Fall damage is cancelled.", p -> {
            Session s = session(p);
            s.noFallUntil = Math.max(s.noFallUntil, System.currentTimeMillis() + 20_000L);
            p.setFallDistance(0f);
            p.setVelocity(new Vector(0, 2.2, 0));
            p.playSound(p.getLocation(), Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 1f, 1f);
            p.spawnParticle(Particle.CLOUD, p.getLocation(), 20, 0.3, 0.1, 0.3, 0.05);
        });
        add("spin", "Spin", Material.COMPASS, "Spins their view for 3 seconds.", p -> {
            int[] ticks = {0};
            repeat(p, 0L, 1L, (t, task) -> {
                if (++ticks[0] > 60) {
                    task.cancel();
                    return;
                }
                rotate(t, t.getLocation().getYaw() + 36f, t.getLocation().getPitch());
            });
        });
        add("ban", "Fake Ban", Material.BARRIER, "Shows a fake ban screen, then reveals the joke.", p -> {
            p.showTitle(Title.title(
                    Component.text("You have been banned", NamedTextColor.DARK_RED, TextDecoration.BOLD),
                    Component.text("Reason: Suspicious levels of skill", NamedTextColor.GRAY),
                    Title.Times.times(Duration.ofMillis(250), Duration.ofSeconds(4), Duration.ofMillis(250))));
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.5f);
            later(p, 100L, t -> t.showTitle(Title.title(
                    Component.text("Just kidding!", NamedTextColor.GREEN, TextDecoration.BOLD),
                    Component.text("You have been trolled", NamedTextColor.YELLOW),
                    Title.Times.times(Duration.ofMillis(250), Duration.ofSeconds(2), Duration.ofMillis(500)))));
        });
        add("teleport", "Random Teleport", Material.ENDER_PEARL, "Moves them to a safe spot 5 blocks away.", p -> {
            Location target = safeNearby(p.getLocation(), 5);
            if (target == null) {
                return;
            }
            p.teleport(target, PlayerTeleportEvent.TeleportCause.PLUGIN);
            p.playSound(target, Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 1f);
        });
        add("chickens", "Chicken Swarm", Material.EGG, "Surrounds them with chickens that vanish after 15 seconds.", p -> {
            Session s = session(p);
            Location base = p.getLocation();
            ThreadLocalRandom random = ThreadLocalRandom.current();
            for (int i = 0; i < 12; i++) {
                Location at = base.clone().add(random.nextDouble(-2.5, 2.5), 0.5, random.nextDouble(-2.5, 2.5));
                Chicken chicken = base.getWorld().spawn(at, Chicken.class, c -> {
                    c.setPersistent(false);
                    c.setInvulnerable(true);
                    c.setEggLayTime(Integer.MAX_VALUE);
                    c.getPersistentDataContainer().set(trollKey, PersistentDataType.BYTE, (byte) 1);
                });
                s.entities.add(chicken);
            }
            p.playSound(base, Sound.ENTITY_CHICKEN_AMBIENT, 1f, 1f);
            later(p, 300L, t -> removeEntities(session(t), e -> e instanceof Chicken));
        });
        add("hotbar", "Shuffle Hotbar", Material.CHEST, "Shuffles the items in their hotbar slots.", p -> {
            PlayerInventory inv = p.getInventory();
            List<ItemStack> hotbar = new ArrayList<>(9);
            for (int i = 0; i < 9; i++) {
                ItemStack item = inv.getItem(i);
                hotbar.add(item == null ? null : item.clone());
            }
            Collections.shuffle(hotbar);
            for (int i = 0; i < 9; i++) {
                inv.setItem(i, hotbar.get(i));
            }
            p.playSound(p.getLocation(), Sound.ENTITY_ITEM_PICKUP, 1f, 0.8f);
        });
        add("lag", "Fake Lag", Material.CLOCK, "Rubber-bands them back for 6 seconds.", p -> {
            Session s = session(p);
            s.noFallUntil = Math.max(s.noFallUntil, System.currentTimeMillis() + 9_000L);
            ArrayDeque<Location> history = new ArrayDeque<>();
            int[] ticks = {0};
            repeat(p, 0L, 2L, (t, task) -> {
                ticks[0] += 2;
                if (ticks[0] > 120) {
                    task.cancel();
                    return;
                }
                history.addLast(t.getLocation());
                if (history.size() > 8) {
                    history.removeFirst();
                }
                if (ticks[0] % 20 == 0 && history.size() == 8) {
                    Location back = history.getFirst();
                    Location now = t.getLocation();
                    if (back.getWorld() == now.getWorld() && back.distanceSquared(now) > 0.25 && back.distanceSquared(now) < 100) {
                        back.setYaw(now.getYaw());
                        back.setPitch(now.getPitch());
                        t.teleport(back, PlayerTeleportEvent.TeleportCause.PLUGIN);
                        t.setFallDistance(0f);
                        history.clear();
                    }
                }
            });
        });
        add("nausea", "Flip Screen", Material.FERMENTED_SPIDER_EYE, "Turns them around with 10 seconds of nausea.", p -> {
            Session s = session(p);
            s.nauseaUntil = System.currentTimeMillis() + 10_000L;
            p.addPotionEffect(new PotionEffect(PotionEffectType.NAUSEA, 200, 1, false, false, false));
            rotate(p, p.getLocation().getYaw() + 180f, -p.getLocation().getPitch());
        });
        add("anvil", "Falling Anvil", Material.ANVIL, "A fake anvil only they can see drops on their head.", p -> {
            Session s = session(p);
            Location start = p.getLocation().add(-0.5, 12, -0.5);
            start.setYaw(0f);
            start.setPitch(0f);
            BlockDisplay display = p.getWorld().spawn(start, BlockDisplay.class, d -> {
                d.setVisibleByDefault(false);
                d.setPersistent(false);
                d.setBlock(Material.ANVIL.createBlockData());
                d.setTeleportDuration(1);
            });
            p.showEntity(plugin, display);
            s.entities.add(display);
            p.playSound(p.getLocation(), Sound.BLOCK_ANVIL_FALL, 1f, 1f);
            double[] fall = {start.getY(), 0.0};
            int[] ticks = {0};
            repeat(p, 1L, 1L, (t, task) -> {
                if (!display.isValid() || ++ticks[0] > 80) {
                    display.remove();
                    task.cancel();
                    return;
                }
                fall[1] += 0.08;
                fall[0] -= fall[1];
                Location head = t.getLocation();
                double landY = head.getY() + 1.9;
                if (fall[0] <= landY || display.getWorld() != head.getWorld()) {
                    display.remove();
                    t.playSound(head, Sound.BLOCK_ANVIL_LAND, 1f, 1f);
                    t.spawnParticle(Particle.CRIT, head.clone().add(0, 2, 0), 15, 0.3, 0.1, 0.3, 0.1);
                    task.cancel();
                    return;
                }
                display.teleport(new Location(head.getWorld(), head.getX() - 0.5, fall[0], head.getZ() - 0.5));
            });
        });
        add("jumpscare", "Jumpscare", Material.PRISMARINE_SHARD, "Shows the elder guardian face.", p -> p.showElderGuardian(false));
        add("op", "Fake Op", Material.COMMAND_BLOCK, "Sends a fake \"made operator\" message.", p ->
                p.sendMessage(Component.text("[Server: Made " + p.getName() + " a server operator]", NamedTextColor.GRAY, TextDecoration.ITALIC)));
    }

    private void add(String id, String name, Material icon, String description, Consumer<Player> action) {
        trolls.put(id, new Troll(id, name, icon, description, action));
    }

    private interface RepeatingAction {
        void run(Player target, BukkitTask task);
    }

    private void later(Player target, long delay, Consumer<Player> action) {
        UUID id = target.getUniqueId();
        session(target).tasks.add(Bukkit.getScheduler().runTaskLater(plugin, () -> {
            Player online = Bukkit.getPlayer(id);
            if (online != null) {
                action.accept(online);
            }
        }, delay));
    }

    private void repeat(Player target, long delay, long period, RepeatingAction action) {
        UUID id = target.getUniqueId();
        BukkitTask[] holder = new BukkitTask[1];
        holder[0] = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            Player online = Bukkit.getPlayer(id);
            if (online == null) {
                holder[0].cancel();
                return;
            }
            action.run(online, holder[0]);
        }, delay, period);
        session(target).tasks.add(holder[0]);
    }

    /** Changes the view angle without touching position or momentum. */
    private static void rotate(Player p, float yaw, float pitch) {
        p.setRotation(yaw, Math.max(-90f, Math.min(90f, pitch)));
    }

    private static Location safeNearby(Location origin, int radius) {
        World world = origin.getWorld();
        ThreadLocalRandom random = ThreadLocalRandom.current();
        int[] offsets = {0, 1, -1, 2, -2, 3, -3};
        for (int attempt = 0; attempt < 32; attempt++) {
            double angle = random.nextDouble(Math.PI * 2);
            int x = (int) Math.floor(origin.getX() + Math.cos(angle) * radius);
            int z = (int) Math.floor(origin.getZ() + Math.sin(angle) * radius);
            for (int dy : offsets) {
                int y = origin.getBlockY() + dy;
                if (y <= world.getMinHeight() || y + 1 >= world.getMaxHeight()) {
                    continue;
                }
                Block feet = world.getBlockAt(x, y, z);
                if (isClear(feet) && isClear(feet.getRelative(0, 1, 0)) && isFloor(feet.getRelative(0, -1, 0))) {
                    Location at = feet.getLocation().add(0.5, 0, 0.5);
                    at.setYaw(origin.getYaw());
                    at.setPitch(origin.getPitch());
                    if (world.getWorldBorder().isInside(at)) {
                        return at;
                    }
                }
            }
        }
        return null;
    }

    private static boolean isClear(Block block) {
        return block.isPassable() && !block.isLiquid() && block.getType() != Material.FIRE
                && block.getType() != Material.SOUL_FIRE && block.getType() != Material.SWEET_BERRY_BUSH
                && block.getType() != Material.POWDER_SNOW && block.getType() != Material.COBWEB;
    }

    private static boolean isFloor(Block block) {
        Material type = block.getType();
        return type.isSolid() && type != Material.MAGMA_BLOCK && type != Material.CACTUS
                && type != Material.CAMPFIRE && type != Material.SOUL_CAMPFIRE;
    }

    // --- Session state ---

    private Session session(Player p) {
        return sessions.computeIfAbsent(p.getUniqueId(), id -> new Session());
    }

    private void removeEntities(Session s, Predicate<Entity> filter) {
        Iterator<Entity> it = s.entities.iterator();
        while (it.hasNext()) {
            Entity e = it.next();
            if (!filter.test(e)) {
                continue;
            }
            if (e.isValid()) {
                if (e instanceof Chicken) {
                    e.getWorld().spawnParticle(Particle.POOF, e.getLocation().add(0, 0.3, 0), 4, 0.1, 0.1, 0.1, 0.02);
                }
                e.remove();
            }
            it.remove();
        }
    }

    /** Cancels every running troll on a player and puts them back to normal. */
    private void clear(UUID id) {
        Session s = sessions.remove(id);
        if (s == null) {
            return;
        }
        s.tasks.forEach(BukkitTask::cancel);
        removeEntities(s, e -> true);
        Player p = Bukkit.getPlayer(id);
        if (p == null) {
            return;
        }
        long now = System.currentTimeMillis();
        if (s.nauseaUntil > now) {
            p.removePotionEffect(PotionEffectType.NAUSEA);
        }
        if ((s.noFallUntil > now || s.frozenUntil > now) && !grounded(p)) {
            // Keeps a mid-air player safe, including after a relog.
            p.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, 600, 0, false, false, true));
        }
        p.setFallDistance(0f);
    }

    private static boolean grounded(Player p) {
        if (p.isFlying() || p.isInWater() || p.isClimbing() || p.isGliding() || p.isInsideVehicle()) {
            return true;
        }
        Location feet = p.getLocation();
        return feet.clone().subtract(0, 0.05, 0).getBlock().getType().isSolid();
    }

    // --- Events ---

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Session s = sessions.get(event.getPlayer().getUniqueId());
        if (s == null || s.frozenUntil <= System.currentTimeMillis() || !event.hasChangedPosition()) {
            return;
        }
        Location locked = event.getFrom().clone();
        locked.setYaw(event.getTo().getYaw());
        locked.setPitch(event.getTo().getPitch());
        event.setTo(locked);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFall(EntityDamageEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.FALL || !(event.getEntity() instanceof Player p)) {
            return;
        }
        Session s = sessions.get(p.getUniqueId());
        if (s != null && s.noFallUntil > System.currentTimeMillis()) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onTrollEntityDeath(EntityDeathEvent event) {
        if (event.getEntity().getPersistentDataContainer().has(trollKey, PersistentDataType.BYTE)) {
            event.getDrops().clear();
            event.setDroppedExp(0);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        clear(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        InventoryHolder holder = event.getInventory().getHolder();
        if (!(holder instanceof PickerHolder) && !(holder instanceof MenuHolder)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player viewer) || event.getClickedInventory() != event.getView().getTopInventory()) {
            return;
        }
        if (!viewer.hasPermission(PERMISSION)) {
            viewer.closeInventory();
            return;
        }
        int slot = event.getRawSlot();
        if (holder instanceof PickerHolder picker) {
            if (slot < picker.targets.size()) {
                Player target = Bukkit.getPlayer(picker.targets.get(slot));
                if (target == null) {
                    viewer.sendMessage(Component.text("That player is no longer online.", NamedTextColor.RED));
                    openPicker(viewer, picker.page);
                    return;
                }
                openMenu(viewer, target);
            } else if (slot == 45 && picker.page > 0) {
                openPicker(viewer, picker.page - 1);
            } else if (slot == 53 && event.getCurrentItem() != null && event.getCurrentItem().getType() == Material.ARROW) {
                openPicker(viewer, picker.page + 1);
            } else if (slot == 49) {
                viewer.closeInventory();
            }
            return;
        }
        MenuHolder menu = (MenuHolder) holder;
        if (slot == SLOT_BACK) {
            openPicker(viewer, 0);
            return;
        }
        Player target = Bukkit.getPlayer(menu.target);
        if (target == null) {
            viewer.sendMessage(Component.text("That player is no longer online.", NamedTextColor.RED));
            openPicker(viewer, 0);
            return;
        }
        if (slot == SLOT_STOP) {
            clear(target.getUniqueId());
            viewer.sendMessage(Component.text("Stopped all trolls on " + target.getName() + ".", NamedTextColor.GREEN));
            return;
        }
        List<Troll> list = new ArrayList<>(trolls.values());
        for (int i = 0; i < TROLL_SLOTS.length && i < list.size(); i++) {
            if (TROLL_SLOTS[i] == slot) {
                apply(viewer, target, list.get(i));
                return;
            }
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        InventoryHolder holder = event.getInventory().getHolder();
        if (holder instanceof PickerHolder || holder instanceof MenuHolder) {
            event.setCancelled(true);
        }
    }

    private void apply(CommandSender sender, Player target, Troll troll) {
        try {
            troll.action().accept(target);
            sender.sendMessage(Component.text(troll.name() + " applied to " + target.getName() + ".", NamedTextColor.GREEN));
            plugin.getLogger().info(sender.getName() + " used troll '" + troll.id() + "' on " + target.getName());
        } catch (RuntimeException e) {
            sender.sendMessage(Component.text(troll.name() + " failed: " + e.getMessage(), NamedTextColor.RED));
            plugin.getLogger().warning("Troll '" + troll.id() + "' failed on " + target.getName() + ": " + e);
        }
    }

    // --- GUIs ---

    private void openPicker(Player viewer, int page) {
        List<Player> online = new ArrayList<>(Bukkit.getOnlinePlayers());
        online.sort(Comparator.comparing(p -> p.getName().toLowerCase(Locale.ROOT)));
        int pages = Math.max(1, (online.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        int current = Math.max(0, Math.min(page, pages - 1));
        PickerHolder holder = new PickerHolder(current);
        Inventory inv = Bukkit.createInventory(holder, 54, Component.text("Troll: choose a player", NamedTextColor.DARK_PURPLE, TextDecoration.BOLD));
        holder.inventory = inv;
        int from = current * PAGE_SIZE;
        for (int i = 0; i < PAGE_SIZE && from + i < online.size(); i++) {
            Player target = online.get(from + i);
            holder.targets.add(target.getUniqueId());
            inv.setItem(i, head(target, List.of(Component.text("Click to troll", NamedTextColor.YELLOW).decoration(TextDecoration.ITALIC, false))));
        }
        if (current > 0) {
            inv.setItem(45, icon(Material.ARROW, Component.text("Previous page", NamedTextColor.YELLOW), List.of()));
        }
        inv.setItem(49, icon(Material.BARRIER, Component.text("Close", NamedTextColor.RED), List.of()));
        if (current < pages - 1) {
            inv.setItem(53, icon(Material.ARROW, Component.text("Next page", NamedTextColor.YELLOW), List.of()));
        }
        viewer.openInventory(inv);
    }

    private void openMenu(Player viewer, Player target) {
        MenuHolder holder = new MenuHolder(target.getUniqueId());
        Inventory inv = Bukkit.createInventory(holder, 36, Component.text("Troll: " + target.getName(), NamedTextColor.DARK_PURPLE, TextDecoration.BOLD));
        holder.inventory = inv;
        inv.setItem(SLOT_TARGET, head(target, List.of()));
        List<Troll> list = new ArrayList<>(trolls.values());
        for (int i = 0; i < TROLL_SLOTS.length && i < list.size(); i++) {
            Troll troll = list.get(i);
            inv.setItem(TROLL_SLOTS[i], icon(troll.icon(), Component.text(troll.name(), NamedTextColor.GOLD, TextDecoration.BOLD),
                    List.of(Component.text(troll.description(), NamedTextColor.GRAY), Component.empty(),
                            Component.text("Click to apply", NamedTextColor.YELLOW))));
        }
        inv.setItem(SLOT_BACK, icon(Material.ARROW, Component.text("Back", NamedTextColor.YELLOW), List.of()));
        inv.setItem(SLOT_STOP, icon(Material.MILK_BUCKET, Component.text("Stop all trolls", NamedTextColor.RED, TextDecoration.BOLD),
                List.of(Component.text("Cancels every running effect on this player", NamedTextColor.GRAY))));
        viewer.openInventory(inv);
    }

    private static ItemStack head(Player target, List<Component> lore) {
        ItemStack item = new ItemStack(Material.PLAYER_HEAD);
        if (item.getItemMeta() instanceof SkullMeta meta) {
            meta.setOwningPlayer(target);
            meta.displayName(Component.text(target.getName(), NamedTextColor.AQUA, TextDecoration.BOLD).decoration(TextDecoration.ITALIC, false));
            meta.lore(lore);
            item.setItemMeta(meta);
        }
        return item;
    }

    private static ItemStack icon(Material material, Component name, List<Component> lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(name.decoration(TextDecoration.ITALIC, false));
        meta.lore(lore.stream().map(line -> line.decoration(TextDecoration.ITALIC, false)).toList());
        item.setItemMeta(meta);
        return item;
    }

    // --- Command ---

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(PERMISSION)) {
            sender.sendMessage(Component.text("You do not have permission to use this command.", NamedTextColor.RED));
            return true;
        }
        if (args.length >= 2) {
            Player target = Bukkit.getPlayerExact(args[0]);
            if (target == null) {
                sender.sendMessage(Component.text("Player not found: " + args[0], NamedTextColor.RED));
                return true;
            }
            String id = args[1].toLowerCase(Locale.ROOT);
            if (id.equals("stop")) {
                clear(target.getUniqueId());
                sender.sendMessage(Component.text("Stopped all trolls on " + target.getName() + ".", NamedTextColor.GREEN));
                return true;
            }
            Troll troll = trolls.get(id);
            if (troll == null) {
                sender.sendMessage(Component.text("Unknown troll. Options: " + String.join(", ", trolls.keySet()) + ", stop", NamedTextColor.RED));
                return true;
            }
            apply(sender, target, troll);
            return true;
        }
        if (!(sender instanceof Player viewer)) {
            sender.sendMessage(Component.text("Usage: /troll <player> <" + String.join("|", trolls.keySet()) + "|stop>", NamedTextColor.YELLOW));
            return true;
        }
        if (args.length == 1) {
            Player target = Bukkit.getPlayerExact(args[0]);
            if (target == null) {
                sender.sendMessage(Component.text("Player not found: " + args[0], NamedTextColor.RED));
                return true;
            }
            openMenu(viewer, target);
            return true;
        }
        openPicker(viewer, 0);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission(PERMISSION)) {
            return List.of();
        }
        if (args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            return Bukkit.getOnlinePlayers().stream().map(Player::getName)
                    .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(prefix)).toList();
        }
        if (args.length == 2) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            List<String> options = new ArrayList<>(trolls.keySet());
            options.add("stop");
            return options.stream().filter(id -> id.startsWith(prefix)).toList();
        }
        return List.of();
    }
}
