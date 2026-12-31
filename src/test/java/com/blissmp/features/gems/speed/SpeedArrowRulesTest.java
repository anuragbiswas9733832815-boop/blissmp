package com.blissmp.features.gems.speed;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SpeedArrowRulesTest {
    @Test void onlyAcceleratesTheOriginalAllowedLiveArrowInItsOriginalWorld() {
        assertTrue(SpeedArrowRules.mayAccelerate(true, false, true, true, false, true, true));
        assertFalse(SpeedArrowRules.mayAccelerate(false, false, true, true, false, true, true));
        assertFalse(SpeedArrowRules.mayAccelerate(true, true, true, true, false, true, true));
        assertFalse(SpeedArrowRules.mayAccelerate(true, false, false, true, false, true, true));
        assertFalse(SpeedArrowRules.mayAccelerate(true, false, true, false, false, true, true));
        assertFalse(SpeedArrowRules.mayAccelerate(true, false, true, true, true, true, true));
        assertFalse(SpeedArrowRules.mayAccelerate(true, false, true, true, false, false, true));
        assertFalse(SpeedArrowRules.mayAccelerate(true, false, true, true, false, true, false));
    }
    @Test void scalesFiniteMovementWithoutInventingDirection() {
        var motion = SpeedArrowRules.accelerate(3, 4, 0);
        assertNotNull(motion);
        assertEquals(4.2, motion.x(), 1e-9);
        assertEquals(5.6, motion.y(), 1e-9);
        assertEquals(0, motion.z(), 1e-9);
        assertNull(SpeedArrowRules.accelerate(0, 0, 0));
        assertNull(SpeedArrowRules.accelerate(Double.NaN, 1, 0));
        assertNull(SpeedArrowRules.accelerate(Double.POSITIVE_INFINITY, 1, 0));
    }
}
