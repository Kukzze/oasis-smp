package net.voidsmp.arsenalshop;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.entity.Entity;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.inventory.BlockInventoryHolder;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * A buy-only shop for the custom arsenal and vehicles. The catalog (catalog.json) lists each item as the exact
 * item string its datapack give function uses, so bought items are identical to crafted ones. It also adds an
 * Arsenal and a Garage button to the EconomyShopGUI main menu.
 */
public final class ArsenalShopPlugin extends JavaPlugin implements Listener {

    static final String ARSENAL = "arsenal";
    static final String GARAGE = "garage";
    private static final int PAGE_SIZE = 45;

    record Entry(String id, String shop, String category, double price, ItemStack item, JsonObject recipe) {}

    record ShowRecipe(Entry entry) {}

    record BuyEntry(Entry entry) {}

    /** Every menu of this plugin uses this holder, so clicks inside it can always be cancelled. */
    static final class Menu implements InventoryHolder {
        final String shop;
        final String category;
        final int page;
        final boolean view;
        final Map<Integer, Object> actions = new LinkedHashMap<>();
        Entry shown;
        Inventory inventory;

        Menu(String shop, String category, int page, boolean view) {
            this.shop = shop;
            this.category = category;
            this.page = page;
            this.view = view;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private enum Nav { BACK, PREV, NEXT, SWITCH, SERVER_SHOP, SHOP_MODE, VIEW_MODE }

    private final Map<String, Map<String, List<Entry>>> shops = new LinkedHashMap<>();
    private final Map<String, Entry> byId = new LinkedHashMap<>();
    private Economy economy;
    private NamespacedKey buttonKey;
    private String shopMenuTitle;
    private int arsenalSlot;
    private int garageSlot;

    @Override
    public void onEnable() {
        buttonKey = new NamespacedKey(this, "button");
        saveDefaultConfig();
        reloadConfig();
        shopMenuTitle = getConfig().getString("server-shop.title", "Server Shop");
        arsenalSlot = getConfig().getInt("server-shop.arsenal-slot", 38);
        garageSlot = getConfig().getInt("server-shop.garage-slot", 42);
        RegisteredServiceProvider<Economy> provider = Bukkit.getServicesManager().getRegistration(Economy.class);
        if (provider == null) {
            getLogger().severe("No Vault economy found; the shop is disabled.");
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }
        economy = provider.getProvider();
        loadCatalog();
        Bukkit.getPluginManager().registerEvents(this, this);
    }

    private void loadCatalog() {
        shops.clear();
        byId.clear();
        File file = new File(getDataFolder(), "catalog.json");
        if (!file.exists()) saveResource("catalog.json", false);
        JsonObject root;
        try (Reader reader = Files.newBufferedReader(file.toPath(), StandardCharsets.UTF_8)) {
            root = JsonParser.parseReader(reader).getAsJsonObject();
        } catch (IOException | RuntimeException e) {
            getLogger().severe("Could not read catalog.json: " + e.getMessage());
            return;
        }
        int failed = 0;
        int index = 0;
        for (JsonElement element : root.getAsJsonArray("items")) {
            index++;
            String id = "entry " + index;
            // one malformed entry (missing or mistyped field) is skipped instead of aborting the whole catalog
            try {
                JsonObject o = element.getAsJsonObject();
                id = o.get("id").getAsString();
                ItemStack item = Bukkit.getItemFactory().createItemStack(o.get("item").getAsString());
                item.setAmount(Math.max(1, countOf(o)));
                double price = o.get("price").getAsDouble();
                if (price <= 0) continue;
                JsonElement recipe = o.get("recipe");
                Entry entry = new Entry(id, o.get("shop").getAsString(), o.get("category").getAsString(), price, item,
                    recipe != null && recipe.isJsonObject() ? recipe.getAsJsonObject() : null);
                byId.put(id, entry);
                shops.computeIfAbsent(entry.shop(), k -> new LinkedHashMap<>())
                    .computeIfAbsent(entry.category(), k -> new ArrayList<>()).add(entry);
            } catch (RuntimeException e) {
                failed++;
                getLogger().warning("Skipping " + id + ": " + e);
            }
        }
        getLogger().info("Loaded " + byId.size() + " items in " + shops.values().stream().mapToInt(Map::size).sum()
            + " categories" + (failed > 0 ? ", " + failed + " failed" : ""));
    }

    /** The "count" field is optional and defaults to one. */
    private static int countOf(JsonObject o) {
        JsonElement count = o.get("count");
        return count == null || count.isJsonNull() ? 1 : count.getAsInt();
    }

    // ------------------------------------------------------------------ commands

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String name = command.getName().toLowerCase(Locale.ROOT);
        if (name.equals("arsenal") && args.length > 0 && args[0].equalsIgnoreCase("reload")) {
            if (!sender.hasPermission("arsenalshop.admin")) {
                sender.sendMessage(Component.text("You do not have permission to do that.", NamedTextColor.RED));
                return true;
            }
            reloadConfig();
            shopMenuTitle = getConfig().getString("server-shop.title", "Server Shop");
            arsenalSlot = getConfig().getInt("server-shop.arsenal-slot", 38);
            garageSlot = getConfig().getInt("server-shop.garage-slot", 42);
            loadCatalog();
            sender.sendMessage(Component.text("ArsenalShop reloaded: " + byId.size() + " items.", NamedTextColor.GREEN));
            return true;
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Only players can open the shop.");
            return true;
        }
        String shop = name.equals("garage") || (args.length > 0 && args[0].equalsIgnoreCase("garage")) ? GARAGE : ARSENAL;
        openHome(player, shop, name.equals("recipes"));
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        String name = command.getName().toLowerCase(Locale.ROOT);
        if (name.equals("garage") || args.length != 1) return List.of();
        List<String> out = new ArrayList<>(List.of("garage"));
        if (name.equals("arsenal") && sender.hasPermission("arsenalshop.admin")) out.add("reload");
        out.removeIf(s -> !s.startsWith(args[0].toLowerCase(Locale.ROOT)));
        return out;
    }

