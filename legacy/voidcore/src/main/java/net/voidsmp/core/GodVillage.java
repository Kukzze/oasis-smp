package net.voidsmp.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.structure.Mirror;
import org.bukkit.block.structure.StructureRotation;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityTransformEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MerchantRecipe;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.structure.Structure;
import org.bukkit.util.BlockVector;

/** A floating village beside the OneBlock with immortal, stationary villagers selling god-tier gear. */
final class GodVillage implements Listener {

    static final int CENTER_X = 0;
    static final int CENTER_Z = -40;
    private static final int RADIUS = 30;
    private static final int RING = 19;

    private static final String[] HOUSES = {
            "plains_weaponsmith_1", "plains_armorer_house_1", "plains_library_1", "plains_tool_smith_1",
            "plains_temple_3", "plains_medium_house_1", "plains_small_house_1", "plains_butcher_shop_1"};

    private final NamespacedKey godKey;

    GodVillage(Plugin plugin) {
        this.godKey = new NamespacedKey(plugin, "god_villager");
    }

    /** Builds the island, bridge, buildings and villagers. Returns a short summary. */
    String build(World world, int groundY) {
        Random random = new Random(world.getSeed() ^ 0x71114E);
        island(world, groundY, random);
        bridge(world, groundY);
        int placed = 0;
        if (template(world, "village/plains/town_centers/plains_fountain_01", CENTER_X, groundY, CENTER_Z, true, random)) {
            placed++;
        } else {
            well(world, groundY);
        }
        for (int i = 0; i < HOUSES.length; i++) {
            double angle = Math.PI * 2 * i / HOUSES.length;
            int x = CENTER_X + (int) Math.round(Math.cos(angle) * RING);
            int z = CENTER_Z + (int) Math.round(Math.sin(angle) * RING);
            if (template(world, "village/plains/houses/" + HOUSES[i], x, groundY, z, true, random)) {
                placed++;
            }
        }
        world.getBlockAt(CENTER_X + 3, groundY + 1, CENTER_Z + 3).setType(Material.BELL, false);
        spawnVillagers(world, groundY);
        return placed + " buildings";
    }

    // ------------------------------------------------------------------ terrain

    private static void island(World world, int groundY, Random random) {
        double[] phase = {random.nextDouble() * 6.3, random.nextDouble() * 6.3};
        for (int dx = -RADIUS; dx <= RADIUS; dx++) {
            for (int dz = -RADIUS; dz <= RADIUS; dz++) {
                double angle = Math.atan2(dz, dx);
                double edge = RADIUS * (0.9 + 0.06 * Math.sin(3 * angle + phase[0]) + 0.04 * Math.sin(5 * angle + phase[1]));
                double t = Math.hypot(dx, dz) / edge;
                if (t > 1.0) {
                    continue;
                }
                int depth = 2 + (int) Math.round(Math.pow(1.0 - t, 0.7) * 12) + random.nextInt(2);
                int x = CENTER_X + dx;
                int z = CENTER_Z + dz;
                for (int y = groundY - depth; y <= groundY; y++) {
                    Material material = y == groundY ? Material.GRASS_BLOCK : y >= groundY - 3 ? Material.DIRT : Material.STONE;
                    Block block = world.getBlockAt(x, y, z);
                    if (block.getType().isAir()) {
                        block.setType(material, false);
                    }
                }
            }
        }
    }

    private static void bridge(World world, int groundY) {
        int start = -1;
        int end = CENTER_Z + RADIUS - 2;
        for (int z = end; z <= start; z++) {
            for (int x = -1; x <= 1; x++) {
                world.getBlockAt(x, groundY, z).setType(Material.OAK_PLANKS, false);
            }
            world.getBlockAt(-2, groundY, z).setType(Material.SPRUCE_PLANKS, false);
            world.getBlockAt(2, groundY, z).setType(Material.SPRUCE_PLANKS, false);
            world.getBlockAt(-2, groundY + 1, z).setType(Material.OAK_FENCE, true);
            world.getBlockAt(2, groundY + 1, z).setType(Material.OAK_FENCE, true);
            if (Math.floorMod(z, 4) == 0) {
                world.getBlockAt(-2, groundY + 2, z).setType(Material.LANTERN, false);
                world.getBlockAt(2, groundY + 2, z).setType(Material.LANTERN, false);
            }
        }
    }

