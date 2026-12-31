package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GoldRitualDropCheckRulesTest {
    @Test void lateCancellationOrChangedDropInvalidatesTrigger() {
        assertTrue(GoldRitualDropCheckRules.continueWaiting(false, true, true, true, 82));
        assertFalse(GoldRitualDropCheckRules.continueWaiting(true, true, true, true, 0));
        assertFalse(GoldRitualDropCheckRules.continueWaiting(false, false, true, true, 0));
        assertFalse(GoldRitualDropCheckRules.continueWaiting(false, true, false, true, 0));
        assertFalse(GoldRitualDropCheckRules.continueWaiting(false, true, true, false, 0));
        assertFalse(GoldRitualDropCheckRules.continueWaiting(false, true, true, true, 83));
        assertFalse(GoldRitualDropCheckRules.continueWaiting(false, true, true, true, -1));
    }
}