    // ------------------------------------------------------------------ menus

    private static String title(String shop, boolean view) {
        if (view) return shop.equals(GARAGE) ? "Vehicle Recipes" : "Recipes";
        return shop.equals(GARAGE) ? "Garage" : "Arsenal";
    }

    private static String money(double amount) {
        return "$" + NumberFormat.getNumberInstance(Locale.US).format(Math.round(amount));
    }

    private static Component plain(String text, NamedTextColor color) {
        return Component.text(text, color).decoration(TextDecoration.ITALIC, false);
    }

    private static ItemStack icon(Material material, Component name, List<Component> lore) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(name);
        if (lore != null) meta.lore(lore);
        stack.setItemMeta(meta);
        return stack;
    }

    private void fillBottom(Menu menu, Player player) {
        Inventory inv = menu.inventory;
        ItemStack filler = icon(Material.GRAY_STAINED_GLASS_PANE, Component.text(" "), null);
        for (int i = 45; i < 54; i++) inv.setItem(i, filler);
        inv.setItem(49, icon(Material.EMERALD, plain("Balance: " + money(economy.getBalance(player)), NamedTextColor.GREEN), null));
    }

    private void put(Menu menu, int slot, ItemStack stack, Object action) {
        menu.inventory.setItem(slot, stack);
        menu.actions.put(slot, action);
    }

