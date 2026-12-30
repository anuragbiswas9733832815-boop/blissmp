package com.blissmp.features.events;

import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Color and precedence rules for the optional progression tab-name display. */
final class ProgressionTabRules {
    private static final Map<String, Integer> FALLBACK = Map.of(
            "speed", 0xFFF14A, "flux", 0x45D9EB, "fire", 0xFF8126,
            "strength", 0xFF2A2A, "astra", 0xA63DF5, "wealth", 0x2EDB2E,
            "puff", 0xF0F0F0, "life", 0xFF3DC0);
    private static final Pattern LEADING_HEX = Pattern.compile("<#{1,2}([0-9a-fA-F]{6})>");
    private static final Pattern LEGACY_HEX = Pattern.compile("(?i)[&§]x(?:[&§][0-9a-f]){6}");
    private static final int[] LEGACY_COLORS = {
            0x000000, 0x0000AA, 0x00AA00, 0x00AAAA,
            0xAA0000, 0xAA00AA, 0xFFAA00, 0xAAAAAA,
            0x555555, 0x5555FF, 0x55FF55, 0x55FFFF,
            0xFF5555, 0xFF55FF, 0xFFFF55, 0xFFFFFF
    };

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
            Integer configured = leadingColor(name);
            if (configured != null) return configured;
        }
        return fallback;
    }

    /** Interpret the leading color codes without applying bold or other decoration. */
    static Integer leadingColor(String name) {
        Integer color = null;
        int index = 0;
        while (index < name.length()) {
            Matcher hex = LEADING_HEX.matcher(name).region(index, name.length());
            if (hex.lookingAt()) {
                color = Integer.parseInt(hex.group(1), 16);
                index = hex.end();
                continue;
            }
            Matcher legacy = LEGACY_HEX.matcher(name).region(index, name.length());
            if (legacy.lookingAt()) {
                String code = legacy.group();
                StringBuilder digits = new StringBuilder(6);
                for (int i = 3; i < code.length(); i += 2) digits.append(code.charAt(i));
                color = Integer.parseInt(digits.toString(), 16);
                index = legacy.end();
                continue;
            }
            char marker = name.charAt(index);
            if ((marker != '&' && marker != '§') || index + 1 >= name.length()) break;
            char code = Character.toLowerCase(name.charAt(index + 1));
            int value = Character.digit(code, 16);
            if (value >= 0) color = LEGACY_COLORS[value];
            else if (code == 'r') color = 0xFFFFFF;
            else if ("klmno".indexOf(code) < 0) break;
            index += 2;
        }
        return color;
    }

    static boolean mayClaim(Object current, Object plainName) {
        return current == null || current.equals(plainName);
    }

    static boolean stillOwned(Object current, Object applied) {
        return Objects.equals(current, applied);
    }
}
