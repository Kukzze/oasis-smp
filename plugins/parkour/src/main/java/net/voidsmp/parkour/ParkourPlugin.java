package net.voidsmp.parkour;

import java.io.File;
import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.title.Title;
import net.voidsmp.parkour.CourseGenerator.Platform;
import org.bukkit.Bukkit;
import org.bukkit.Difficulty;
import org.bukkit.GameMode;
import org.bukkit.GameRules;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.block.Biome;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityToggleGlideEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerToggleFlightEvent;
import org.bukkit.generator.BiomeProvider;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.generator.WorldInfo;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;

/** Endless parkour in its own void world, with one private lane per player. */
public final class ParkourPlugin extends JavaPlugin implements Listener, CommandExecutor {

    private static final String DEFAULT_WORLD = "parkour";
    private static final int BUILD_AHEAD = 8;
    private static final int FALL_DISTANCE = 10;
    /** Courses wander up to MAX_LATERAL blocks either side of their lane, so closer lanes could overlap. */
    private static final int MIN_LANE_SPACING = 64;
    private static final MiniMessage MINI = MiniMessage.miniMessage();

    private enum Theme {
        MEADOW("Meadow", NamedTextColor.GREEN, Material.GRASS_BLOCK, Material.MOSS_BLOCK, Material.OAK_PLANKS),
        DESERT("Desert", NamedTextColor.YELLOW, Material.SANDSTONE, Material.RED_SANDSTONE, Material.SMOOTH_SANDSTONE),
        FROST("Frost", NamedTextColor.AQUA, Material.SNOW_BLOCK, Material.LIGHT_BLUE_CONCRETE, Material.CYAN_TERRACOTTA),
        OCEAN("Ocean", NamedTextColor.DARK_AQUA, Material.PRISMARINE, Material.DARK_PRISMARINE, Material.PRISMARINE_BRICKS),
        NETHER("Nether", NamedTextColor.RED, Material.CRIMSON_NYLIUM, Material.BLACKSTONE, Material.NETHER_BRICKS),
        END("The End", NamedTextColor.LIGHT_PURPLE, Material.END_STONE, Material.PURPUR_BLOCK, Material.END_STONE_BRICKS),
        RAINBOW("Rainbow", NamedTextColor.GOLD, Material.RED_CONCRETE, Material.YELLOW_CONCRETE, Material.LIME_CONCRETE,
                Material.BLUE_CONCRETE, Material.PURPLE_CONCRETE);

        private final String label;
        private final NamedTextColor color;
        private final Material[] blocks;

        Theme(String label, NamedTextColor color, Material... blocks) {
            this.label = label;
            this.color = color;
            this.blocks = blocks;
        }

        static Theme at(int index) {
            return values()[(index / CourseGenerator.CHECKPOINT_EVERY) % values().length];
        }
    }

    private static final class Run {
        private final long seed;
        private final int laneZ;
        private final CourseGenerator generator;
        private final Scoreboard previousBoard;
        private final List<Platform> platforms = new ArrayList<>();
        private final BossBar bar = BossBar.bossBar(Component.empty(), 0f, BossBar.Color.GREEN, BossBar.Overlay.NOTCHED_20);
        private Platform checkpoint;
        private int score;

        private Run(long seed, int laneZ, Scoreboard previousBoard) {
            this.seed = seed;
            this.laneZ = laneZ;
            this.generator = new CourseGenerator(seed, laneZ);
            this.previousBoard = previousBoard;
        }

        private Platform current() {
            return platforms.stream().filter(p -> p.index() == score).findFirst().orElse(checkpoint);
        }

        private Platform target() {
            return platforms.stream().filter(p -> p.index() == score + 1).findFirst().orElse(null);
        }
    }

    /** Where a player joined from. The location or game mode is null when the stored value could not be read. */
    private record ReturnPoint(String worldName, Location location, GameMode mode, boolean allowFlight) {
        private static final ReturnPoint NONE = new ReturnPoint(null, null, null, false);
    }

    private record Reward(Material item, int amount) { }

