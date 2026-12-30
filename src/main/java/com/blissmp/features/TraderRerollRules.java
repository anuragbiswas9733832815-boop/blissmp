package com.blissmp.features;

import java.util.List;

/** Updated ordinary Trader selection: seven alternatives, preserving tier and energy. */
final class TraderRerollRules {
    private static final List<String> GEMS = List.of("strength", "fire", "speed", "wealth", "flux", "astra", "puff", "life");
    private TraderRerollRules() {}

    static List<String> alternatives(String current) {
        if (current == null || !GEMS.contains(current)) return List.of();
        return GEMS.stream().filter(gem -> !gem.equals(current)).toList();
    }

    static boolean eligible(String current, Integer energy, int amount) {
        return !alternatives(current).isEmpty() && energy != null && energy >= 0 && energy <= 10 && amount == 1;
    }
}
