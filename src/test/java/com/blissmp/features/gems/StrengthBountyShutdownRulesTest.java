package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class StrengthBountyShutdownRulesTest {
    @Test void requiresOneUnviewedInventory() {
        assertTrue(StrengthBountyShutdownRules.canArchive(true, false, false));
        assertFalse(StrengthBountyShutdownRules.canArchive(false, false, false));
        assertFalse(StrengthBountyShutdownRules.canArchive(true, true, false));
        assertFalse(StrengthBountyShutdownRules.canArchive(true, false, true));
        assertFalse(StrengthBountyShutdownRules.canArchive(true, true, true));
    }
}
