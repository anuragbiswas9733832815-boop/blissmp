package com.blissmp.features.prophet;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class WispViewRulesTest {
    @Test void includesOnlyOnlineViewersWithinTwentyBlockSphereInSameWorld() {
        assertTrue(WispViewRules.visible(true, true, 0));
        assertTrue(WispViewRules.visible(true, true, 400));
        assertFalse(WispViewRules.visible(true, true, 400.01));
        assertFalse(WispViewRules.visible(false, true, 0));
        assertFalse(WispViewRules.visible(true, false, 0));
    }

    @Test void invalidDistancesFailClosed() {
        assertFalse(WispViewRules.visible(true, true, -1));
        assertFalse(WispViewRules.visible(true, true, Double.NaN));
        assertFalse(WispViewRules.visible(true, true, Double.POSITIVE_INFINITY));
    }
}
