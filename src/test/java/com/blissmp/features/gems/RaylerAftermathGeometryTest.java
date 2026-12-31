package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RaylerAftermathGeometryTest {
    @Test void sourceTimingIsBoundedToThirtyTicks() {
        for (int tick = 0; tick <= 31; tick++) {
            assertEquals(tick == 1 || tick == 11 || tick == 21, RaylerAftermathGeometry.burstTick(tick));
            assertEquals(tick == 12 || tick == 24, RaylerAftermathGeometry.traceTick(tick));
        }
    }
    @Test void burstPointsAreFiniteAndBounded() {
        for (int i = 0; i < RaylerAftermathGeometry.GOLD_POINTS; i++) {
            var point = RaylerAftermathGeometry.burst(i);
            assertTrue(Double.isFinite(point.x()) && Double.isFinite(point.y()) && Double.isFinite(point.z()));
            assertTrue(Math.sqrt(point.x() * point.x() + point.y() * point.y() + point.z() * point.z()) <= 4.86);
        }
        assertThrows(IllegalArgumentException.class, () -> RaylerAftermathGeometry.burst(-1));
        assertThrows(IllegalArgumentException.class, () -> RaylerAftermathGeometry.burst(RaylerAftermathGeometry.GOLD_POINTS));
    }
    @Test void beamTraceStaysBetweenStartAndEnd() {
        assertEquals(1, RaylerAftermathGeometry.traceDistance(0, 36), 1e-9);
        assertEquals(36, RaylerAftermathGeometry.traceDistance(23, 36), 1e-9);
        for (int i = 0; i < RaylerAftermathGeometry.TRACE_POINTS; i++) {
            double x = RaylerAftermathGeometry.traceDistance(i, 12);
            assertTrue(x >= 1 && x <= 12);
        }
        assertThrows(IllegalArgumentException.class, () -> RaylerAftermathGeometry.traceDistance(0, Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> RaylerAftermathGeometry.traceDistance(24, 12));
    }
}
