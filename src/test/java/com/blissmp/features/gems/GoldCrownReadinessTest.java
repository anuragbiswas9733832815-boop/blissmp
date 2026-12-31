package com.blissmp.features.gems;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class GoldCrownReadinessTest {
    @Test void requiresAllInputsAndNoActiveRitual() {
        assertTrue(GoldCrownReadiness.show(true, false, true, true, false, false));
        assertFalse(GoldCrownReadiness.show(false, false, true, true, false, false));
        assertFalse(GoldCrownReadiness.show(true, true, true, true, false, false));
        assertFalse(GoldCrownReadiness.show(true, false, false, true, false, false));
        assertFalse(GoldCrownReadiness.show(true, false, true, false, false, false));
        assertFalse(GoldCrownReadiness.show(true, false, true, true, true, false));
        assertFalse(GoldCrownReadiness.show(true, false, true, true, false, true));
    }
}
