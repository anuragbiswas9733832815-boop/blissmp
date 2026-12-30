package com.blissmp.features.particles;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class EndRodCircleGeometryTest {
    @Test void timedEffectsMatchSourceCadence() {
        assertEquals(300, EndRodCircleGeometry.DURATION);
        assertTrue(EndRodCircleGeometry.outlineTick(0));
        assertFalse(EndRodCircleGeometry.outlineTick(1));
        assertTrue(EndRodCircleGeometry.outlineTick(290));
        assertTrue(EndRodCircleGeometry.trailTick(14));
        assertFalse(EndRodCircleGeometry.trailTick(15));
    }
    @Test void ringLineAndStrandsUseSourceGeometry() {
        assertEquals(136, EndRodCircleGeometry.ringPoints(4.3));
        assertEquals(76, EndRodCircleGeometry.ringPoints(2.4));
        assertEquals(17, EndRodCircleGeometry.lineSegments(0, 0, 0, 3.36));
        assertEquals(4.0 / 3, EndRodCircleGeometry.strandHeight(1), 1e-10);
        assertEquals(8.0 / 3, EndRodCircleGeometry.strandHeight(2), 1e-10);
        assertEquals(130, EndRodCircleGeometry.yaw(0, 1, 1), 1e-10);
        assertEquals(-200, EndRodCircleGeometry.yaw(0, 2, 1), 1e-10);
        assertTrue(EndRodCircleGeometry.OPENED > 0 && EndRodCircleGeometry.OPENED < 1);
    }
}
