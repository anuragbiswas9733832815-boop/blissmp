package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GoldHarvestTimingTest {
    @Test void ringUsesFortyEightSourcePoints() {
        for (int i = 0; i < 48; i++) {
            var point = GoldHarvestTiming.ringPoint(i, 4.5);
            assertEquals(4.5, Math.hypot(point.x(), point.z()), 1e-9);
        }
        var first = GoldHarvestTiming.ringPoint(0, 2);
        assertEquals(2 * Math.cos(Math.toRadians(7.5)), first.x(), 1e-9);
        assertEquals(2 * Math.sin(Math.toRadians(7.5)), first.z(), 1e-9);
        var last = GoldHarvestTiming.ringPoint(47, 2);
        assertEquals(2, last.x(), 1e-9);
        assertEquals(0, last.z(), 1e-9);
        assertThrows(IllegalArgumentException.class, () -> GoldHarvestTiming.ringPoint(48, 1));
        assertThrows(IllegalArgumentException.class, () -> GoldHarvestTiming.ringPoint(0, Double.NaN));
    }
    @Test void shardDisplayRetainsSourceTilt() {
        assertEquals(-Math.PI / 4, GoldHarvestTiming.LEFT_ROTATION_RADIANS, 1e-6);
    }
    @Test void ringAndMovementTimingRemainBounded() {
        assertTrue(GoldHarvestTiming.ringDue(20, 0));
        assertFalse(GoldHarvestTiming.ringDue(19, 0));
        assertTrue(GoldHarvestTiming.ringDue(79, 3));
        assertFalse(GoldHarvestTiming.ringDue(80, 3));
        assertEquals(0, GoldHarvestTiming.descent(320), 1e-9);
        assertEquals(1, GoldHarvestTiming.descent(334), 1e-9);
    }
}
