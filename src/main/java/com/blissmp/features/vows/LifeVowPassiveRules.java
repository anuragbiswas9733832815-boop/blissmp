package com.blissmp.features.vows;

import org.bukkit.Material;
import org.bukkit.entity.EntityType;

/** Pure classifications for updated Life vow passive effects. */
final class LifeVowPassiveRules {
    private LifeVowPassiveRules() { }

    static boolean bonemealTarget(Material type) {
        return type != Material.GRASS_BLOCK && type != Material.SAND
                && type != Material.GRAVEL && type != Material.MOSS_BLOCK;
    }

    static boolean undead(EntityType type) {
        return switch (type) {
            case WITHER_SKELETON, WITHER, ZOMBIE, STRAY, HUSK, DROWNED, PHANTOM,
                    SKELETON, ZOGLIN, ZOMBIE_VILLAGER, ZOMBIFIED_PIGLIN -> true;
            default -> false;
        };
    }

    /** Bukkit amplifier is zero-based; -1 means no replacement absorption. */
    static int absorptionAmplifier(Material item) {
        if (item == Material.GOLDEN_APPLE) return 1;
        if (item == Material.ENCHANTED_GOLDEN_APPLE) return 4;
        return -1;
    }

    static float doubledSaturation(float value) {
        return Math.max(0f, Math.min(20f, value * 2f));
    }
}