    private static void well(World world, int groundY) {
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                boolean rim = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                world.getBlockAt(CENTER_X + dx, groundY, CENTER_Z + dz).setType(rim ? Material.COBBLESTONE : Material.WATER, false);
            }
        }
    }

    /** Places a vanilla template centred on (x, z) and clears its leftover jigsaw blocks. */
    private static boolean template(World world, String path, int x, int groundY, int z, boolean centred, Random random) {
        Structure structure = Bukkit.getStructureManager().loadStructure(NamespacedKey.minecraft(path));
        if (structure == null) {
            Bukkit.getLogger().warning("[VoidCore] Missing village template " + path);
            return false;
        }
        BlockVector size = structure.getSize();
        int minX = centred ? x - size.getBlockX() / 2 : x;
        int minZ = centred ? z - size.getBlockZ() / 2 : z;
        Location origin = new Location(world, minX, groundY, minZ);
        structure.place(origin, false, StructureRotation.NONE, Mirror.NONE, 0, 1.0f, random);
        for (int dx = 0; dx < size.getBlockX(); dx++) {
            for (int dz = 0; dz < size.getBlockZ(); dz++) {
                for (int dy = 0; dy < size.getBlockY(); dy++) {
                    Block block = world.getBlockAt(minX + dx, groundY + dy, minZ + dz);
                    if (block.getType() == Material.JIGSAW) {
                        block.setType(dy == 0 ? Material.DIRT_PATH : Material.AIR, false);
                    }
                }
                Block below = world.getBlockAt(minX + dx, groundY - 1, minZ + dz);
                if (below.getType().isAir()) {
                    below.setType(Material.DIRT, false);
                }
            }
        }
        return true;
    }

    // ------------------------------------------------------------------ villagers

    private void spawnVillagers(World world, int groundY) {
        record God(String name, Villager.Profession profession, NamedTextColor color, List<MerchantRecipe> trades) { }
        List<God> gods = List.of(
                new God("God Librarian", Villager.Profession.LIBRARIAN, NamedTextColor.LIGHT_PURPLE, librarian()),
                new God("God Smith", Villager.Profession.TOOLSMITH, NamedTextColor.GOLD, toolsmith()),
                new God("God Warrior", Villager.Profession.WEAPONSMITH, NamedTextColor.RED, weaponsmith()),
                new God("God Armorer", Villager.Profession.ARMORER, NamedTextColor.AQUA, armorer()),
                new God("God Cleric", Villager.Profession.CLERIC, NamedTextColor.DARK_PURPLE, cleric()),
                new God("OneBlock Trader", Villager.Profession.MASON, NamedTextColor.GREEN, trader()));
        for (int i = 0; i < gods.size(); i++) {
            God god = gods.get(i);
            double angle = Math.PI * 2 * i / gods.size();
            Location at = new Location(world, CENTER_X + 0.5 + Math.cos(angle) * 9, groundY + 1, CENTER_Z + 0.5 + Math.sin(angle) * 9);
            world.getBlockAt(at.getBlockX(), groundY, at.getBlockZ()).setType(Material.POLISHED_ANDESITE, false);
            for (int h = 1; h <= 2; h++) {
                world.getBlockAt(at.getBlockX(), groundY + h, at.getBlockZ()).setType(Material.AIR, false);
            }
            world.spawn(at, Villager.class, villager -> {
                villager.setProfession(god.profession());
                villager.setVillagerType(Villager.Type.PLAINS);
                villager.setVillagerLevel(5);
                villager.setRecipes(god.trades());
                villager.customName(Component.text("⚡ " + god.name(), god.color()));
                villager.setCustomNameVisible(true);
                villager.setAI(false);
                villager.setInvulnerable(true);
                villager.setPersistent(true);
                villager.getPersistentDataContainer().set(godKey, PersistentDataType.BOOLEAN, true);
            });
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onTransform(EntityTransformEvent event) {
        if (event.getEntity().getPersistentDataContainer().has(godKey, PersistentDataType.BOOLEAN)) {
            event.setCancelled(true);
        }
    }

    private static List<MerchantRecipe> librarian() {
        List<MerchantRecipe> trades = new ArrayList<>();
        trades.add(trade(book(Enchantment.MENDING, 1), 5, new ItemStack(Material.BOOK)));
        trades.add(trade(book(Enchantment.UNBREAKING, 3), 3, new ItemStack(Material.BOOK)));
        trades.add(trade(book(Enchantment.EFFICIENCY, 5), 4, new ItemStack(Material.BOOK)));
        trades.add(trade(book(Enchantment.FORTUNE, 3), 5, new ItemStack(Material.BOOK)));
        trades.add(trade(book(Enchantment.SILK_TOUCH, 1), 4, new ItemStack(Material.BOOK)));
        trades.add(trade(book(Enchantment.SHARPNESS, 5), 4, new ItemStack(Material.BOOK)));
        trades.add(trade(book(Enchantment.LOOTING, 3), 5, new ItemStack(Material.BOOK)));
        trades.add(trade(book(Enchantment.PROTECTION, 4), 4, new ItemStack(Material.BOOK)));
        trades.add(trade(book(Enchantment.FEATHER_FALLING, 4), 3, new ItemStack(Material.BOOK)));
        return trades;
    }

    private static List<MerchantRecipe> toolsmith() {
        return List.of(
                trade(gear(Material.NETHERITE_PICKAXE, Enchantment.EFFICIENCY, 5, Enchantment.FORTUNE, 3,
                        Enchantment.UNBREAKING, 3, Enchantment.MENDING, 1), 24),
                trade(gear(Material.NETHERITE_AXE, Enchantment.EFFICIENCY, 5, Enchantment.UNBREAKING, 3,
                        Enchantment.MENDING, 1), 18),
                trade(gear(Material.NETHERITE_SHOVEL, Enchantment.EFFICIENCY, 5, Enchantment.UNBREAKING, 3,
                        Enchantment.MENDING, 1), 12),
                trade(gear(Material.NETHERITE_PICKAXE, Enchantment.EFFICIENCY, 5, Enchantment.SILK_TOUCH, 1,
                        Enchantment.UNBREAKING, 3, Enchantment.MENDING, 1), 24));
    }

    private static List<MerchantRecipe> weaponsmith() {
        return List.of(
                trade(gear(Material.NETHERITE_SWORD, Enchantment.SHARPNESS, 5, Enchantment.LOOTING, 3,
                        Enchantment.FIRE_ASPECT, 2, Enchantment.UNBREAKING, 3, Enchantment.MENDING, 1), 24),
                trade(gear(Material.BOW, Enchantment.POWER, 5, Enchantment.INFINITY, 1,
                        Enchantment.UNBREAKING, 3, Enchantment.FLAME, 1), 16),
                trade(new ItemStack(Material.ARROW, 32), 1),
                trade(gear(Material.SHIELD, Enchantment.UNBREAKING, 3, Enchantment.MENDING, 1), 6));
    }

    private static List<MerchantRecipe> armorer() {
        return List.of(
                trade(gear(Material.NETHERITE_HELMET, Enchantment.PROTECTION, 4, Enchantment.RESPIRATION, 3,
                        Enchantment.UNBREAKING, 3, Enchantment.MENDING, 1), 18),
                trade(gear(Material.NETHERITE_CHESTPLATE, Enchantment.PROTECTION, 4, Enchantment.UNBREAKING, 3,
                        Enchantment.MENDING, 1), 22),
                trade(gear(Material.NETHERITE_LEGGINGS, Enchantment.PROTECTION, 4, Enchantment.UNBREAKING, 3,
                        Enchantment.MENDING, 1), 20),
                trade(gear(Material.NETHERITE_BOOTS, Enchantment.PROTECTION, 4, Enchantment.FEATHER_FALLING, 4,
                        Enchantment.UNBREAKING, 3, Enchantment.MENDING, 1), 18),
                trade(new ItemStack(Material.ELYTRA), 48));
    }

    private static List<MerchantRecipe> cleric() {
        return List.of(
                trade(new ItemStack(Material.TOTEM_OF_UNDYING), 10),
                trade(new ItemStack(Material.ENCHANTED_GOLDEN_APPLE), 12),
                trade(new ItemStack(Material.GOLDEN_APPLE, 4), 3),
                trade(new ItemStack(Material.ENDER_PEARL, 8), 2),
                trade(new ItemStack(Material.BLAZE_ROD, 8), 3),
                trade(new ItemStack(Material.EXPERIENCE_BOTTLE, 32), 2),
                trade(new ItemStack(Material.ENDER_EYE, 6), 4));
    }

    private static List<MerchantRecipe> trader() {
        return List.of(
                sell(new ItemStack(Material.COBBLESTONE, 32), 1),
                sell(new ItemStack(Material.OAK_LOG, 16), 1),
                sell(new ItemStack(Material.DIRT, 32), 1),
                sell(new ItemStack(Material.SAND, 24), 1),
                sell(new ItemStack(Material.IRON_INGOT, 4), 1),
                sell(new ItemStack(Material.WHEAT, 16), 1),
                sell(new ItemStack(Material.DIAMOND), 3),
                trade(new ItemStack(Material.WATER_BUCKET), 1),
                trade(new ItemStack(Material.LAVA_BUCKET), 1),
                trade(new ItemStack(Material.BONE_MEAL, 16), 1),
                trade(new ItemStack(Material.OBSIDIAN, 10), 4),
                trade(new ItemStack(Material.FLINT_AND_STEEL), 1),
                trade(new ItemStack(Material.GRASS_BLOCK, 8), 1));
    }

    // ------------------------------------------------------------------ item helpers

    private static MerchantRecipe trade(ItemStack result, int emeralds, ItemStack... extra) {
        MerchantRecipe recipe = new MerchantRecipe(result, 0, Integer.MAX_VALUE, false, 0, 0f);
        recipe.addIngredient(new ItemStack(Material.EMERALD, emeralds));
        for (ItemStack item : extra) {
            recipe.addIngredient(item);
        }
        return recipe;
    }

    private static MerchantRecipe sell(ItemStack goods, int emeralds) {
        MerchantRecipe recipe = new MerchantRecipe(new ItemStack(Material.EMERALD, emeralds), 0, Integer.MAX_VALUE, false, 0, 0f);
        recipe.addIngredient(goods);
        return recipe;
    }

    private static ItemStack book(Enchantment enchantment, int level) {
        ItemStack book = new ItemStack(Material.ENCHANTED_BOOK);
        book.editMeta(EnchantmentStorageMeta.class, meta -> meta.addStoredEnchant(enchantment, level, true));
        return book;
    }

    /** Builds an item from alternating enchantment and level arguments. */
    private static ItemStack gear(Material type, Object... enchantmentsAndLevels) {
        ItemStack item = new ItemStack(type);
        for (int i = 0; i < enchantmentsAndLevels.length; i += 2) {
            item.addUnsafeEnchantment((Enchantment) enchantmentsAndLevels[i], (Integer) enchantmentsAndLevels[i + 1]);
        }
        return item;
    }
}
