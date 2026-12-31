package com.blissmp.features.gems;

/** Updated Skript input and plant classification rules for Fire Crisp. */
final class FireCrispRules {
    private FireCrispRules() { }

    static boolean doubleClick(Long previous, long now) {
        if (previous == null || now < previous) return false;
        long elapsed = now - previous;
        return elapsed >= 0 && elapsed < 200;
    }

    static String plantCategory(String material) {
        return switch (material) {
            case "TALL_GRASS" -> "tall";
            case "SHORT_GRASS", "FERN", "LARGE_FERN", "DEAD_BUSH", "SEAGRASS" -> "plant";
            default -> "";
        };
    }
}
