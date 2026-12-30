package com.blissmp.features.dev;

import java.util.Set;

/** Updated Control Room effect-list filtering; storage does not enforce caps. */
final class HonoredPotionRules {
    private static final Set<String> EXCLUDED = Set.of(
            "oozing", "hero_of_the_village", "absorption", "bad_omen",
            "conduit_power", "jump_boost", "levitation", "luck",
            "unluck", "wither", "weakness", "water_breathing", "wind_charged",
            "nausea", "raid_omen", "hunger", "infested");

    private HonoredPotionRules() { }

    static boolean listed(String key) {
        return key != null && !EXCLUDED.contains(key);
    }
}
