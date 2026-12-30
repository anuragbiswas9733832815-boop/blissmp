package com.blissmp.features;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class NoDupeBundleRulesTest {
    @Test void blocksBothGemAndBundleOrientations() {
        assertTrue(NoDupeFeature.blocksBundleGemClick(true, true, false, false));
        assertTrue(NoDupeFeature.blocksBundleGemClick(false, false, true, true));
        assertTrue(NoDupeFeature.blocksBundleGemClick(true, true, true, true));
    }

    @Test void allowsUnrelatedItemPairs() {
        assertFalse(NoDupeFeature.blocksBundleGemClick(false, false, false, false));
        assertFalse(NoDupeFeature.blocksBundleGemClick(true, false, false, true));
        assertFalse(NoDupeFeature.blocksBundleGemClick(false, true, true, false));
        assertFalse(NoDupeFeature.blocksBundleGemClick(true, false, false, false));
        assertFalse(NoDupeFeature.blocksBundleGemClick(false, true, false, false));
    }
}