    private final Map<UUID, Run> runs = new HashMap<>();
    private final Random random = new Random();
    private NavigableMap<Integer, Reward> rewards;
    private Set<String> allowedCommands;
    private int laneSpacing;
    private NamespacedKey returnKey;
    private File dataFile;
    private YamlConfiguration data;
    private World world;
    private Scoreboard board;
    private Objective objective;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        loadSettings();
        returnKey = new NamespacedKey(this, "return_location");
        dataFile = new File(getDataFolder(), "data.yml");
        data = YamlConfiguration.loadConfiguration(dataFile);

        String worldName = getConfig().getString("world");
        world = Objects.requireNonNull(new WorldCreator(worldName == null || worldName.isBlank() ? DEFAULT_WORLD : worldName)
                .generator(new VoidGenerator()).generateStructures(false).createWorld(), "parkour world");
        world.setDifficulty(Difficulty.PEACEFUL);
        world.setGameRule(GameRules.ADVANCE_TIME, false);
        world.setGameRule(GameRules.ADVANCE_WEATHER, false);
        world.setGameRule(GameRules.SPAWN_MOBS, false);
        world.setGameRule(GameRules.FALL_DAMAGE, false);
        world.setGameRule(GameRules.PVP, false);
        world.setGameRule(GameRules.KEEP_INVENTORY, true);
        world.setGameRule(GameRules.SHOW_ADVANCEMENT_MESSAGES, false);
        world.setStorm(false);
        world.setTime(6000L);
        clearAbandonedCourses();

        board = Bukkit.getScoreboardManager().getNewScoreboard();
        objective = board.registerNewObjective("parkour", Criteria.DUMMY, message("sidebar-title", NamedTextColor.GOLD));
        objective.setDisplaySlot(DisplaySlot.SIDEBAR);
        for (String id : section("best")) {
            objective.getScore(data.getString("name." + id, id)).setScore(data.getInt("best." + id));
        }

