package com.blissmp.features.gems.speed;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SpeedDolphinRulesTest {
    @Test void onlySwimmersWithoutDepthStriderQualify() {
        assertTrue(SpeedDolphinRules.eligible(true, false));
        assertFalse(SpeedDolphinRules.eligible(false, false));
        assertFalse(SpeedDolphinRules.eligible(true, true));
        assertFalse(SpeedDolphinRules.eligible(false, true));
    }
    @Test void reconcilesHeldItemsTwicePerSecond() {
        assertTrue(SpeedDolphinRules.refreshIndex(10));
        assertTrue(SpeedDolphinRules.refreshIndex(20));
        assertFalse(SpeedDolphinRules.refreshIndex(9));
    }
}
