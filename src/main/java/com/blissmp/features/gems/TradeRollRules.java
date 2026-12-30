package com.blissmp.features.gems;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Preflight every legacy multi-gem outcome before a Trader is consumed. */
final class TradeRollRules {
    private static final Set<String> STANDARD = Set.of("strength", "fire", "speed", "wealth", "flux", "astra", "puff", "life");
    record Gem(String name, int tier, Integer energy, int amount) {}
    @FunctionalInterface interface TemplateExists { boolean test(String name, int tier, int energy); }
    private TradeRollRules() {}

    static boolean canRoll(List<Gem> gems, List<String> choices, int spent, int displayedEnergy,
                           TemplateExists templateExists) {
        if (gems.isEmpty() || choices.isEmpty() || spent < 0) return false;
        List<String> pool = new ArrayList<>(choices);
        int lastEnergy = -1;
        for (Gem gem : gems) {
            if (gem.name() == null || !STANDARD.contains(gem.name()) || gem.amount() != 1
                    || gem.energy() == null || gem.energy() < spent) return false;
            lastEnergy = gem.energy();
            pool.removeIf(gem.name()::equals);
            if (pool.isEmpty()) return false;
            int energy = Math.max(1, Math.min(10, gem.energy() - spent));
            for (String option : pool) {
                if (option == null || !STANDARD.contains(option) || !templateExists.test(option, gem.tier(), energy)) return false;
            }
        }
        return lastEnergy - spent == displayedEnergy;
    }
}
