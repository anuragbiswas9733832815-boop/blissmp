package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LifeVortexRulesTest {
    @Test void doubleClickRequiresStrictlyLessThanTwoHundredMilliseconds() {
        assertFalse(LifeVortexRules.doubleClick(null, 1000));
        assertTrue(LifeVortexRules.doubleClick(1000L, 1000));
        assertTrue(LifeVortexRules.doubleClick(1000L, 1199));
        assertFalse(LifeVortexRules.doubleClick(1000L, 1200));
        assertFalse(LifeVortexRules.doubleClick(1000L, 999));
        assertFalse(LifeVortexRules.doubleClick(Long.MIN_VALUE, Long.MAX_VALUE));
    }
}
