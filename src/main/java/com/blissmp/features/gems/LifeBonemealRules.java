package com.blissmp.features.gems;

import org.bukkit.Material;

/** Source target rules and conservative deferred checks for Life bonemeal. */
final class LifeBonemealRules {
    private LifeBonemealRules() { }

    static boolean target(Material material) {
        return material != null && material != Material.GRASS_BLOCK && material != Material.SAND
                && material != Material.GRAVEL && material != Material.MOSS_BLOCK;
    }

    static boolean commit(boolean active, boolean allowed, boolean session, boolean world, boolean eligible,
                          boolean sameSlot, boolean sameMain, boolean sameGem, boolean loaded, boolean sameBlock) {
        return active && allowed && session && world && eligible && sameSlot && sameMain && sameGem && loaded && sameBlock;
    }
}
