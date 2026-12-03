package net.voidsmp.oasis;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameRules;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockSpreadEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionType;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/** PvP arena: kit selection (once per life), no item carry-over, and map protection. */
final class PvpArena implements Listener {

    /** Arena floor next to the centre; overridable with /oasis setpvpspawn (saved in pvp.yml). */
    private static double spawnX = -35.5, spawnY = 6, spawnZ = -1.5;
    private static float spawnYaw = -90f;

    void loadSpawn() {
        var yml = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(new File(plugin.getDataFolder(), "pvp.yml"));
        spawnX = yml.getDouble("spawn.x", spawnX);
        spawnY = yml.getDouble("spawn.y", spawnY);
        spawnZ = yml.getDouble("spawn.z", spawnZ);
        spawnYaw = (float) yml.getDouble("spawn.yaw", spawnYaw);
    }

    static void saveSpawn(JavaPlugin plugin, Location at) {
        spawnX = at.getX();
        spawnY = at.getY();
        spawnZ = at.getZ();
        spawnYaw = at.getYaw();
        var yml = new org.bukkit.configuration.file.YamlConfiguration();
        yml.set("spawn.x", spawnX);
        yml.set("spawn.y", spawnY);
        yml.set("spawn.z", spawnZ);
        yml.set("spawn.yaw", (double) spawnYaw);
        try {
            yml.save(new File(plugin.getDataFolder(), "pvp.yml"));
        } catch (IOException error) {
            plugin.getLogger().severe("Could not save pvp.yml: " + error);
        }
        if (at.getWorld() != null) at.getWorld().setSpawnLocation(spawn(at.getWorld()));
    }

    private record Kit(String id, String name, Material icon, NamedTextColor color, List<String> lore,
                       Consumer<Player> give) {}

    private static final class MenuHolder implements InventoryHolder {
        private Inventory inventory;
        @Override public Inventory getInventory() { return inventory; }
    }

    private final JavaPlugin plugin;
    private final HubManager hub;
    private final WorldProfiles profiles;
    private final NamespacedKey selectorKey;
    /** Marks every item a kit hands out, so it can be removed wherever it turns up outside the arena. */
    private final NamespacedKey kitItemKey;
    private final List<Kit> kits = new ArrayList<>();
    /** Players who already took a kit in their current life. */
    private final Set<UUID> equipped = new HashSet<>();

    PvpArena(JavaPlugin plugin, HubManager hub, WorldProfiles profiles) {
        this.plugin = plugin;
        this.hub = hub;
        this.profiles = profiles;
        this.selectorKey = new NamespacedKey(plugin, "pvp_kit_selector");
        this.kitItemKey = new NamespacedKey(plugin, "pvp_kit_item");
        defineKits();
    }

    static Location spawn(World world) {
        return new Location(world, spawnX, spawnY, spawnZ, spawnYaw, 0f);
    }

    static boolean isPvp(World world) {
        return world != null && world.getName().equalsIgnoreCase(HubManager.PVP_WORLD);
    }

    void prepareWorld() {
        loadSpawn();
        World world = Bukkit.getWorld(HubManager.PVP_WORLD);
        if (world == null) return;
        world.setGameRule(GameRules.KEEP_INVENTORY, false);
        world.setGameRule(GameRules.IMMEDIATE_RESPAWN, true);
        world.setGameRule(GameRules.SPAWN_MOBS, false);
        world.setGameRule(GameRules.MOB_GRIEFING, false);
        world.setGameRule(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, 0);
        world.setSpawnLocation(spawn(world));
    }

    // --- Kits ---

