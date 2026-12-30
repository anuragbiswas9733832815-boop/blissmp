package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class TradeRollRulesTest {
    private static final TradeRollRules.TemplateExists ALL = (name, tier, energy) -> true;

    @Test void verifiesEveryPossibleOutputAndDisplayedEnergy() {
        var gem = new TradeRollRules.Gem("fire", 2, 6, 1);
        var pool = List.of("speed", "life");
        assertTrue(TradeRollRules.canRoll(gem, pool, 2, 4, ALL));
        assertFalse(TradeRollRules.canRoll(gem, pool, 2, 5, ALL));
        assertFalse(TradeRollRules.canRoll(gem, pool, 2, 4, (name, tier, energy) -> !name.equals("life")));
        assertFalse(TradeRollRules.canRoll(gem, pool, 6, 0, ALL));
    }

    @Test void refusesUnknownStackedBrokenOrTierOneGems() {
        assertFalse(TradeRollRules.canRoll(new TradeRollRules.Gem("gold", 2, 5, 1), List.of("fire"), 0, 5, ALL));
        assertFalse(TradeRollRules.canRoll(new TradeRollRules.Gem("fire", 2, 5, 2), List.of("life"), 0, 5, ALL));
        assertFalse(TradeRollRules.canRoll(new TradeRollRules.Gem("fire", 1, 5, 1), List.of("life"), 0, 5, ALL));
        assertFalse(TradeRollRules.canRoll(new TradeRollRules.Gem("fire", 2, null, 1), List.of("life"), 0, 5, ALL));
    }

    @Test void poolMustBeUniqueNonemptyAndExcludeSelectedGem() {
        var gem = new TradeRollRules.Gem("fire", 2, 5, 1);
        assertFalse(TradeRollRules.canRoll(gem, List.of(), 0, 5, ALL));
        assertFalse(TradeRollRules.canRoll(gem, List.of("fire", "life"), 0, 5, ALL));
        assertFalse(TradeRollRules.canRoll(gem, List.of("life", "life"), 0, 5, ALL));
        assertFalse(TradeRollRules.canRoll(gem, List.of("unknown"), 0, 5, ALL));
        assertTrue(TradeRollRules.canRoll(gem, List.of("life"), 0, 5, ALL));
    }
}
