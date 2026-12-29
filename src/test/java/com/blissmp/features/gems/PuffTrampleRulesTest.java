package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PuffTrampleRulesTest {
    @Test void onlyMatchingHandCanProvideEnergy() {
        assertTrue(PuffTrampleRules.guards(true, 2, false, 0));
        assertTrue(PuffTrampleRules.guards(false, 0, true, 2));
        assertFalse(PuffTrampleRules.guards(true, 1, false, 10));
        assertFalse(PuffTrampleRules.guards(false, 10, true, 1));
        assertFalse(PuffTrampleRules.guards(false, 10, false, 10));
    }
}
