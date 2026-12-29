package com.blissmp.features.events;

/** Item types affected by the optional no-netherite armor rule. */
final class EnergyGamesArmorRules {
    private EnergyGamesArmorRules() { }

    static String diamondType(String material) {
        return switch (material) {
            case "NETHERITE_HELMET" -> "DIAMOND_HELMET";
            case "NETHERITE_CHESTPLATE" -> "DIAMOND_CHESTPLATE";
            case "NETHERITE_LEGGINGS" -> "DIAMOND_LEGGINGS";
            case "NETHERITE_BOOTS" -> "DIAMOND_BOOTS";
            default -> null;
        };
    }
}
