package com.blissmp.features.vows;

import org.bukkit.Material;

final class WealthVowPassiveRules {
    private WealthVowPassiveRules() { }

    static boolean bonusOre(Material material) {
        return switch (material) {
            case COAL_ORE, DEEPSLATE_COAL_ORE, IRON_ORE, DEEPSLATE_IRON_ORE,
                    COPPER_ORE, DEEPSLATE_COPPER_ORE, GOLD_ORE, DEEPSLATE_GOLD_ORE,
                    REDSTONE_ORE, DEEPSLATE_REDSTONE_ORE, EMERALD_ORE, DEEPSLATE_EMERALD_ORE,
                    DIAMOND_ORE, DEEPSLATE_DIAMOND_ORE, LAPIS_ORE, DEEPSLATE_LAPIS_ORE,
                    NETHER_QUARTZ_ORE, NETHER_GOLD_ORE -> true;
            default -> false;
        };
    }

    static int doubledExperience(int amount) {
        long value = 2L * amount;
        return (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, value));
    }
}
