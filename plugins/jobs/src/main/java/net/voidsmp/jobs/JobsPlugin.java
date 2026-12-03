package net.voidsmp.jobs;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Ageable;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFormEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.enchantment.EnchantItemEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityBreedEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.FurnaceExtractEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.event.world.WorldSaveEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

/** Jobs: players join up to a few jobs and earn money and job levels for everyday survival work. */
public final class JobsPlugin extends JavaPlugin implements Listener {

    enum Action { BREAK, KILL, FISH, BREED, ENCHANT, SMELT }

    record Job(String id, String name, Material icon, NamedTextColor color, String description, Map<Action, Map<String, Double>> pay) {}

    static final class Progress {
        int level = 1;
        double xp;
    }

    static final class PlayerData {
        String name;
        final Set<String> active = new LinkedHashSet<>();
        final Map<String, Progress> progress = new HashMap<>();

        Progress of(String job) {
            return progress.computeIfAbsent(job, k -> new Progress());
        }
    }

    static final class Menu implements InventoryHolder {
        final Map<Integer, String> jobs = new HashMap<>();
        final boolean payTable;
        Inventory inventory;

        Menu(boolean payTable) {
            this.payTable = payTable;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private static final DecimalFormat MONEY = new DecimalFormat("#,##0.00");
    private static final int[] JOB_SLOTS = {10, 12, 14, 16, 19, 21, 23, 25, 28, 30, 32, 34};

    private final Map<String, Job> jobs = new LinkedHashMap<>();
    private final Map<UUID, PlayerData> players = new HashMap<>();
    private final Set<Material> tracked = new HashSet<>();
    private final Set<String> disabledWorlds = new HashSet<>();
    private final Set<CreatureSpawnEvent.SpawnReason> blockedSpawnReasons = new HashSet<>();
    private final Object saveLock = new Object();
    private Economy economy;
    private PlacedBlocks placed;
    private File dataFile;
    private boolean dirty;
    private int maxJobs;
    private int levelCap;
    private double bonusPerLevel;
    private double xpPerDollar;
    private double xpBase;
    private double xpExponent;
    private long fishingMaxIdleSeconds;
    private long saveSequence;
    private long writtenSequence;

    // ------------------------------------------------------------------ lifecycle

    @Override
    public void onEnable() {
        RegisteredServiceProvider<Economy> provider = Bukkit.getServicesManager().getRegistration(Economy.class);
        if (provider == null) {
            getLogger().severe("No Vault economy found; jobs are disabled.");
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }
        economy = provider.getProvider();
        placed = new PlacedBlocks(new org.bukkit.NamespacedKey(this, "placed"));
        saveDefaultConfig();
        loadSettings();
        dataFile = new File(getDataFolder(), "players.yml");
        loadPlayers();
        Bukkit.getPluginManager().registerEvents(this, this);
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            placed.flush();
            savePlayers(true);
        }, 20L * 120, 20L * 120);
    }

    @Override
    public void onDisable() {
        if (placed != null) placed.flush();
        if (dataFile != null) savePlayers(false);
    }

