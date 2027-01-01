package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class StrengthBountyHeadRulesTest {
    @Test void allowsOnlyOneMatchingHeadViaVanillaPlacement() {
        assertTrue(StrengthBountyHeadRules.allow(true, true, 1, true, false));
        assertTrue(StrengthBountyHeadRules.allow(true, true, 32, true, true));
        assertFalse(StrengthBountyHeadRules.allow(false, true, 1, true, true));
        assertFalse(StrengthBountyHeadRules.allow(true, false, 1, true, true));
        assertFalse(StrengthBountyHeadRules.allow(true, true, 0, true, true));
        assertFalse(StrengthBountyHeadRules.allow(true, true, -1, true, true));
        assertFalse(StrengthBountyHeadRules.allow(true, true, 1, false, false));
        assertFalse(StrengthBountyHeadRules.allow(true, true, 32, true, false));
    }
}