    void openHome(Player player, String shop, boolean view) {
        Map<String, List<Entry>> categories = shops.getOrDefault(shop, Map.of());
        Menu menu = new Menu(shop, null, 0, view);
        menu.inventory = Bukkit.createInventory(menu, 54, Component.text(title(shop, view)));
        int slot = 0;
        for (Map.Entry<String, List<Entry>> category : categories.entrySet()) {
            if (slot >= PAGE_SIZE) break;
            List<Entry> entries = category.getValue();
            ItemStack stack = entries.getFirst().item().clone();
            stack.setAmount(1);
            ItemMeta meta = stack.getItemMeta();
            meta.displayName(plain(category.getKey(), NamedTextColor.GOLD).decoration(TextDecoration.BOLD, true));
            double min = entries.stream().mapToDouble(Entry::price).min().orElse(0);
            meta.lore(view ? List.of(
                plain(entries.size() + " items", NamedTextColor.GRAY),
                plain("Click to browse", NamedTextColor.DARK_GRAY)) : List.of(
                plain(entries.size() + " items", NamedTextColor.GRAY),
                plain("From " + money(min), NamedTextColor.YELLOW),
                plain("Click to browse", NamedTextColor.DARK_GRAY)));
            stack.setItemMeta(meta);
            put(menu, slot++, stack, category.getKey());
        }
        fillBottom(menu, player);
        put(menu, 45, icon(Material.ARROW, plain("Server Shop", NamedTextColor.WHITE), null), Nav.SERVER_SHOP);
        String other = shop.equals(GARAGE) ? ARSENAL : GARAGE;
        put(menu, 53, icon(other.equals(GARAGE) ? Material.MINECART : Material.NETHERITE_SWORD,
            plain(view ? "Open " + title(other, true) : "Open the " + title(other, false), NamedTextColor.AQUA), null), Nav.SWITCH);
        if (view) put(menu, 45, icon(Material.ARROW, plain("Open the " + title(shop, false) + " shop", NamedTextColor.WHITE), null), Nav.SHOP_MODE);
        else put(menu, 47, icon(Material.CRAFTING_TABLE, plain("Browse recipes", NamedTextColor.WHITE),
            List.of(plain("See how every item is crafted", NamedTextColor.GRAY))), Nav.VIEW_MODE);
        player.openInventory(menu.inventory);
    }

