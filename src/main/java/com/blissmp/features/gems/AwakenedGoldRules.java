package com.blissmp.features.gems;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

/** Pure item-state rules shared by Awakened Gold passives. */
final class AwakenedGoldRules {
    private static final Set<String> GEMS = Set.of("strength", "fire", "speed", "wealth", "flux", "astra", "life", "puff");
    private AwakenedGoldRules() { }

    static Set<String> harvests(String field) {
        if (field == null || field.isEmpty()) return Set.of();
        return Arrays.stream(field.split(",")).filter(GEMS::contains).collect(Collectors.toUnmodifiableSet());
    }

    static String midas(String material, boolean hasMetadata) {
        if (hasMetadata) return null; // Do not destroy custom names, PDC, or other plugin data.
        return switch (material) {
            case "APPLE" -> "GOLDEN_APPLE";
            case "GOLDEN_APPLE" -> "ENCHANTED_GOLDEN_APPLE";
            case "CARROT" -> "GOLDEN_CARROT";
            default -> null;
        };
    }
}
