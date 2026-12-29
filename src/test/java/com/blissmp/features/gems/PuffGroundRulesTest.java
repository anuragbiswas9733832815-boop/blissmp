package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PuffGroundRulesTest {
    @Test void selectsCircularFootprint() {
        assertTrue(PuffGroundRules.inRadius(3, 0, 3));
        assertTrue(PuffGroundRules.inRadius(2, 2, 3));
        assertFalse(PuffGroundRules.inRadius(3, 1, 3));
    }
    @Test void animatesAtScheduledTicks() {
        assertEquals(0, PuffGroundRules.changeAt(3, 4, 26));
        assertEquals(1, PuffGroundRules.changeAt(4, 4, 26));
        assertEquals(0, PuffGroundRules.changeAt(25, 4, 26));
        assertEquals(2, PuffGroundRules.changeAt(26, 4, 26));
    }
}
