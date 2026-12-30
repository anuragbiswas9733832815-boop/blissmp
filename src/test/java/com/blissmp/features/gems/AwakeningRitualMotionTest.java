package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AwakeningRitualMotionTest {
    @Test void arrivalEasesAndArcsIntoCenter() {
        assertEquals(0, AwakeningRitualMotion.arrival(0), 1e-9);
        assertEquals(.5, AwakeningRitualMotion.arrival(27), 1e-9);
        assertEquals(1, AwakeningRitualMotion.arrival(54), 1e-9);
        assertEquals(1.5, AwakeningRitualMotion.arrivalArc(27), 1e-9);
        assertEquals(0, AwakeningRitualMotion.arrivalArc(54), 1e-9);
        assertEquals(.7, AwakeningRitualMotion.scale(0), 1e-9);
        assertEquals(1.2, AwakeningRitualMotion.scale(54), 1e-9);
    }
    @Test void shrineBeamTimingsFollowSourceOrder() {
        assertEquals("strength", AwakeningRitualMotion.GEMS.get(0));
        assertEquals("puff", AwakeningRitualMotion.GEMS.get(7));
        for (int i = 0; i < 8; i++) {
            int start = 206 + 4 * i;
            int end = 256 + 5 * i;
            assertFalse(AwakeningRitualMotion.beamActive(start - 1, i));
            assertTrue(AwakeningRitualMotion.beamActive(start, i));
            assertEquals(0, AwakeningRitualMotion.beamProgress(start, i), 1e-9);
            assertEquals(.5, AwakeningRitualMotion.beamProgress(start + 5, i), 1e-9);
            assertEquals(1, AwakeningRitualMotion.beamProgress(start + 10, i), 1e-9);
            assertFalse(AwakeningRitualMotion.beamActive(end, i));
            assertTrue(AwakeningRitualMotion.swirlActive(end, i));
            assertTrue(AwakeningRitualMotion.crosses(end - 1, end + 1, end));
        }
    }
    @Test void orbitDisplaysExistOnlyDuringTheSourceWindow() {
        assertFalse(AwakeningRitualMotion.orbitActive(129));
        assertTrue(AwakeningRitualMotion.orbitActive(130));
        assertTrue(AwakeningRitualMotion.orbitActive(311));
        assertFalse(AwakeningRitualMotion.orbitActive(312));
        assertTrue(AwakeningRitualMotion.crosses(454, 456, 455));
        assertFalse(AwakeningRitualMotion.crosses(456, 458, 455));
    }
    @Test void orbitUsesTiltedRotatingSourceGeometry() {
        var first = AwakeningRitualMotion.orbit(0, 0);
        assertEquals(1.7, first.x(), 1e-9);
        assertEquals(0, first.y(), 1e-9);
        assertEquals(0, first.z(), 1e-9);
        var side = AwakeningRitualMotion.orbit(0, 2);
        assertEquals(1.7 * Math.sin(Math.toRadians(18)), side.y(), 1e-9);
        assertEquals(1.7 * Math.cos(Math.toRadians(18)), side.z(), 1e-9);
    }
    @Test void returnEasesToPlayerAndRemainsBounded() {
        assertEquals(0, AwakeningRitualMotion.departure(630), 1e-9);
        assertEquals(.5, AwakeningRitualMotion.departure(638), 1e-9);
        assertEquals(1, AwakeningRitualMotion.departure(646), 1e-9);
        assertEquals(1.6, AwakeningRitualMotion.scale(646), 1e-9);
        assertEquals(1, AwakeningRitualMotion.ease(5), 1e-9);
        assertEquals(0, AwakeningRitualMotion.ease(-1), 1e-9);
        assertEquals(.12, AwakeningRitualMotion.bob(15), 1e-9);
    }
}
