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
    @Test void burstMatchesSourceDirectionRadiusAndDownwardStretch() {
        assertNull(RaylerAftermathGeometry.burst(.01, .01, .01, 1));
        var p = RaylerAftermathGeometry.burst(3, -4, 0, .25);
        assertEquals(1.08, p.x(), 1e-9);
        assertEquals(-1.944, p.y(), 1e-9);
        assertEquals(0, p.z(), 1e-9);
        var upper = RaylerAftermathGeometry.burst(0, 1, 0, 1);
        assertEquals(3.6, upper.y(), 1e-9);
        var center = RaylerAftermathGeometry.burst(1, 0, 0, 0);
        assertEquals(0, center.x(), 1e-9);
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