    private void defineKits() {
        kits.add(new Kit("warrior", "Warrior", Material.IRON_SWORD, NamedTextColor.WHITE,
                List.of("Iron armour, sharp sword and a shield.", "Good all-rounder."), p -> {
                    armor(p, Material.IRON_HELMET, Material.IRON_CHESTPLATE, Material.IRON_LEGGINGS, Material.IRON_BOOTS, 1);
                    add(p, ench(Material.DIAMOND_SWORD, Enchantment.SHARPNESS, 1));
                    p.getInventory().setItemInOffHand(new ItemStack(Material.SHIELD));
                    add(p, new ItemStack(Material.BOW), new ItemStack(Material.ARROW, 16));
                    food(p, 2);
                }));
        kits.add(new Kit("archer", "Archer", Material.BOW, NamedTextColor.GREEN,
                List.of("Power bow with infinity, crossbow", "and speed potions. Keep your distance."), p -> {
                    armor(p, Material.CHAINMAIL_HELMET, Material.CHAINMAIL_CHESTPLATE, Material.CHAINMAIL_LEGGINGS, Material.CHAINMAIL_BOOTS, 2);
                    ItemStack bow = ench(Material.BOW, Enchantment.POWER, 3);
                    bow.addEnchantment(Enchantment.PUNCH, 1);
                    bow.addEnchantment(Enchantment.INFINITY, 1);
                    add(p, bow, ench(Material.CROSSBOW, Enchantment.QUICK_CHARGE, 2), ench(Material.STONE_SWORD, Enchantment.SHARPNESS, 1),
                            new ItemStack(Material.ARROW, 32), potion(PotionType.SWIFTNESS, false), potion(PotionType.SWIFTNESS, false));
                    food(p, 1);
                }));
        kits.add(new Kit("tank", "Tank", Material.DIAMOND_CHESTPLATE, NamedTextColor.AQUA,
                List.of("Heavy diamond armour, axe and shield.", "Slow to kill, hard to stop."), p -> {
                    armor(p, Material.DIAMOND_HELMET, Material.DIAMOND_CHESTPLATE, Material.DIAMOND_LEGGINGS, Material.DIAMOND_BOOTS, 2);
                    add(p, ench(Material.IRON_AXE, Enchantment.SHARPNESS, 1));
                    p.getInventory().setItemInOffHand(new ItemStack(Material.SHIELD));
                    food(p, 3);
                }));
        kits.add(new Kit("assassin", "Assassin", Material.ENDER_PEARL, NamedTextColor.DARK_PURPLE,
                List.of("Light armour, sharp blade, ender pearls", "and speed. Get in, get out."), p -> {
                    leather(p, Color.fromRGB(0x1d1d21), 2);
                    add(p, ench(Material.DIAMOND_SWORD, Enchantment.SHARPNESS, 3), new ItemStack(Material.ENDER_PEARL, 4),
                            potion(PotionType.STRONG_SWIFTNESS, false), potion(PotionType.STRONG_SWIFTNESS, false),
                            potion(PotionType.INVISIBILITY, false));
                    food(p, 1);
                }));
        kits.add(new Kit("mace", "Sky Breaker", Material.MACE, NamedTextColor.GOLD,
                List.of("Mace with wind charges.", "Launch up, smash down."), p -> {
                    armor(p, Material.IRON_HELMET, Material.IRON_CHESTPLATE, Material.IRON_LEGGINGS, Material.DIAMOND_BOOTS, 1);
                    p.getInventory().getBoots().addEnchantment(Enchantment.FEATHER_FALLING, 4);
                    add(p, ench(Material.MACE, Enchantment.DENSITY, 2), new ItemStack(Material.WIND_CHARGE, 16),
                            ench(Material.IRON_SWORD, Enchantment.SHARPNESS, 1));
                    food(p, 2);
                }));
        kits.add(new Kit("berserker", "Berserker", Material.NETHERITE_AXE, NamedTextColor.RED,
                List.of("Netherite axe, strength and healing.", "Hits like a truck."), p -> {
                    armor(p, Material.IRON_HELMET, Material.DIAMOND_CHESTPLATE, Material.IRON_LEGGINGS, Material.IRON_BOOTS, 1);
                    add(p, ench(Material.NETHERITE_AXE, Enchantment.SHARPNESS, 2), potion(PotionType.STRENGTH, false),
                            potion(PotionType.STRONG_HEALING, true), potion(PotionType.STRONG_HEALING, true));
                    food(p, 2);
                }));
        kits.add(new Kit("divine", "Divine Arsenal", Material.TRIDENT, NamedTextColor.LIGHT_PURPLE,
                List.of("Our custom weapons: Trishul, Agni Talwar,", "Hanuman Gada, Sudarshan Chakra,",
                        "Naag Dhaal and the Indra armour set."), p -> {
                    custom(p, "indra_helmet", 1);
                    custom(p, "indra_chestplate", 1);
                    custom(p, "indra_leggings", 1);
                    custom(p, "indra_boots", 1);
                    custom(p, "agni_talwar", 1);
                    custom(p, "trishul", 1);
                    custom(p, "hanuman_gada", 1);
                    custom(p, "sudarshan_chakra", 1);
                    custom(p, "naag_dhaal", 1);
                    custom(p, "amrit", 2);
                    custom(p, "ladoo", 8);
                }));
        kits.add(new Kit("gunslinger", "Gunslinger", Material.CARROT_ON_A_STICK, NamedTextColor.YELLOW,
                List.of("Every gun we added: AK-47, shotgun, sniper,", "minigun, desi katta, taser, flamethrower",
                        "and rocket launcher, with ammo and medkits."), p -> {
                    armor(p, Material.IRON_HELMET, Material.IRON_CHESTPLATE, Material.IRON_LEGGINGS, Material.IRON_BOOTS, 1);
                    for (String gun : List.of("ak47", "shotgun", "sniper", "minigun", "desi_katta", "taser", "flamethrower", "rocket_launcher")) {
                        custom(p, gun, 1);
                    }
                    custom(p, "bullet", 64);
                    custom(p, "bullet", 64);
                    custom(p, "shell", 32);
                    custom(p, "rocket", 6);
                    custom(p, "fuel", 16);
                    custom(p, "medkit", 2);
                    custom(p, "bandage", 6);
                    custom(p, "grappling_hook", 1);
                    custom(p, "samosa", 8);
                }));
    }

