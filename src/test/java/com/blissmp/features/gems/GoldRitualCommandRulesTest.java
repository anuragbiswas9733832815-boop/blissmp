package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GoldRitualCommandRulesTest {
    @Test void parsesSourceControlsAndStopAlias() {
        assertEquals(GoldRitualCommandRules.Action.START, GoldRitualCommandRules.parse("START"));
        assertEquals(GoldRitualCommandRules.Action.DROP, GoldRitualCommandRules.parse("drop"));
        assertEquals(GoldRitualCommandRules.Action.DROPSTOP, GoldRitualCommandRules.parse("dropstop"));
        assertEquals(GoldRitualCommandRules.Action.STOP, GoldRitualCommandRules.parse("stop"));
        assertEquals(GoldRitualCommandRules.Action.STOP, GoldRitualCommandRules.parse("END"));
        assertEquals(GoldRitualCommandRules.Action.STATUS, GoldRitualCommandRules.parse("status"));
        assertEquals(GoldRitualCommandRules.Action.INVALID, GoldRitualCommandRules.parse("unknown"));
        assertEquals(GoldRitualCommandRules.Action.INVALID, GoldRitualCommandRules.parse(null));
    }
}
