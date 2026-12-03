package net.voidsmp.oasis;

import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.data.type.Leaves;

final class LobbyLandmarks {
    private LobbyLandmarks() {}

    static void build(World world, int floor) {
        pedestal(world, 6, floor, -21, Material.MOSSY_STONE_BRICKS);
        for (int h = 2; h <= 6; h++) {
            put(world, 6, floor + h, -21, h == 4 ? Material.SHROOMLIGHT : Material.EMERALD_BLOCK);
            int width = h == 2 || h == 6 ? 0 : h == 4 ? 2 : 1;
            for (int offset = 1; offset <= width; offset++) {
                put(world, 6 + offset, floor + h, -21, Material.OXIDIZED_COPPER);
                put(world, 6 - offset, floor + h, -21, Material.OXIDIZED_COPPER);
                put(world, 6, floor + h, -21 + offset, Material.OXIDIZED_COPPER);
                put(world, 6, floor + h, -21 - offset, Material.OXIDIZED_COPPER);
            }
        }
        put(world, 6, floor + 7, -21, Material.LANTERN);

        pedestal(world, 21, floor, -6, Material.CRYING_OBSIDIAN);
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                for (int h = 3; h <= 5; h++) {
                    int edges = Math.abs(x) + Math.abs(z) + Math.abs(h - 4);
                    put(world, 21 + x, floor + h, -6 + z, edges >= 2
                            ? Material.WAXED_CUT_COPPER : edges == 1 ? Material.SHROOMLIGHT : Material.GOLD_BLOCK);
                }
            }
        }
        put(world, 21, floor + 6, -6, Material.END_ROD);

        pedestal(world, -6, floor, 21, Material.DARK_PRISMARINE);
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) {
                int distance = Math.abs(x) + Math.abs(z);
                if (distance > 3) continue;
                put(world, -6 + x, floor + 4, 21 + z, Material.MOSS_BLOCK);
                if (distance <= 2) put(world, -6 + x, floor + 3, 21 + z, Material.TUFF);
            }
        }
        put(world, -6, floor + 2, 21, Material.COBBLED_DEEPSLATE);
        for (int h = 5; h <= 7; h++) put(world, -6, floor + h, 21, Material.CHERRY_LOG);
        var leaves = (Leaves) Material.CHERRY_LEAVES.createBlockData();
        leaves.setPersistent(true);
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) {
                if (Math.abs(x) + Math.abs(z) <= 3) {
                    world.getBlockAt(-6 + x, floor + 8, 21 + z).setBlockData(leaves, false);
                }
            }
        }

        pedestal(world, -21, floor, 6, Material.POLISHED_BLACKSTONE_BRICKS);
        for (int h = 2; h <= 8; h++) {
            Material material = h <= 3 ? Material.CRIMSON_PLANKS
                    : h == 4 ? Material.NETHERITE_BLOCK : Material.IRON_BLOCK;
            put(world, -21, floor + h, 6, material);
            if (h >= 5 && h <= 7) {
                put(world, -21, floor + h, 5, Material.POLISHED_ANDESITE);
                put(world, -21, floor + h, 7, Material.POLISHED_ANDESITE);
            }
        }
        for (int z = 4; z <= 8; z++) put(world, -21, floor + 4, z, Material.NETHERITE_BLOCK);
    }

    private static void pedestal(World world, int cx, int floor, int cz, Material trim) {
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) {
                int radius = Math.max(Math.abs(x), Math.abs(z));
                put(world, cx + x, floor, cz + z, radius == 2 ? trim : Material.POLISHED_DEEPSLATE);
                if (radius <= 1) put(world, cx + x, floor + 1, cz + z,
                        x == 0 && z == 0 ? Material.SEA_LANTERN : trim);
            }
        }
    }

    private static void put(World world, int x, int y, int z, Material material) {
        world.getBlockAt(x, y, z).setType(material, false);
    }
}