    private static void armor(Player p, Material h, Material c, Material l, Material b, int protection) {
        PlayerInventory inv = p.getInventory();
        inv.setHelmet(ench(h, Enchantment.PROTECTION, protection));
        inv.setChestplate(ench(c, Enchantment.PROTECTION, protection));
        inv.setLeggings(ench(l, Enchantment.PROTECTION, protection));
        inv.setBoots(ench(b, Enchantment.PROTECTION, protection));
    }

    private static void leather(Player p, Color color, int protection) {
        Material[] parts = {Material.LEATHER_HELMET, Material.LEATHER_CHESTPLATE, Material.LEATHER_LEGGINGS, Material.LEATHER_BOOTS};
        ItemStack[] out = new ItemStack[4];
        for (int i = 0; i < 4; i++) {
            ItemStack item = ench(parts[i], Enchantment.PROTECTION, protection);
            LeatherArmorMeta meta = (LeatherArmorMeta) item.getItemMeta();
            meta.setColor(color);
            item.setItemMeta(meta);
            out[i] = item;
        }
        p.getInventory().setHelmet(out[0]);
        p.getInventory().setChestplate(out[1]);
        p.getInventory().setLeggings(out[2]);
        p.getInventory().setBoots(out[3]);
    }

    private static ItemStack ench(Material material, Enchantment enchantment, int level) {
        ItemStack item = new ItemStack(material);
        if (level > 0) item.addUnsafeEnchantment(enchantment, level);
        return item;
    }

    private static ItemStack potion(PotionType type, boolean splash) {
        ItemStack item = new ItemStack(splash ? Material.SPLASH_POTION : Material.POTION);
        PotionMeta meta = (PotionMeta) item.getItemMeta();
        meta.setBasePotionType(type);
        item.setItemMeta(meta);
        return item;
    }

    private static void add(Player p, ItemStack... items) {
        p.getInventory().addItem(items);
    }

    private static void food(Player p, int goldenApples) {
        add(p, new ItemStack(Material.COOKED_BEEF, 12), new ItemStack(Material.GOLDEN_APPLE, goldenApples));
    }

