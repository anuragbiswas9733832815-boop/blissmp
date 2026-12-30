package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class TradeRollRulesTest {
    private static final TradeRollRules.TemplateExists ALL = (name, tier, energy) -> true;

    @Test void verifiesEveryPossibleOutputAndDisplayedEnergy() {
        var gems = List.of(new TradeRollRules.Gem("fire", 2, 6, 1));
        var pool = List.of("speed", "life");
        assertTrue(TradeRollRules.canRoll(gems, pool, 2, 4, ALL));
        assertFalse(TradeRollRules.canRoll(gems, pool, 2, 5, ALL));
        assertFalse(TradeRollRules.canRoll(gems, pool, 2, 4, (name, tier, energy) -> !name.equals("life")));
        assertFalse(TradeRollRules.canRoll(gems, pool, 7, 0, ALL));
    }

    @Test void refusesUnknownGemsStacksAndEmptyOutcomePools() {
        assertFalse(TradeRollRules.canRoll(List.of(new TradeRollRules.Gem("gold", 2, 5, 1)), List.of("fire"), 0, 5, ALL));
        assertFalse(TradeRollRules.canRoll(List.of(new TradeRollRules.Gem("fire", 2, 5, 2)), List.of("life"), 0, 5, ALL));
        assertFalse(TradeRollRules.canRoll(List.of(new TradeRollRules.Gem("fire", 2, 5, 1)), List.of("fire"), 0, 5, ALL));
        assertFalse(TradeRollRules.canRoll(List.of(new TradeRollRules.Gem("fire", 2, null, 1)), List.of("life"), 0, 5, ALL));
    }

    @Test void multipleGemRollChecksEachTierAndEnergy() {
        var gems = List.of(new TradeRollRules.Gem("fire", 1, 5, 1), new TradeRollRules.Gem("speed", 2, 6, 1));
        var pool = List.of("life", "wealth");
        assertTrue(TradeRollRules.canRoll(gems, pool, 1, 5, ALL));
        assertFalse(TradeRollRules.canRoll(gems, pool, 1, 5, (name, tier, energy) -> tier != 2));
    }
}
