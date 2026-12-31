package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FireCrispBlockRulesTest {
    @Test void onlyLoadedUnchangedKnownBlocksCanBeConvertedOrRestored() {
        assertTrue(FireCrispBlockRules.mayWrite(true, "stone", "stone"));
        assertFalse(FireCrispBlockRules.mayWrite(false, "stone", "stone"));
        assertFalse(FireCrispBlockRules.mayWrite(true, "stone", "dirt"));
        assertFalse(FireCrispBlockRules.mayWrite(true, null, null));
        assertFalse(FireCrispBlockRules.mayWrite(true, "stone", null));
    }
}