    /** Gives a datapack item using the give line of its voidsmp:give/<name> function, with a custom count. */
    private void custom(Player p, String name, int count) {
        // 26.x keeps datapacks in the level root (<container>/<level-name>/datapacks), not in the dimension folder.
        File file = new File(new File(Bukkit.getWorldContainer(), Bukkit.getWorlds().getFirst().getName()),
                "datapacks/voidsmp_arsenal/data/voidsmp/function/give/" + name + ".mcfunction");
        String line;
        try {
            line = Files.readAllLines(file.toPath(), StandardCharsets.UTF_8).stream()
                    .filter(l -> l.startsWith("give @s ")).findFirst().orElse(null);
        } catch (IOException error) {
            line = null;
        }
        if (line == null) {
            plugin.getLogger().warning("PvP kit item missing: " + name);
            return;
        }
        String command = "minecraft:" + line.replaceFirst("give @s ", "give " + p.getName() + " ")
                .replaceFirst(" \\d+$", "") + " " + count;
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command);
    }

    /** Moves armour pieces from the inventory into empty armour slots. */
    private static void autoEquip(Player p) {
        PlayerInventory inv = p.getInventory();
        for (int slot = 0; slot < 36; slot++) {
            ItemStack item = inv.getItem(slot);
            if (item == null) continue;
            String type = item.getType().name();
            if (type.endsWith("_HELMET") && inv.getHelmet() == null) inv.setHelmet(item);
            else if (type.endsWith("_CHESTPLATE") && inv.getChestplate() == null) inv.setChestplate(item);
            else if (type.endsWith("_LEGGINGS") && inv.getLeggings() == null) inv.setLeggings(item);
            else if (type.endsWith("_BOOTS") && inv.getBoots() == null) inv.setBoots(item);
            else continue;
            inv.setItem(slot, null);
        }
    }

    // --- Selector item and menu ---

    private ItemStack selector() {
        ItemStack item = new ItemStack(Material.NETHER_STAR);
        item.editMeta(meta -> {
            meta.displayName(Component.text("Choose Kit", NamedTextColor.GOLD, TextDecoration.BOLD).decoration(TextDecoration.ITALIC, false));
            meta.lore(List.of(Component.text("Right-click to pick your arena kit", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false)));
            meta.getPersistentDataContainer().set(selectorKey, PersistentDataType.BYTE, (byte) 1);
        });
        return item;
    }

    private boolean isSelector(ItemStack item) {
        return item != null && item.hasItemMeta()
                && item.getItemMeta().getPersistentDataContainer().has(selectorKey);
    }

    private boolean isKitItem(ItemStack item) {
        return item != null && item.hasItemMeta()
                && item.getItemMeta().getPersistentDataContainer().has(kitItemKey);
    }

    /** Removes kit items and the selector from the inventory, ender chest and cursor. */
    private void stripKitItems(Player p) {
        p.getInventory().setContents(withoutKitItems(p.getInventory().getContents()));
        p.getEnderChest().setContents(withoutKitItems(p.getEnderChest().getContents()));
        ItemStack cursor = p.getItemOnCursor();
        if (isKitItem(cursor) || isSelector(cursor)) p.setItemOnCursor(null);
    }

    private ItemStack[] withoutKitItems(ItemStack[] contents) {
        for (int i = 0; i < contents.length; i++) {
            if (isKitItem(contents[i]) || isSelector(contents[i])) contents[i] = null;
        }
        return contents;
    }

    private void readyPlayer(Player p) {
        // A player whose own inventory could not be saved keeps it; clearing it here would destroy it.
        if (!profiles.settled(p)) return;
        equipped.remove(p.getUniqueId());
        p.getInventory().clear();
        p.getInventory().setItem(4, selector());
        p.getInventory().setHeldItemSlot(4);
        openMenu(p);
    }

    private void openMenu(Player p) {
        MenuHolder holder = new MenuHolder();
        Inventory inv = Bukkit.createInventory(holder, 27, Component.text("Choose your arena kit", NamedTextColor.DARK_RED, TextDecoration.BOLD));
        holder.inventory = inv;
        int[] slots = {10, 11, 12, 13, 14, 15, 16, 22};
        for (int i = 0; i < kits.size() && i < slots.length; i++) {
            Kit kit = kits.get(i);
            ItemStack icon = new ItemStack(kit.icon());
            icon.editMeta(meta -> {
                meta.displayName(Component.text(kit.name(), kit.color(), TextDecoration.BOLD).decoration(TextDecoration.ITALIC, false));
                List<Component> lore = new ArrayList<>();
                for (String line : kit.lore()) lore.add(Component.text(line, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false));
                lore.add(Component.empty());
                lore.add(Component.text("Click to equip", NamedTextColor.YELLOW).decoration(TextDecoration.ITALIC, false));
                meta.lore(lore);
                meta.addItemFlags(org.bukkit.inventory.ItemFlag.values());
            });
            inv.setItem(slots[i], icon);
        }
        p.openInventory(inv);
    }

    private void equip(Player p, Kit kit) {
        if (!isPvp(p.getWorld()) || !profiles.settled(p)) {
            p.closeInventory();
            return;
        }
        if (!equipped.add(p.getUniqueId())) {
            p.closeInventory();
            p.sendMessage(Component.text("You already picked a kit. You can pick again after you die.", NamedTextColor.RED));
            return;
        }
        p.closeInventory();
        p.getInventory().clear();
        p.getActivePotionEffects().forEach(e -> p.removePotionEffect(e.getType()));
        var max = p.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
        p.setHealth(max == null ? 20 : max.getValue());
        p.setFoodLevel(20);
        p.setSaturation(10f);
        kit.give().accept(p);
        autoEquip(p);
        ItemStack[] contents = p.getInventory().getContents();
        for (ItemStack item : contents) {
            if (item != null && !item.getType().isAir()) {
                item.editMeta(meta -> meta.getPersistentDataContainer().set(kitItemKey, PersistentDataType.BYTE, (byte) 1));
            }
        }
        p.getInventory().setContents(contents);
        p.playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_NETHERITE, 1f, 1f);
        p.sendMessage(Component.text("Kit equipped: ", NamedTextColor.GREEN).append(Component.text(kit.name(), kit.color(), TextDecoration.BOLD)));
    }

    // --- Events ---

    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorldChange(PlayerChangedWorldEvent event) {
        Player p = event.getPlayer();
        if (!isPvp(p.getWorld())) {
            stripKitItems(p);
            return;
        }
        equipped.remove(p.getUniqueId());
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline() && isPvp(p.getWorld())) readyPlayer(p);
        }, 2L);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        if (!isPvp(event.getPlayer().getWorld())) stripKitItems(event.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        equipped.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        if (!isPvp(event.getEntity().getWorld())) return;
        equipped.remove(event.getEntity().getUniqueId());
        if (!profiles.settled(event.getEntity())) {
            // Their own inventory: never destroy it in the arena.
            event.setKeepInventory(true);
            event.getDrops().clear();
            return;
        }
        event.getDrops().clear();
        event.setDroppedExp(0);
        event.setKeepInventory(false);
        event.setKeepLevel(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onRespawn(PlayerRespawnEvent event) {
        Player p = event.getPlayer();
        if (!isPvp(p.getWorld())) return;
        equipped.remove(p.getUniqueId());
        event.setRespawnLocation(spawn(p.getWorld()));
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline() && isPvp(p.getWorld())) readyPlayer(p);
        }, 2L);
    }

    @EventHandler
    public void onUse(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || !isSelector(event.getItem())) return;
        if (!isPvp(event.getPlayer().getWorld())) {
            event.setCancelled(true);
            return;
        }
        if (event.getAction() == Action.RIGHT_CLICK_AIR || event.getAction() == Action.RIGHT_CLICK_BLOCK) {
            event.setCancelled(true);
            openMenu(event.getPlayer());
        }
    }

    @EventHandler
    public void onMenuClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof MenuHolder)) {
            if (isSelector(event.getCurrentItem()) && isPvp(event.getWhoClicked().getWorld())) event.setCancelled(true);
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player p) || event.getClickedInventory() != event.getView().getTopInventory()) return;
        if (!isPvp(p.getWorld())) {
            Bukkit.getScheduler().runTask(plugin, () -> p.closeInventory());
            return;
        }
        int[] slots = {10, 11, 12, 13, 14, 15, 16, 22};
        for (int i = 0; i < slots.length && i < kits.size(); i++) {
            if (slots[i] == event.getRawSlot()) {
                equip(p, kits.get(i));
                return;
            }
        }
    }

    @EventHandler
    public void onMenuDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof MenuHolder) event.setCancelled(true);
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent event) {
        if (isPvp(event.getPlayer().getWorld()) && isSelector(event.getItemDrop().getItemStack())) event.setCancelled(true);
    }

    // --- Map protection ---

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        if (isPvp(event.getBlock().getWorld()) && !hub.canBypassLobbyProtection(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (isPvp(event.getBlock().getWorld()) && !hub.canBypassLobbyProtection(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucket(PlayerBucketEmptyEvent event) {
        if (isPvp(event.getBlock().getWorld()) && !hub.canBypassLobbyProtection(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent event) {
        if (isPvp(event.getBlock().getWorld()) && !hub.canBypassLobbyProtection(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        if (isPvp(event.getEntity().getWorld())) event.blockList().clear();
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        if (isPvp(event.getBlock().getWorld())) event.blockList().clear();
    }

    @EventHandler(ignoreCancelled = true)
    public void onBurn(BlockBurnEvent event) {
        if (isPvp(event.getBlock().getWorld())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onSpread(BlockSpreadEvent event) {
        if (isPvp(event.getBlock().getWorld()) && event.getNewState().getType() == Material.FIRE) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onIgnite(BlockIgniteEvent event) {
        if (!isPvp(event.getBlock().getWorld())) return;
        if (event.getPlayer() == null || !hub.canBypassLobbyProtection(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityChangeBlock(EntityChangeBlockEvent event) {
        if (isPvp(event.getBlock().getWorld()) && !(event.getEntity() instanceof Player)) event.setCancelled(true);
    }
}
