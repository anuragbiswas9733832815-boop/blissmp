package com.blissmp.features.events;

import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Color and precedence rules for the optional progression tab-name display. */
final class ProgressionTabRules {
    private static final Map<String, Integer> FALLBACK = Map.of(
            "speed", 0xFFF14A, "flux", 0x45D9EB, "fire", 0xFF8126,
            "strength", 0xFF2A2A, "astra", 0xA63DF5, "wealth", 0x2EDB2E,
            "puff", 0xF0F0F0, "life", 0xFF3DC0);
    private static final Pattern LEADING_HEX = Pattern.compile("^<#{1,2}([0-9a-fA-F]{6})>");

    private ProgressionTabRules() { }

    static Integer color(boolean dragonGames, boolean energyGames, boolean participant,
                         boolean prog1, boolean hasObsidian, boolean prog2,
                         String gem, Object configuredGemName) {
        // Dragon Games already controls tab names; never compete with it.
        if (dragonGames) return null;
        if (energyGames) return participant ? 0x7CDFFF : 0xFF6B6B;
        if (prog1) return hasObsidian ? 0xFFE55C : null;
        if (!prog2 || gem == null) return null;
        String key = gem.toLowerCase(Locale.ROOT);
        Integer fallback = FALLBACK.get(key);
        if (fallback == null) return null;
        if (configuredGemName instanceof String name) {
            Matcher match = LEADING_HEX.matcher(name);
            if (match.find()) return Integer.parseInt(match.group(1), 16);
        }
        return fallback;
    }
}
