package com.blissmp.features.gems;

/** Maps only top-inventory guide buttons, never player-inventory items. */
final class GemTutorialNavigation {
    static String action(boolean main, int rawSlot) {
        if (!main) return rawSlot == 40 ? "back" : null;
        return switch (rawSlot) {
            case 13 -> "astra";
            case 19 -> "fire";
            case 20 -> "flux";
            case 21 -> "strength";
            case 22 -> "life";
            case 23 -> "speed";
            case 24 -> "puff";
            case 25 -> "wealth";
            case 33 -> "close";
            default -> null;
        };
    }
}