    private void loadSettings() {
        reloadConfig();
        maxJobs = getConfig().getInt("max-jobs", 3);
        levelCap = getConfig().getInt("level-cap", 50);
        bonusPerLevel = getConfig().getDouble("pay-bonus-per-level", 0.02);
        xpPerDollar = getConfig().getDouble("xp-per-dollar", 10);
        xpBase = getConfig().getDouble("xp-base", 100);
        xpExponent = getConfig().getDouble("xp-exponent", 1.6);
        disabledWorlds.clear();
        disabledWorlds.addAll(getConfig().getStringList("disabled-worlds"));
        fishingMaxIdleSeconds = getConfig().getLong("fishing-max-idle-seconds", 300);
        blockedSpawnReasons.clear();
        for (String name : getConfig().getStringList("blocked-spawn-reasons")) {
            try {
                blockedSpawnReasons.add(CreatureSpawnEvent.SpawnReason.valueOf(name.trim().toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException ex) {
                getLogger().warning("Unknown spawn reason in blocked-spawn-reasons: " + name);
            }
        }
        jobs.clear();
        tracked.clear();
        ConfigurationSection section = getConfig().getConfigurationSection("jobs");
        if (section == null) return;
        for (String id : section.getKeys(false)) {
            ConfigurationSection j = section.getConfigurationSection(id);
            if (j == null) continue;
            Map<Action, Map<String, Double>> pay = new LinkedHashMap<>();
            for (Action action : Action.values()) {
                ConfigurationSection a = j.getConfigurationSection(action.name().toLowerCase(Locale.ROOT));
                if (a == null) continue;
                Map<String, Double> table = new LinkedHashMap<>();
                for (String k : a.getKeys(false)) {
                    String key = k.toUpperCase(Locale.ROOT);
                    table.put(key, a.getDouble(k));
                    if (action == Action.BREAK) {
                        Material m = Material.matchMaterial(key);
                        if (m == null) getLogger().warning("Unknown block " + k + " in job " + id);
                        else if (!(m.createBlockData() instanceof Ageable) || m == Material.SUGAR_CANE || m == Material.CACTUS || m == Material.BAMBOO) tracked.add(m);
                    }
                }
                pay.put(action, table);
            }
            Material icon = Material.matchMaterial(j.getString("icon", "PAPER"));
            NamedTextColor color = NamedTextColor.NAMES.valueOr(j.getString("color", "white").toLowerCase(Locale.ROOT), NamedTextColor.WHITE);
            jobs.put(id, new Job(id, j.getString("name", id), icon == null ? Material.PAPER : icon, color, j.getString("description", ""), pay));
        }
        // fluids make these, so they are tracked as soon as they form even if no job pays for them yet
        tracked.add(Material.COBBLESTONE);
        tracked.add(Material.STONE);
        tracked.add(Material.BASALT);
        tracked.add(Material.OBSIDIAN);
        getLogger().info("Loaded " + jobs.size() + " jobs");
    }

    private void loadPlayers() {
        players.clear();
        if (!dataFile.exists()) return;
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(dataFile);
        for (String key : yaml.getKeys(false)) {
            ConfigurationSection s = yaml.getConfigurationSection(key);
            if (s == null) continue;
            PlayerData d = new PlayerData();
            d.name = s.getString("name", key);
            d.active.addAll(s.getStringList("active"));
            ConfigurationSection p = s.getConfigurationSection("progress");
            if (p != null) for (String job : p.getKeys(false)) {
                Progress pr = d.of(job);
                pr.level = Math.max(1, p.getInt(job + ".level", 1));
                pr.xp = p.getDouble(job + ".xp", 0);
            }
            try {
                players.put(UUID.fromString(key), d);
            } catch (IllegalArgumentException ignored) {
                // not a player entry
            }
        }
    }

    private void savePlayers(boolean async) {
        if (!dirty && async) return;
        YamlConfiguration yaml = new YamlConfiguration();
        for (Map.Entry<UUID, PlayerData> e : players.entrySet()) {
            String k = e.getKey().toString();
            PlayerData d = e.getValue();
            yaml.set(k + ".name", d.name);
            yaml.set(k + ".active", new ArrayList<>(d.active));
            for (Map.Entry<String, Progress> p : d.progress.entrySet()) {
                yaml.set(k + ".progress." + p.getKey() + ".level", p.getValue().level);
                yaml.set(k + ".progress." + p.getKey() + ".xp", Math.round(p.getValue().xp * 100) / 100.0);
            }
        }
        String text = yaml.saveToString();
        dirty = false;
        long sequence = ++saveSequence;
        Runnable write = () -> writePlayers(text, sequence);
        if (async) Bukkit.getScheduler().runTaskAsynchronously(this, write);
        else write.run();
    }

    // Async and shutdown saves share one tmp file, so writes are serialized and an older snapshot never replaces a newer one.
    private void writePlayers(String text, long sequence) {
        synchronized (saveLock) {
            if (sequence < writtenSequence) return;
            try {
                File tmp = new File(dataFile.getParentFile(), "players.yml.tmp");
                Files.writeString(tmp.toPath(), text, StandardCharsets.UTF_8);
                Files.move(tmp.toPath(), dataFile.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                writtenSequence = sequence;
            } catch (IOException ex) {
                getLogger().warning("Could not save players.yml: " + ex.getMessage());
            }
        }
    }

    private PlayerData data(Player p) {
        PlayerData d = players.computeIfAbsent(p.getUniqueId(), k -> new PlayerData());
        d.name = p.getName();
        return d;
    }

    // ------------------------------------------------------------------ levels and pay

    double xpToNext(int level) {
        return Math.round(xpBase * Math.pow(level, xpExponent));
    }

    double multiplier(int level) {
        return 1 + bonusPerLevel * (level - 1);
    }

    private void reward(Player player, Action action, String key, double amount) {
        if (player.getGameMode() != GameMode.SURVIVAL && player.getGameMode() != GameMode.ADVENTURE) return;
        if (disabledWorlds.contains(player.getWorld().getKey().toString())) return;
        PlayerData d = players.get(player.getUniqueId());
        if (d == null || d.active.isEmpty()) return;
        for (String jobId : d.active) {
            Job job = jobs.get(jobId);
            if (job == null) continue;
            Map<String, Double> table = job.pay().get(action);
            if (table == null) continue;
            Double base = table.get(key);
            if (base == null && action == Action.FISH) base = table.get("OTHER");
            if (base == null || base <= 0) continue;
            Progress pr = d.of(jobId);
            double money = base * amount * multiplier(pr.level);
            economy.depositPlayer(player, money);
            dirty = true;
            String extra = "";
            if (pr.level < levelCap) {
                pr.xp += base * amount * xpPerDollar;
                while (pr.level < levelCap && pr.xp >= xpToNext(pr.level)) {
                    pr.xp -= xpToNext(pr.level);
                    pr.level++;
                    levelUp(player, job, pr.level);
                }
                if (pr.level >= levelCap) pr.xp = 0;
                else extra = " (" + Math.min(99, (int) (pr.xp * 100 / xpToNext(pr.level))) + "%)";
            }
            player.sendActionBar(Component.text("+$" + MONEY.format(money), NamedTextColor.GREEN)
                .append(Component.text("  " + job.name() + " Lv " + pr.level + extra, job.color())));
        }
    }

    private void levelUp(Player player, Job job, int level) {
        player.sendMessage(Component.text(job.name() + " level " + level + "! ", job.color()).decoration(TextDecoration.BOLD, true)
            .append(Component.text("You now earn " + Math.round((multiplier(level) - 1) * 100) + "% more as a " + job.name() + ".", NamedTextColor.GRAY).decoration(TextDecoration.BOLD, false)));
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.2f);
        if (level % 10 == 0 || level == levelCap) {
            Bukkit.broadcast(Component.text(player.getName() + " reached " + job.name() + " level " + level + "!", NamedTextColor.GOLD));
        }
    }

    // ------------------------------------------------------------------ work events

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Block b = event.getBlock();
        Material type = b.getType();
        boolean wasPlaced = tracked.contains(type) && placed.unmark(b);
        if (wasPlaced) return;
        if (b.getBlockData() instanceof Ageable age && !tracked.contains(type) && age.getAge() < age.getMaximumAge()) return;
        reward(event.getPlayer(), Action.BREAK, type.name(), 1);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (tracked.contains(event.getBlockPlaced().getType())) placed.mark(event.getBlockPlaced());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onForm(BlockFormEvent event) {
        if (tracked.contains(event.getNewState().getType())) placed.mark(event.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFall(EntityChangeBlockEvent event) {
        if (!(event.getEntity() instanceof FallingBlock)) return;
        if (event.getTo().isAir()) placed.unmark(event.getBlock());
        else if (tracked.contains(event.getTo())) placed.mark(event.getBlock());
    }

    private void movePistonBlocks(List<Block> blocks, BlockFace direction) {
        List<Block> moved = new ArrayList<>();
        for (Block b : blocks) if (placed.unmark(b)) moved.add(b);
        for (Block b : moved) placed.mark(b.getRelative(direction));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent event) {
        movePistonBlocks(event.getBlocks(), event.getDirection());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent event) {
        movePistonBlocks(event.getBlocks(), event.getDirection());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        for (Block b : event.blockList()) placed.unmark(b);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        for (Block b : event.blockList()) placed.unmark(b);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onKill(EntityDeathEvent event) {
        LivingEntity dead = event.getEntity();
        Player killer = dead.getKiller();
        if (killer == null || dead instanceof Player) return;
        if (dead.fromMobSpawner()) return;
        if (blockedSpawnReasons.contains(dead.getEntitySpawnReason())) return;
        reward(killer, Action.KILL, dead.getType().name(), 1);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFish(PlayerFishEvent event) {
        if (event.getState() != PlayerFishEvent.State.CAUGHT_FISH) return;
        Entity caught = event.getCaught();
        if (!(caught instanceof Item item)) return;
        // AFK fishing farms keep the rod cast without any player input
        if (event.getPlayer().getIdleDuration().toSeconds() > fishingMaxIdleSeconds) return;
        reward(event.getPlayer(), Action.FISH, item.getItemStack().getType().name(), 1);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreed(EntityBreedEvent event) {
        if (event.getBreeder() instanceof Player player) reward(player, Action.BREED, event.getEntity().getType().name(), 1);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEnchant(EnchantItemEvent event) {
        // the displayed level cost is only a requirement; the table consumes button + 1 levels
        reward(event.getEnchanter(), Action.ENCHANT, "LEVEL", event.whichButton() + 1);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onSmelt(FurnaceExtractEvent event) {
        if (event.getItemAmount() > 0) reward(event.getPlayer(), Action.SMELT, event.getItemType().name(), event.getItemAmount());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onUnload(ChunkUnloadEvent event) {
        placed.unload(event.getChunk());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorldSave(WorldSaveEvent event) {
        placed.flush();
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        PlayerData d = players.get(event.getPlayer().getUniqueId());
        if (d != null) d.name = event.getPlayer().getName();
    }

    // ------------------------------------------------------------------ menus

    private static Component plain(String text, NamedTextColor color) {
        return Component.text(text, color).decoration(TextDecoration.ITALIC, false);
    }

    private static String money(double v) {
        return "$" + MONEY.format(v);
    }

    private static String pretty(String key) {
        String s = key.toLowerCase(Locale.ROOT).replace('_', ' ');
        StringBuilder out = new StringBuilder();
        for (String w : s.split(" ")) if (!w.isEmpty()) out.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1)).append(' ');
        return out.toString().trim();
    }

    private static String verb(Action a) {
        return switch (a) {
            case BREAK -> "Break";
            case KILL -> "Kill";
            case FISH -> "Catch";
            case BREED -> "Breed";
            case ENCHANT -> "Enchant";
            case SMELT -> "Smelt";
        };
    }

    void openMenu(Player player) {
        PlayerData d = data(player);
        Menu menu = new Menu(false);
        menu.inventory = Bukkit.createInventory(menu, 45, Component.text("Jobs (" + d.active.size() + "/" + maxJobs + ")"));
        ItemStack filler = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        ItemMeta fm = filler.getItemMeta();
        fm.displayName(Component.text(" "));
        filler.setItemMeta(fm);
        for (int i = 0; i < 45; i++) menu.inventory.setItem(i, filler);
        int i = 0;
        for (Job job : jobs.values()) {
            if (i >= JOB_SLOTS.length) break;
            Progress pr = d.progress.getOrDefault(job.id(), new Progress());
            boolean joined = d.active.contains(job.id());
            ItemStack stack = new ItemStack(job.icon());
            ItemMeta meta = stack.getItemMeta();
            meta.displayName(plain(job.name(), job.color()).decoration(TextDecoration.BOLD, true));
            List<Component> lore = new ArrayList<>();
            lore.add(plain(job.description(), NamedTextColor.GRAY));
            lore.add(Component.empty());
            lore.add(plain("Level " + pr.level + "/" + levelCap + (pr.level < levelCap ? "  " + (int) (pr.xp * 100 / xpToNext(pr.level)) + "% to next" : ""), NamedTextColor.YELLOW));
            lore.add(plain("Pay bonus: +" + Math.round((multiplier(pr.level) - 1) * 100) + "%", NamedTextColor.YELLOW));
            lore.add(Component.empty());
            lore.add(plain(joined ? "You have this job" : "You do not have this job", joined ? NamedTextColor.GREEN : NamedTextColor.RED));
            lore.add(plain(joined ? "Left-click to leave (your level is kept)" : "Left-click to join", NamedTextColor.DARK_GRAY));
            lore.add(plain("Right-click to see what it pays", NamedTextColor.DARK_GRAY));
            meta.lore(lore);
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
            if (joined) meta.setEnchantmentGlintOverride(true);
            stack.setItemMeta(meta);
            menu.inventory.setItem(JOB_SLOTS[i], stack);
            menu.jobs.put(JOB_SLOTS[i], job.id());
            i++;
        }
        player.openInventory(menu.inventory);
    }

    void openPayTable(Player player, Job job) {
        PlayerData d = data(player);
        Progress pr = d.progress.getOrDefault(job.id(), new Progress());
        Menu menu = new Menu(true);
        menu.inventory = Bukkit.createInventory(menu, 54, Component.text(job.name() + " pay (Lv " + pr.level + ")"));
        int slot = 0;
        for (Map.Entry<Action, Map<String, Double>> a : job.pay().entrySet()) {
            for (Map.Entry<String, Double> e : a.getValue().entrySet()) {
                if (slot >= 45) break;
                Material icon = iconFor(a.getKey(), e.getKey());
                ItemStack stack = new ItemStack(icon);
                ItemMeta meta = stack.getItemMeta();
                String what = switch (a.getKey()) {
                    case FISH -> e.getKey().equals("OTHER") ? "Catch treasure or junk" : "Catch " + pretty(e.getKey());
                    case ENCHANT -> "Each enchanting level spent";
                    case SMELT -> "Smelt " + pretty(e.getKey()) + " (each)";
                    default -> verb(a.getKey()) + " " + pretty(e.getKey());
                };
                meta.displayName(plain(what, NamedTextColor.WHITE));
                meta.lore(List.of(plain(money(e.getValue() * multiplier(pr.level)), NamedTextColor.GREEN)));
                meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
                stack.setItemMeta(meta);
                menu.inventory.setItem(slot++, stack);
            }
        }
        ItemStack back = new ItemStack(Material.ARROW);
        ItemMeta bm = back.getItemMeta();
        bm.displayName(plain("Back", NamedTextColor.WHITE));
        back.setItemMeta(bm);
        menu.inventory.setItem(49, back);
        player.openInventory(menu.inventory);
    }

    private static Material iconFor(Action action, String key) {
        Material m = switch (action) {
            case KILL, BREED -> Material.matchMaterial(key + "_SPAWN_EGG");
            case ENCHANT -> Material.EXPERIENCE_BOTTLE;
            case FISH -> key.equals("OTHER") ? Material.NAME_TAG : Material.matchMaterial(key);
            case BREAK -> switch (key) {
                case "WHEAT" -> Material.WHEAT;
                case "CARROTS" -> Material.CARROT;
                case "POTATOES" -> Material.POTATO;
                case "BEETROOTS" -> Material.BEETROOT;
                case "COCOA" -> Material.COCOA_BEANS;
                default -> Material.matchMaterial(key);
            };
            default -> Material.matchMaterial(key);
        };
        if (m == null || !m.isItem() || m.isAir()) {
            if (action == Action.KILL) return Material.BONE;
            return Material.PAPER;
        }
        return m;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder(false) instanceof Menu menu)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player) || event.getClickedInventory() != menu.inventory) return;
        if (menu.payTable) {
            if (event.getRawSlot() == 49) Bukkit.getScheduler().runTask(this, () -> openMenu(player));
            return;
        }
        String jobId = menu.jobs.get(event.getRawSlot());
        if (jobId == null) return;
        Job job = jobs.get(jobId);
        if (event.isRightClick()) {
            Bukkit.getScheduler().runTask(this, () -> openPayTable(player, job));
            return;
        }
        if (!event.isLeftClick()) return;
        Bukkit.getScheduler().runTask(this, () -> {
            toggle(player, job);
            openMenu(player);
        });
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder(false) instanceof Menu) event.setCancelled(true);
    }

    private void toggle(Player player, Job job) {
        PlayerData d = data(player);
        if (d.active.remove(job.id())) {
            dirty = true;
            player.sendMessage(Component.text("You left the " + job.name() + " job. Your level is kept if you come back.", NamedTextColor.YELLOW));
            return;
        }
        join(player, d, job);
    }

    private void join(Player player, PlayerData d, Job job) {
        if (d.active.contains(job.id())) {
            player.sendMessage(Component.text("You already have the " + job.name() + " job.", NamedTextColor.YELLOW));
            return;
        }
        if (d.active.size() >= maxJobs) {
            player.sendMessage(Component.text("You can have " + maxJobs + " jobs at a time. Leave one first with /jobs leave <job>.", NamedTextColor.RED));
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.7f, 1f);
            return;
        }
        d.active.add(job.id());
        d.of(job.id());
        dirty = true;
        player.sendMessage(Component.text("You are now a " + job.name() + "! ", job.color())
            .append(Component.text(job.description(), NamedTextColor.GRAY)));
        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.7f, 1.2f);
    }

    // ------------------------------------------------------------------ commands

    private Job findJob(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        for (Job j : jobs.values()) if (j.id().equals(n) || j.name().equalsIgnoreCase(name)) return j;
        return null;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String sub = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "";
        switch (sub) {
            case "reload" -> {
                if (!sender.hasPermission("oasisjobs.admin")) {
                    sender.sendMessage(Component.text("You do not have permission to do that.", NamedTextColor.RED));
                    return true;
                }
                loadSettings();
                sender.sendMessage(Component.text("Jobs reloaded: " + jobs.size() + " jobs.", NamedTextColor.GREEN));
                return true;
            }
            case "top" -> {
                Job job = args.length > 1 ? findJob(args[1]) : null;
                if (job == null) {
                    sender.sendMessage(Component.text("Usage: /jobs top <job>. Jobs: " + String.join(", ", jobNames()), NamedTextColor.RED));
                    return true;
                }
                List<PlayerData> list = new ArrayList<>(players.values());
                list.removeIf(p -> !p.progress.containsKey(job.id()));
                list.sort(Comparator.<PlayerData>comparingInt(p -> p.progress.get(job.id()).level).thenComparingDouble(p -> p.progress.get(job.id()).xp).reversed());
                sender.sendMessage(Component.text("Top " + job.name() + "s", job.color()).decoration(TextDecoration.BOLD, true));
                if (list.isEmpty()) sender.sendMessage(Component.text("Nobody has worked as a " + job.name() + " yet.", NamedTextColor.GRAY));
                for (int i = 0; i < Math.min(10, list.size()); i++) {
                    PlayerData p = list.get(i);
                    sender.sendMessage(Component.text((i + 1) + ". " + p.name + "  ", NamedTextColor.WHITE)
                        .append(Component.text("Lv " + p.progress.get(job.id()).level, NamedTextColor.YELLOW)));
                }
                return true;
            }
            case "stats" -> {
                OfflinePlayer target = args.length > 1 ? Bukkit.getOfflinePlayerIfCached(args[1]) : sender instanceof Player p ? p : null;
                PlayerData d = target == null ? null : players.get(target.getUniqueId());
                if (d == null) {
                    sender.sendMessage(Component.text(target == null ? "Usage: /jobs stats <player>" : "That player has no jobs yet.", NamedTextColor.RED));
                    return true;
                }
                sender.sendMessage(Component.text(d.name + "'s jobs", NamedTextColor.GOLD).decoration(TextDecoration.BOLD, true));
                for (Job job : jobs.values()) {
                    Progress pr = d.progress.get(job.id());
                    if (pr == null) continue;
                    sender.sendMessage(Component.text((d.active.contains(job.id()) ? "* " : "  ") + job.name() + "  ", job.color())
                        .append(Component.text("Lv " + pr.level + (pr.level < levelCap ? " (" + (int) (pr.xp * 100 / xpToNext(pr.level)) + "%)" : " (max)"), NamedTextColor.YELLOW)));
                }
                return true;
            }
            default -> { }
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Usage: /jobs top <job> | stats <player> | reload");
            return true;
        }
        switch (sub) {
            case "" , "browse", "menu" -> openMenu(player);
            case "join", "leave", "info" -> {
                Job job = args.length > 1 ? findJob(args[1]) : null;
                if (job == null) {
                    player.sendMessage(Component.text("Usage: /jobs " + sub + " <job>. Jobs: " + String.join(", ", jobNames()), NamedTextColor.RED));
                    return true;
                }
                PlayerData d = data(player);
                if (sub.equals("join")) join(player, d, job);
                else if (sub.equals("info")) openPayTable(player, job);
                else if (d.active.contains(job.id())) toggle(player, job);
                else player.sendMessage(Component.text("You do not have the " + job.name() + " job.", NamedTextColor.YELLOW));
            }
            default -> player.sendMessage(Component.text("Usage: /jobs [join|leave|info <job>] [top <job>] [stats [player]]", NamedTextColor.RED));
        }
        return true;
    }

    private List<String> jobNames() {
        return jobs.values().stream().map(j -> j.id()).toList();
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            out.addAll(List.of("join", "leave", "info", "top", "stats"));
            if (sender.hasPermission("oasisjobs.admin")) out.add("reload");
        } else if (args.length == 2 && List.of("join", "leave", "info", "top").contains(args[0].toLowerCase(Locale.ROOT))) {
            out.addAll(jobNames());
        } else if (args.length == 2 && args[0].equalsIgnoreCase("stats")) {
            for (Player p : Bukkit.getOnlinePlayers()) out.add(p.getName());
        }
        String last = args[args.length - 1].toLowerCase(Locale.ROOT);
        out.removeIf(s -> !s.toLowerCase(Locale.ROOT).startsWith(last));
        return out;
    }
}
