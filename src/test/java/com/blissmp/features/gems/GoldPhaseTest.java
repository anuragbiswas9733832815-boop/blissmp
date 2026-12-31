package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GoldPhaseTest {
    @Test void doesNotReplaceAnOwnedOrExternalPhase() {
        assertTrue(GoldPhase.canStart(false, false));
        assertFalse(GoldPhase.canStart(true, false));
        assertFalse(GoldPhase.canStart(false, true));
        assertFalse(GoldPhase.canStart(true, true));
    }
}
