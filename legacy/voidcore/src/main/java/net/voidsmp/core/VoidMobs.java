package net.voidsmp.core;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Enderman;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Phantom;
import org.bukkit.entity.WitherSkeleton;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/** Builds the custom mobs used by End spawns and the Void Tyrant fight. */
final class VoidMobs {

    enum Kind { KNIGHT, STALKER, SHADE, HERALD }

    private final NamespacedKey minionKey;

    VoidMobs(Plugin plugin) {
        this.minionKey = new NamespacedKey(plugin, "void_minion");
    }

    LivingEntity spawn(Location location, Kind kind) {
        return switch (kind) {
            case KNIGHT -> location.getWorld().spawn(location, WitherSkeleton.class, mob -> {
                armor(mob, Material.DIAMOND_SWORD, Material.IRON_HELMET, Material.IRON_CHESTPLATE);
                finish(mob, "Void Knight", NamedTextColor.DARK_PURPLE, 50.0, 9.0);
            });
            case HERALD -> location.getWorld().spawn(location, WitherSkeleton.class, mob -> {
                armor(mob, Material.NETHERITE_SWORD, Material.NETHERITE_HELMET, Material.NETHERITE_CHESTPLATE);
                finish(mob, "Void Herald", NamedTextColor.LIGHT_PURPLE, 200.0, 14.0);
            });
            case STALKER -> location.getWorld().spawn(location, Enderman.class,
                    mob -> finish(mob, "Rift Stalker", NamedTextColor.DARK_AQUA, 80.0, 10.0));
            case SHADE -> location.getWorld().spawn(location, Phantom.class, mob -> {
                mob.setSize(3);
                mob.setShouldBurnInDay(false);
                finish(mob, "Void Shade", NamedTextColor.GRAY, 30.0, 6.0);
            });
        };
    }

    private void finish(LivingEntity mob, String name, TextColor color, double health, double damage) {
        setBase(mob, Attribute.MAX_HEALTH, health);
        setBase(mob, Attribute.ATTACK_DAMAGE, damage);
        mob.setHealth(health);
        mob.customName(Component.text(name, color));
        mob.setCustomNameVisible(true);
        mob.getPersistentDataContainer().set(minionKey, PersistentDataType.BOOLEAN, true);
    }

    private static void armor(LivingEntity mob, Material weapon, Material helmet, Material chestplate) {
        EntityEquipment equipment = mob.getEquipment();
        if (equipment == null) {
            return;
        }
        equipment.setItemInMainHand(new ItemStack(weapon));
        equipment.setHelmet(new ItemStack(helmet));
        equipment.setChestplate(new ItemStack(chestplate));
        equipment.setItemInMainHandDropChance(0f);
        equipment.setHelmetDropChance(0f);
        equipment.setChestplateDropChance(0f);
    }

    private static void setBase(LivingEntity mob, Attribute attribute, double value) {
        AttributeInstance instance = mob.getAttribute(attribute);
        if (instance != null) {
            instance.setBaseValue(value);
        }
    }
}
