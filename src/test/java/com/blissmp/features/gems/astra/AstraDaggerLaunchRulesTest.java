package com.blissmp.features.gems.astra;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AstraDaggerLaunchRulesTest {
    @Test void sharedProjectileLimitRejectsInvalidAndFullCounts() {
        assertFalse(AstraDaggerLaunchRules.hasCapacity(-1));
        assertTrue(AstraDaggerLaunchRules.hasCapacity(0));
        assertTrue(AstraDaggerLaunchRules.hasCapacity(127));
        assertFalse(AstraDaggerLaunchRules.hasCapacity(128));
        assertFalse(AstraDaggerLaunchRules.hasCapacity(129));
    }
}