    void openCategory(Player player, String shop, String category, int page, boolean view) {
        List<Entry> entries = shops.getOrDefault(shop, Map.of()).getOrDefault(category, List.of());
        int pages = Math.max(1, (entries.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        page = Math.max(0, Math.min(page, pages - 1));
        Menu menu = new Menu(shop, category, page, view);
        String suffix = pages > 1 ? " (" + (page + 1) + "/" + pages + ")" : "";
        menu.inventory = Bukkit.createInventory(menu, 54, Component.text(category + suffix));
        double balance = economy.getBalance(player);
        for (int i = 0; i < PAGE_SIZE && page * PAGE_SIZE + i < entries.size(); i++) {
            Entry entry = entries.get(page * PAGE_SIZE + i);
            ItemStack stack = entry.item().clone();
            ItemMeta meta = stack.getItemMeta();
            List<Component> lore = meta.lore() == null ? new ArrayList<>() : new ArrayList<>(meta.lore());
            lore.add(Component.empty());
            if (view) {
                lore.add(plain("Click to see the recipe", NamedTextColor.YELLOW));
            } else {
                lore.add(plain("Price: " + money(entry.price()), entry.price() <= balance ? NamedTextColor.GREEN : NamedTextColor.RED)
                    .decoration(TextDecoration.BOLD, true));
                lore.add(plain("Left-click to buy" + (stack.getAmount() > 1 ? " " + stack.getAmount() : ""), NamedTextColor.DARK_GRAY));
                lore.add(plain("Right-click to see the recipe", NamedTextColor.DARK_GRAY));
            }
            meta.lore(lore);
            stack.setItemMeta(meta);
            put(menu, i, stack, entry);
        }
        fillBottom(menu, player);
        put(menu, 45, icon(Material.ARROW, plain("Back", NamedTextColor.WHITE), null), Nav.BACK);
        if (page > 0) put(menu, 48, icon(Material.PAPER, plain("Previous page", NamedTextColor.WHITE), null), Nav.PREV);
        if (page < pages - 1) put(menu, 50, icon(Material.PAPER, plain("Next page", NamedTextColor.WHITE), null), Nav.NEXT);
        player.openInventory(menu.inventory);
    }

    private static final int[] GRID = {10, 11, 12, 19, 20, 21, 28, 29, 30};

    private ItemStack cellItem(String cell, Menu menu, int slot) {
        if (cell.startsWith("custom:")) {
            Entry part = byId.get(cell.substring(7));
            if (part == null) return null;
            ItemStack stack = part.item().clone();
            stack.setAmount(1);
            ItemMeta meta = stack.getItemMeta();
            List<Component> lore = meta.lore() == null ? new ArrayList<>() : new ArrayList<>(meta.lore());
            lore.add(Component.empty());
            lore.add(plain("Custom part. Click to see its recipe", NamedTextColor.YELLOW));
            meta.lore(lore);
            stack.setItemMeta(meta);
            menu.actions.put(slot, new ShowRecipe(part));
            return stack;
        }
        String tag = null;
        if (cell.startsWith("tag:")) {
            int bar = cell.indexOf('|');
            tag = cell.substring(4, bar).replace("minecraft:", "").replace('_', ' ');
            cell = cell.substring(bar + 1);
        }
        Material material = Material.matchMaterial(cell);
        if (material == null || !material.isItem()) material = Material.BARRIER;
        ItemStack stack = new ItemStack(material);
        if (tag != null) {
            ItemMeta meta = stack.getItemMeta();
            meta.lore(List.of(plain("Any " + tag, NamedTextColor.GRAY)));
            stack.setItemMeta(meta);
        }
        return stack;
    }

    void openRecipe(Player player, Entry entry, boolean view) {
        List<Entry> list = shops.getOrDefault(entry.shop(), Map.of()).getOrDefault(entry.category(), List.of());
        Menu menu = new Menu(entry.shop(), entry.category(), Math.max(0, list.indexOf(entry)) / PAGE_SIZE, view);
        menu.shown = entry;
        String name = entry.item().getItemMeta().hasDisplayName()
            ? PlainTextComponentSerializer.plainText().serialize(entry.item().getItemMeta().displayName()) : entry.id();
        menu.inventory = Bukkit.createInventory(menu, 54, Component.text(name.length() > 30 ? name.substring(0, 29) + "." : name));
        ItemStack filler = icon(Material.BLACK_STAINED_GLASS_PANE, Component.text(" "), null);
        for (int i = 0; i < 45; i++) menu.inventory.setItem(i, filler);
        for (int slot : GRID) menu.inventory.setItem(slot, null);
        JsonObject recipe = entry.recipe();
        ItemStack result = entry.item().clone();
        if (recipe == null) {
            menu.inventory.setItem(23, icon(Material.WITHER_SKELETON_SKULL, plain("Boss drop", NamedTextColor.RED),
                List.of(plain("This item has no crafting recipe.", NamedTextColor.GRAY), plain("Defeat the boss that drops it.", NamedTextColor.GRAY))));
        } else {
            JsonArray grid = recipe.has("grid") && recipe.get("grid").isJsonArray() ? recipe.getAsJsonArray("grid") : new JsonArray();
            for (int i = 0; i < 9 && i < grid.size(); i++) {
                if (grid.get(i).isJsonNull()) continue;
                ItemStack cell = cellItem(grid.get(i).getAsString(), menu, GRID[i]);
                if (cell != null) menu.inventory.setItem(GRID[i], cell);
            }
            boolean shapeless = recipe.has("type") && recipe.get("type").getAsString().contains("shapeless");
            menu.inventory.setItem(23, icon(Material.CRAFTING_TABLE, plain("Crafting table", NamedTextColor.WHITE), List.of(
                plain(shapeless ? "Shapeless: any arrangement works" : "Place the items exactly like this", NamedTextColor.GRAY),
                plain("Also in your recipe book", NamedTextColor.GRAY))));
            result.setAmount(Math.max(1, countOf(recipe)));
        }
        menu.inventory.setItem(25, result);
        fillBottom(menu, player);
        put(menu, 45, icon(Material.ARROW, plain("Back", NamedTextColor.WHITE), null), Nav.BACK);
        put(menu, 51, icon(Material.GOLD_INGOT, plain("Buy for " + money(entry.price()), NamedTextColor.GOLD).decoration(TextDecoration.BOLD, true),
            List.of(plain("Gives " + entry.item().getAmount() + "x", NamedTextColor.GRAY))), new BuyEntry(entry));
        player.openInventory(menu.inventory);
    }

    private void buy(Player player, Menu menu, Entry entry) {
        if (!economy.has(player, entry.price())) {
            player.sendMessage(Component.text("You need " + money(entry.price()) + " to buy this. Balance: "
                + money(economy.getBalance(player)), NamedTextColor.RED));
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.7f, 1f);
            return;
        }
        EconomyResponse response = economy.withdrawPlayer(player, entry.price());
        if (response == null || !response.transactionSuccess()) {
            player.sendMessage(Component.text("The payment failed, nothing was charged.", NamedTextColor.RED));
            return;
        }
        ItemStack item = entry.item().clone();
        Map<Integer, ItemStack> left = player.getInventory().addItem(item);
        for (ItemStack rest : left.values()) player.getWorld().dropItem(player.getLocation(), rest, d -> d.setOwner(player.getUniqueId()));
        Component name = item.getItemMeta().hasDisplayName() ? item.getItemMeta().displayName() : Component.text(entry.id());
        player.sendMessage(Component.text("Bought ", NamedTextColor.GREEN)
            .append(item.getAmount() > 1 ? Component.text(item.getAmount() + "x ", NamedTextColor.GREEN) : Component.empty())
            .append(name == null ? Component.text(entry.id()) : name)
            .append(Component.text(" for " + money(entry.price()) + (left.isEmpty() ? "." : ". Your inventory was full, so it dropped at your feet."), NamedTextColor.GREEN)));
        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.7f, 1.2f);
        getLogger().info(player.getName() + " bought " + entry.id() + " for " + money(entry.price()));
        if (menu.shown != null) openRecipe(player, menu.shown, menu.view);
        else openCategory(player, menu.shop, menu.category, menu.page, menu.view);
    }

