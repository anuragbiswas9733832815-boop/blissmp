package com.blissmp.features.gems;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Preflight each possible outcome for the selected ultimate-trade gem. */
final class TradeRollRules {
    private static final Set<String> STANDARD = Set.of("strength", "fire", "speed", "wealth", "flux", "astra", "puff", "life");
    record Gem(String name, int tier, Integer energy, int amount) {}
    @FunctionalInterface interface TemplateExists { boolean test(String name, int tier, int energy); }
    private TradeRollRules() {}

    static boolean canRoll(Gem gem, List<String> choices, int spent, int displayedEnergy,
                           TemplateExists templateExists) {
        if (gem == null || gem.name() == null || !STANDARD.contains(gem.name())
                || gem.tier() != 2 || gem.amount() != 1 || gem.energy() == null
                || gem.energy() < 0 || gem.energy() > 10 || spent < 0
                || gem.energy() - spent != displayedEnergy || displayedEnergy < 1
                || choices.isEmpty() || new HashSet<>(choices).size() != choices.size()) return false;
        for (String option : choices) {
            if (option == null || !STANDARD.contains(option) || option.equals(gem.name())
                    || !templateExists.test(option, gem.tier(), displayedEnergy)) return false;
        }
        return true;
    }
}
