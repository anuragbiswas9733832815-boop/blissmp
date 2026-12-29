package com.blissmp.features.gems.flux;

import org.bukkit.Material;

/** Single-use settlement and fuel classification for one deposit inventory. */
final class WattDepositSettlement {
    private boolean settled;

    boolean begin() {
        if (settled) return false;
        settled = true;
        return true;
    }

    static int wattsPerItem(Material type, boolean hasMetadata) {
        if (type == null || hasMetadata) return 0;
        return switch (type) {
            case DIAMOND_BLOCK -> 17352;
            case DIAMOND -> 1928;
            case NETHERITE_INGOT -> 46819;
            case NETHERITE_BLOCK -> 421378;
            case WITHER_SKELETON_SKULL -> 112047;
            case NETHER_STAR -> 336141;
            default -> 0;
        };
    }
}
