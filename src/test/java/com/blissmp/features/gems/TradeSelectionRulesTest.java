package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TradeSelectionRulesTest {
    @Test void exclusionsRequireEnergyAndAtLeastOneRemainingGem() {
        assertEquals(TradeSelectionRules.Action.EXCLUDE, TradeSelectionRules.choose(false, true, 2, 1, 0));
        assertEquals(TradeSelectionRules.Action.NONE, TradeSelectionRules.choose(false, true, 1, 1, 0));
        assertEquals(TradeSelectionRules.Action.NONE, TradeSelectionRules.choose(false, true, 2, 0, 0));
        assertEquals(TradeSelectionRules.Action.NONE, TradeSelectionRules.choose(true, true, 2, 1, 0));
    }

    @Test void excludedOptionsCanBeRestoredButOwnedGemsCannot() {
        assertEquals(TradeSelectionRules.Action.INCLUDE, TradeSelectionRules.choose(false, false, 3, 0, 1));
        assertEquals(TradeSelectionRules.Action.NONE, TradeSelectionRules.choose(true, false, 3, 0, 1));
        assertEquals(TradeSelectionRules.Action.NONE, TradeSelectionRules.choose(false, false, 3, 0, 0));
    }
}