    // ------------------------------------------------------------------ events

    @EventHandler(priority = EventPriority.LOWEST)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        InventoryHolder holder = event.getView().getTopInventory().getHolder(false);
        if (holder instanceof Menu menu) {
            event.setCancelled(true);
            if (event.getClickedInventory() != menu.inventory || !event.isLeftClick() && !event.isRightClick()) return;
            Object action = menu.actions.get(event.getRawSlot());
            if (action == null) return;
            boolean right = event.isRightClick();
            Bukkit.getScheduler().runTask(this, () -> handle(player, menu, action, right));
            return;
        }
        if (isServerShopMenu(event.getView().title()) && (event.getRawSlot() == arsenalSlot || event.getRawSlot() == garageSlot)) {
            ItemStack current = event.getCurrentItem();
            if (current == null || !current.hasItemMeta()) return;
            String target = current.getItemMeta().getPersistentDataContainer().get(buttonKey, PersistentDataType.STRING);
            if (target == null) return;
            event.setCancelled(true);
            Bukkit.getScheduler().runTask(this, () -> openHome(player, target, false));
        }
    }

    private void handle(Player player, Menu menu, Object action, boolean rightClick) {
        if (!player.isOnline() || player.getOpenInventory().getTopInventory().getHolder(false) != menu) return;
        if (action instanceof Entry entry) {
            if (menu.view || rightClick) openRecipe(player, entry, menu.view);
            else buy(player, menu, entry);
        } else if (action instanceof ShowRecipe show) openRecipe(player, show.entry(), menu.view);
        else if (action instanceof BuyEntry b) buy(player, menu, b.entry());
        else if (action instanceof String category) openCategory(player, menu.shop, category, 0, menu.view);
        else if (action instanceof Nav nav) {
            switch (nav) {
                case BACK -> {
                    if (menu.shown != null) openCategory(player, menu.shop, menu.category, menu.page, menu.view);
                    else openHome(player, menu.shop, menu.view);
                }
                case PREV -> openCategory(player, menu.shop, menu.category, menu.page - 1, menu.view);
                case NEXT -> openCategory(player, menu.shop, menu.category, menu.page + 1, menu.view);
                case SWITCH -> openHome(player, menu.shop.equals(GARAGE) ? ARSENAL : GARAGE, menu.view);
                case SHOP_MODE -> openHome(player, menu.shop, false);
                case VIEW_MODE -> openHome(player, menu.shop, true);
                case SERVER_SHOP -> {
                    player.closeInventory();
                    player.performCommand("shop");
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder(false) instanceof Menu) event.setCancelled(true);
    }

    private boolean isServerShopMenu(Component title) {
        return PlainTextComponentSerializer.plainText().serialize(title).trim().equals(shopMenuTitle);
    }

    /** Adds the Arsenal and Garage buttons to the EconomyShopGUI main menu when it opens. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onOpen(InventoryOpenEvent event) {
        if (!isServerShopMenu(event.getView().title())) return;
        Inventory inv = event.getInventory();
        InventoryHolder holder = inv.getHolder(false);
        if (holder instanceof Menu) return;
        // A renamed chest, barrel or minecart can carry the same title; buttons must only go into virtual menus.
        if (inv.getLocation() != null || holder instanceof BlockInventoryHolder || holder instanceof Entity) return;
        addButton(inv, arsenalSlot, ARSENAL, Material.NETHERITE_SWORD, "Arsenal",
            "Custom weapons, guns, armour, tools and more", count(ARSENAL));
        addButton(inv, garageSlot, GARAGE, Material.MINECART, "Garage",
            "Cars, bikes, boats, aircraft and mythic flyers", count(GARAGE));
    }

    /** Takes the buttons back out when the menu closes, so they can never be kept. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onClose(InventoryCloseEvent event) {
        Inventory inv = event.getInventory();
        if (inv.getHolder(false) instanceof Menu) return;
        for (int i = 0; i < inv.getSize(); i++) if (isButton(inv.getItem(i))) inv.setItem(i, null);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onMove(InventoryMoveItemEvent event) {
        if (isButton(event.getItem())) event.setCancelled(true);
    }

    private boolean isButton(ItemStack item) {
        return item != null && item.hasItemMeta() && item.getItemMeta().getPersistentDataContainer().has(buttonKey, PersistentDataType.STRING);
    }

    private int count(String shop) {
        return shops.getOrDefault(shop, Map.of()).values().stream().mapToInt(List::size).sum();
    }

    private void addButton(Inventory inv, int slot, String target, Material material, String name, String line, int items) {
        if (slot < 0 || slot >= inv.getSize()) return;
        ItemStack existing = inv.getItem(slot);
        if (existing != null && !existing.getType().isAir() && !existing.getType().name().endsWith("STAINED_GLASS_PANE")) {
            getLogger().warning("Server shop slot " + slot + " is in use; the " + name + " button was not added.");
            return;
        }
        ItemStack button = icon(material, plain(name, NamedTextColor.GOLD).decoration(TextDecoration.BOLD, true), List.of(
            plain(line, NamedTextColor.GRAY),
            plain(items + " items", NamedTextColor.YELLOW)));
        ItemMeta meta = button.getItemMeta();
        meta.getPersistentDataContainer().set(buttonKey, PersistentDataType.STRING, target);
        button.setItemMeta(meta);
        inv.setItem(slot, button);
    }

}