        getServer().getPluginManager().registerEvents(this, this);
        Objects.requireNonNull(getCommand("parkour")).setExecutor(this);
        Bukkit.getScheduler().runTaskTimer(this, this::tick, 20L, 10L);
    }

    @Override
    public void onDisable() {
        for (UUID id : new ArrayList<>(runs.keySet())) {
            Player player = Bukkit.getPlayer(id);
            if (player != null) {
                leave(player);
            }
        }
        save();
    }

    private void loadSettings() {
        FileConfiguration config = getConfig();
        laneSpacing = config.getInt("lane-spacing");
        if (laneSpacing < MIN_LANE_SPACING) {
            getLogger().warning("lane-spacing " + laneSpacing + " is too small, using " + MIN_LANE_SPACING);
            laneSpacing = MIN_LANE_SPACING;
        }
        allowedCommands = config.getStringList("allowed-commands").stream()
                .map(name -> name.toLowerCase(Locale.ROOT).replaceFirst("^/", ""))
                .collect(Collectors.toSet());

        rewards = new TreeMap<>();
        ConfigurationSection section = config.getConfigurationSection("rewards");
        for (String key : section == null ? Set.<String>of() : section.getKeys(false)) {
            int every = parseInt(key);
            Material item = Material.matchMaterial(section.getString(key + ".item", ""));
            if (every <= 0 || every % CourseGenerator.CHECKPOINT_EVERY != 0 || item == null || !item.isItem()) {
                getLogger().warning("Ignoring reward '" + key + "': the threshold must be a multiple of "
                        + CourseGenerator.CHECKPOINT_EVERY + " and the item must be a valid item");
                continue;
            }
            rewards.put(every, new Reward(item, Math.max(1, section.getInt(key + ".amount", 1))));
        }
    }

    private static int parseInt(String value) {
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    // ------------------------------------------------------------------ messages

    private String raw(String key) {
        return Objects.requireNonNullElse(getConfig().getString("messages." + key), "");
    }

    private Component message(String key, TextColor color, TagResolver... placeholders) {
        return MINI.deserialize(raw(key), placeholders).colorIfAbsent(color);
    }

    private void send(CommandSender to, String key, TextColor color, TagResolver... placeholders) {
        if (!raw(key).isEmpty()) {
            to.sendMessage(message(key, color, placeholders));
        }
    }

    private String themeName(Theme theme) {
        return Objects.requireNonNullElse(getConfig().getString("messages.themes." + theme.name().toLowerCase(Locale.ROOT)),
                theme.label);
    }

    private static String itemName(Material item) {
        return item.name().toLowerCase(Locale.ROOT).replace('_', ' ');
    }

    // ------------------------------------------------------------------ command

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String action = args.length == 0 ? "join" : args[0].toLowerCase(Locale.ROOT);
        if (action.equals("top")) {
            showTop(sender);
            return true;
        }
        if (!(sender instanceof Player player)) {
            send(sender, "only-players", NamedTextColor.RED);
            return true;
        }
        switch (action) {
            case "join" -> join(player);
            case "leave" -> {
                if (runs.containsKey(player.getUniqueId())) {
                    leave(player);
                } else {
                    send(player, "not-in-run", NamedTextColor.RED);
                }
            }
            case "restart" -> {
                if (runs.containsKey(player.getUniqueId())) {
                    clear(runs.remove(player.getUniqueId()), player);
                    start(player);
                } else {
                    join(player);
                }
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    private void showTop(CommandSender sender) {
        send(sender, "top-header", NamedTextColor.GOLD);
        List<String> ids = new ArrayList<>(section("best"));
        ids.sort(Comparator.comparingInt((String id) -> data.getInt("best." + id)).reversed());
        int rank = 1;
        for (String id : ids.subList(0, Math.min(10, ids.size()))) {
            send(sender, "top-entry", NamedTextColor.YELLOW,
                    Placeholder.unparsed("rank", String.valueOf(rank++)),
                    Placeholder.unparsed("name", data.getString("name." + id, id)),
                    Placeholder.unparsed("jumps", String.valueOf(data.getInt("best." + id))));
        }
    }

    // ------------------------------------------------------------------ joining and leaving

    private void join(Player player) {
        if (runs.containsKey(player.getUniqueId())) {
            send(player, "already-running", NamedTextColor.RED);
            return;
        }
        // A player stranded in the parkour world keeps the return point they already have.
        if (!inWorld(player) || !hasReturn(player)) {
            Location from = player.getLocation();
            player.getPersistentDataContainer().set(returnKey, PersistentDataType.STRING, String.join(";",
                    from.getWorld().getName(), String.valueOf(from.getX()), String.valueOf(from.getY()), String.valueOf(from.getZ()),
                    String.valueOf(from.getYaw()), String.valueOf(from.getPitch()), player.getGameMode().name(),
                    String.valueOf(player.getAllowFlight())));
        }
        start(player);
    }

    private void start(Player player) {
        UUID id = player.getUniqueId();
        Scoreboard current = player.getScoreboard();
        Run run = new Run(random.nextLong(), laneOf(id) * laneSpacing,
                current == board ? Bukkit.getScoreboardManager().getMainScoreboard() : current);
        Platform first = run.generator.first();
        run.platforms.add(first);
        run.checkpoint = first;
        place(first);
        buildAhead(run);
        if (!player.teleport(top(first))) {
            run.platforms.forEach(this::remove);
            exit(player);
            return;
        }
        runs.put(id, run);
        remember(id, run);

        player.setGameMode(GameMode.ADVENTURE);
        player.setFlying(false);
        player.setAllowFlight(false);
        player.setGliding(false);
        player.setFireTicks(0);
        player.getActivePotionEffects().stream().map(PotionEffect::getType).forEach(player::removePotionEffect);
        player.setScoreboard(board);
        player.showBossBar(run.bar);
        updateBar(player, run);
        player.showTitle(Title.title(message("join-title", NamedTextColor.GOLD),
                message("join-subtitle", NamedTextColor.GRAY)));
    }

    private void leave(Player player) {
        Run run = runs.remove(player.getUniqueId());
        if (run != null) {
            clear(run, player);
        }
        exit(player);
    }

    /** Hands back what a run took away and sends the player out of the parkour world if they are still in it. */
    private void exit(Player player) {
        Location target = restore(player);
        if (inWorld(player)) {
            player.teleport(target);
        }
        deliverPending(player);
    }

    /** Restores the game mode and flight the player had before joining and returns the place they came from. */
    private Location restore(Player player) {
        String stored = player.getPersistentDataContainer().get(returnKey, PersistentDataType.STRING);
        player.getPersistentDataContainer().remove(returnKey);
        ReturnPoint point = parse(stored);
        if (stored != null && point.location() == null) {
            getLogger().warning("Could not read the parkour return point of " + player.getName() + ", using the fallback location");
        }
        applyMode(player, point);
        return point.location() != null ? point.location() : fallback(point.worldName());
    }

    private void applyMode(Player player, ReturnPoint point) {
        GameMode mode = point.mode() != null ? point.mode() : getServer().getDefaultGameMode();
        player.setGameMode(mode);
        if (mode == GameMode.SURVIVAL || mode == GameMode.ADVENTURE) {
            player.setAllowFlight(point.allowFlight());
        }
    }

    private ReturnPoint parse(String stored) {
        if (stored == null) {
            return ReturnPoint.NONE;
        }
        String[] part = stored.split(";", -1);
        return new ReturnPoint(part[0], readLocation(part), part.length > 6 ? readMode(part[6]) : null,
                part.length > 7 && Boolean.parseBoolean(part[7]));
    }

    private static GameMode readMode(String name) {
        try {
            return GameMode.valueOf(name);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private Location readLocation(String[] part) {
        World origin = Bukkit.getWorld(part[0]);
        if (origin == null || origin.equals(world) || part.length < 6) {
            return null;
        }
        try {
            Location location = new Location(origin, Double.parseDouble(part[1]), Double.parseDouble(part[2]),
                    Double.parseDouble(part[3]), Float.parseFloat(part[4]), Float.parseFloat(part[5]));
            location.checkFinite();
            return location;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** The configured fallback location, otherwise the spawn of the world the player came from. */
    private Location fallback(String previousWorld) {
        ConfigurationSection section = getConfig().getConfigurationSection("fallback-location");
        World configured = section == null ? null : Bukkit.getWorld(section.getString("world", ""));
        if (configured != null && !configured.equals(world)) {
            return new Location(configured, section.getDouble("x"), section.getDouble("y"), section.getDouble("z"),
                    (float) section.getDouble("yaw"), (float) section.getDouble("pitch"));
        }
        World previous = previousWorld == null ? null : Bukkit.getWorld(previousWorld);
        if (previous == null || previous.equals(world)) {
            previous = Bukkit.getWorlds().getFirst();
        }
        return previous.getSpawnLocation();
    }

    private boolean hasReturn(Player player) {
        return player.getPersistentDataContainer().has(returnKey);
    }

    private void clear(Run run, Player player) {
        run.platforms.forEach(this::remove);
        player.hideBossBar(run.bar);
        if (player.getScoreboard() == board) {
            player.setScoreboard(run.previousBoard);
        }
        data.set("active." + player.getUniqueId(), null);
        save();
    }

    // ------------------------------------------------------------------ course

    private void buildAhead(Run run) {
        Platform last = run.platforms.getLast();
        while (last.index() < run.score + BUILD_AHEAD) {
            last = run.generator.next(last);
            run.platforms.add(last);
            place(last);
        }
    }

    private void place(Platform platform) {
        Material[] blocks = Theme.at(platform.index()).blocks;
        Material block = blocks[ThreadLocalRandom.current().nextInt(blocks.length)];
        for (int dx = -platform.half(); dx <= platform.half(); dx++) {
            for (int dz = -platform.half(); dz <= platform.half(); dz++) {
                Material type = platform.checkpoint() ? (dx == 0 && dz == 0 ? Material.SEA_LANTERN : Material.GOLD_BLOCK) : block;
                world.getBlockAt(platform.x() + dx, platform.y(), platform.z() + dz).setType(type, false);
            }
        }
    }

    private void remove(Platform platform) {
        for (int dx = -platform.half(); dx <= platform.half(); dx++) {
            for (int dz = -platform.half(); dz <= platform.half(); dz++) {
                world.getBlockAt(platform.x() + dx, platform.y(), platform.z() + dz).setType(Material.AIR, false);
            }
        }
    }

    /** Records enough to rebuild a run's platforms, so a crash cannot leave them floating in the lane. */
    private void remember(UUID id, Run run) {
        String path = "active." + id;
        data.set(path + ".seed", run.seed);
        data.set(path + ".lane", run.laneZ);
        data.set(path + ".checkpoint", run.checkpoint.index());
        save();
    }

    /**
     * Removes platforms left behind by runs that never ended cleanly. Courses are deterministic per seed, and a run
     * never builds further than one checkpoint interval plus the look-ahead past its last saved checkpoint.
     */
    private void clearAbandonedCourses() {
        List<String> abandoned = section("active");
        for (String id : abandoned) {
            String path = "active." + id;
            CourseGenerator generator = new CourseGenerator(data.getLong(path + ".seed"), data.getInt(path + ".lane"));
            int from = data.getInt(path + ".checkpoint");
            int to = from + CourseGenerator.CHECKPOINT_EVERY + BUILD_AHEAD;
            for (Platform platform = generator.first(); platform.index() <= to; platform = generator.next(platform)) {
                if (platform.index() >= from) {
                    remove(platform);
                }
            }
            data.set(path, null);
        }
        if (!abandoned.isEmpty()) {
            getLogger().info("Removed " + abandoned.size() + " abandoned parkour course(s)");
            save();
        }
    }

    private Location top(Platform platform) {
        return new Location(world, platform.x() + 0.5, platform.y() + 1.0, platform.z() + 0.5, -90f, 0f);
    }

    private void tick() {
        for (Map.Entry<UUID, Run> entry : runs.entrySet()) {
            Player player = Bukkit.getPlayer(entry.getKey());
            if (player == null || !inWorld(player)) {
                continue;
            }
            Run run = entry.getValue();
            if (player.isFlying() || player.getAllowFlight()) {
                player.setFlying(false);
                player.setAllowFlight(false);
            }
            // Move events stop once a player stands still, so a landing is also picked up here.
            progress(player, run, player.getLocation());
            Platform target = run.target();
            if (target != null) {
                player.spawnParticle(Particle.END_ROD, top(target).add(0, 0.4, 0), 6, 0.25, 0.3, 0.25, 0.0);
            }
        }
    }

    // ------------------------------------------------------------------ progress

    @EventHandler
    public void onMove(PlayerMoveEvent event) {
        Run run = runs.get(event.getPlayer().getUniqueId());
        if (run != null && event.getTo().getWorld().equals(world)) {
            progress(event.getPlayer(), run, event.getTo());
        }
    }

    /** The ground flag comes from the client, so the block under the player is checked on the server as well. */
    @SuppressWarnings("deprecation")
    private void progress(Player player, Run run, Location at) {
        if (at.getY() < run.current().y() - FALL_DISTANCE) {
            fall(player, run);
            return;
        }
        // Only a landing counts, so hovering or flying over a platform earns nothing.
        if (!player.isOnGround() || player.isFlying() || !at.clone().subtract(0, 0.1, 0).getBlock().getType().isSolid()) {
            return;
        }
        for (Platform platform : run.platforms) {
            if (platform.index() > run.score && standsOn(at, platform)) {
                reach(player, run, platform);
                return;
            }
        }
    }

    private static boolean standsOn(Location at, Platform platform) {
        double reach = platform.half() + 0.8;
        return Math.abs(at.getX() - (platform.x() + 0.5)) <= reach && Math.abs(at.getZ() - (platform.z() + 0.5)) <= reach
                && at.getY() >= platform.y() + 1.0 && at.getY() <= platform.y() + 1.6;
    }

    private void reach(Player player, Run run, Platform platform) {
        run.score = platform.index();
        buildAhead(run);
        recordBest(player, run.score);
        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f,
                0.7f + (run.score % CourseGenerator.CHECKPOINT_EVERY) * 0.05f);
        if (platform.checkpoint()) {
            checkpoint(player, run, platform);
        }
        updateBar(player, run);
    }

    private void checkpoint(Player player, Run run, Platform platform) {
        run.platforms.removeIf(old -> {
            boolean expired = old.index() < platform.index();
            if (expired) {
                remove(old);
            }
            return expired;
        });
        run.checkpoint = platform;
        Theme theme = Theme.at(platform.index());
        player.showTitle(Title.title(
                message("checkpoint-title", NamedTextColor.GOLD, Placeholder.unparsed("index", String.valueOf(platform.index()))),
                message("checkpoint-subtitle", theme.color, Placeholder.unparsed("theme", themeName(theme))),
                Title.Times.times(Duration.ofMillis(150), Duration.ofSeconds(2), Duration.ofMillis(400))));
        player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.7f, 1.2f);
        reward(player, platform.index());
        remember(player.getUniqueId(), run);
    }

    /** Pays out once per checkpoint per player, so repeating a course earns nothing extra. */
    private void reward(Player player, int index) {
        String path = "rewarded." + player.getUniqueId();
        if (index <= data.getInt(path)) {
            return;
        }
        data.set(path, index);
        Reward reward = rewardFor(index);
        if (reward == null) {
            return;
        }
        List<ItemStack> left = new ArrayList<>();
        for (ItemStack rest : player.getInventory().addItem(new ItemStack(reward.item(), reward.amount())).values()) {
            left.addAll(player.getEnderChest().addItem(rest).values());
        }
        send(player, "reward", NamedTextColor.AQUA, Placeholder.unparsed("amount", String.valueOf(reward.amount())),
                Placeholder.unparsed("item", itemName(reward.item())));
        if (!left.isEmpty()) {
            // Items dropped on a platform would fall into the void once it is cleared, so they wait until the player leaves.
            List<ItemStack> pending = pending(player.getUniqueId());
            pending.addAll(left);
            data.set("pending." + player.getUniqueId(), pending);
            send(player, "reward-stored", NamedTextColor.YELLOW);
        }
    }

    private Reward rewardFor(int index) {
        for (Map.Entry<Integer, Reward> entry : rewards.descendingMap().entrySet()) {
            if (index % entry.getKey() == 0) {
                return entry.getValue();
            }
        }
        return null;
    }

    private List<ItemStack> pending(UUID id) {
        List<ItemStack> items = new ArrayList<>();
        for (Object item : data.getList("pending." + id, List.of())) {
            if (item instanceof ItemStack stack) {
                items.add(stack);
            }
        }
        return items;
    }

    private void deliverPending(Player player) {
        List<ItemStack> items = pending(player.getUniqueId());
        if (items.isEmpty() || inWorld(player)) {
            return;
        }
        data.set("pending." + player.getUniqueId(), null);
        save();
        boolean dropped = false;
        for (ItemStack item : items) {
            for (ItemStack rest : player.getInventory().addItem(item).values()) {
                player.getWorld().dropItem(player.getLocation(), rest);
                dropped = true;
            }
        }
        if (dropped) {
            send(player, "reward-dropped", NamedTextColor.YELLOW);
        } else {
            send(player, "reward-delivered", NamedTextColor.AQUA);
        }
    }

    private void fall(Player player, Run run) {
        run.score = run.checkpoint.index();
        player.setVelocity(player.getVelocity().zero());
        player.setFallDistance(0f);
        player.teleport(top(run.checkpoint));
        player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1f);
        updateBar(player, run);
    }

    private void recordBest(Player player, int score) {
        String id = player.getUniqueId().toString();
        if (score <= data.getInt("best." + id)) {
            return;
        }
        data.set("best." + id, score);
        data.set("name." + id, player.getName());
        objective.getScore(player.getName()).setScore(score);
    }

    private void updateBar(Player player, Run run) {
        Theme theme = Theme.at(run.score);
        int into = run.score % CourseGenerator.CHECKPOINT_EVERY;
        run.bar.name(message("bar", theme.color,
                Placeholder.unparsed("jumps", String.valueOf(run.score)),
                Placeholder.unparsed("best", String.valueOf(data.getInt("best." + player.getUniqueId()))),
                Placeholder.unparsed("theme", themeName(theme))));
        run.bar.progress((float) into / CourseGenerator.CHECKPOINT_EVERY);
    }

    private int laneOf(UUID id) {
        String path = "lane." + id;
        if (!data.contains(path)) {
            int lane = data.getInt("next-lane", 1);
            data.set(path, lane);
            data.set("next-lane", lane + 1);
            save();
        }
        return data.getInt(path);
    }

    private List<String> section(String name) {
        var section = data.getConfigurationSection(name);
        return section == null ? List.of() : new ArrayList<>(section.getKeys(false));
    }

    private void save() {
        try {
            getDataFolder().mkdirs();
            data.save(dataFile);
        } catch (IOException e) {
            getLogger().warning("Could not save parkour data: " + e.getMessage());
        }
    }

    // ------------------------------------------------------------------ world rules

    private boolean inWorld(Player player) {
        return player.getWorld().equals(world);
    }

    /** The return point stays on the player and is handed back when they next join. */
    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Run run = runs.remove(event.getPlayer().getUniqueId());
        if (run != null) {
            clear(run, event.getPlayer());
        }
    }

    /** Recovers players who quit during a run or were left in the parkour world by a crash. */
    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTask(this, () -> {
            if (!player.isOnline()) {
                return;
            }
            if (inWorld(player) || hasReturn(player)) {
                exit(player);
            } else {
                deliverPending(player);
            }
        });
    }

    /** Covers every way out of the world other than /parkour leave, such as /spawn, /home, /tpa or a respawn. */
    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent event) {
        Player player = event.getPlayer();
        if (inWorld(player) || !event.getFrom().equals(world)) {
            return;
        }
        Run run = runs.remove(player.getUniqueId());
        if (run != null) {
            clear(run, player);
        }
        if (run != null || hasReturn(player)) {
            exit(player);
        }
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        Player player = event.getPlayer();
        Run run = runs.remove(player.getUniqueId());
        if (run != null) {
            clear(run, player);
        }
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        if (!hasReturn(player)) {
            return;
        }
        ReturnPoint point = parse(player.getPersistentDataContainer().get(returnKey, PersistentDataType.STRING));
        if (point.location() != null) {
            event.setRespawnLocation(point.location());
        }
        // The respawn can still apply the old game mode after the world change event, so it is applied again a tick later.
        Bukkit.getScheduler().runTask(this, () -> {
            if (!player.isOnline()) {
                return;
            }
            if (hasReturn(player)) {
                exit(player);
            } else {
                applyMode(player, point);
            }
        });
    }

    @EventHandler
    public void onToggleFlight(PlayerToggleFlightEvent event) {
        Player player = event.getPlayer();
        GameMode mode = player.getGameMode();
        boolean visitor = !runs.containsKey(player.getUniqueId()) && (mode == GameMode.CREATIVE || mode == GameMode.SPECTATOR);
        if (event.isFlying() && inWorld(player) && !visitor) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onCommandDuringRun(PlayerCommandPreprocessEvent event) {
        Player player = event.getPlayer();
        if (!runs.containsKey(player.getUniqueId()) || player.hasPermission("parkour.bypass")) {
            return;
        }
        String label = event.getMessage().substring(1).split(" ", 2)[0].toLowerCase(Locale.ROOT);
        if (!commandAllowed(label)) {
            event.setCancelled(true);
            send(player, "command-blocked", NamedTextColor.RED);
        }
    }

    private boolean commandAllowed(String label) {
        Command command = Bukkit.getCommandMap().getCommand(label);
        if (command != null && command == getCommand("parkour")) {
            return true;
        }
        return allowedCommands.contains(label.substring(label.indexOf(':') + 1))
                || command != null && allowedCommands.contains(command.getName().toLowerCase(Locale.ROOT));
    }

    @EventHandler
    public void onDamage(EntityDamageEvent event) {
        if (event.getEntity().getWorld().equals(world)) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onHunger(FoodLevelChangeEvent event) {
        if (event.getEntity().getWorld().equals(world)) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onGlide(EntityToggleGlideEvent event) {
        if (event.isGliding() && event.getEntity().getWorld().equals(world)) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onProjectile(ProjectileLaunchEvent event) {
        if (event.getEntity().getWorld().equals(world)) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onConsume(PlayerItemConsumeEvent event) {
        if (inWorld(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        if (inWorld(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent event) {
        if (inWorld(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onBreak(BlockBreakEvent event) {
        if (inWorld(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onPlace(BlockPlaceEvent event) {
        if (inWorld(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    /** An empty world with a single plains biome. */
    private static final class VoidGenerator extends ChunkGenerator {
        @Override
        public BiomeProvider getDefaultBiomeProvider(WorldInfo worldInfo) {
            return new BiomeProvider() {
                @Override
                public Biome getBiome(WorldInfo info, int x, int y, int z) {
                    return Biome.PLAINS;
                }

                @Override
                public List<Biome> getBiomes(WorldInfo info) {
                    return List.of(Biome.PLAINS);
                }
            };
        }

        @Override
        public Location getFixedSpawnLocation(World world, Random random) {
            return new Location(world, 0.5, CourseGenerator.START_Y + 1.0, 0.5);
        }
    }
}
