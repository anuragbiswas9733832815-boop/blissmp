package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class WrathVisualGeometryTest {
    @Test void sourceTimingsAreBounded() {
        assertFalse(WrathVisualGeometry.chime(3));
        assertTrue(WrathVisualGeometry.chime(4));
        assertTrue(WrathVisualGeometry.chime(12));
        assertFalse(WrathVisualGeometry.chime(16));
        assertFalse(WrathVisualGeometry.spiral(12));
        assertTrue(WrathVisualGeometry.spiral(13));
        assertTrue(WrathVisualGeometry.spiral(20));
        assertFalse(WrathVisualGeometry.spiral(21));
        for (int tick = 1; tick <= 40; tick++)
            assertEquals(tick == 1 || tick == 9 || tick == 17 || tick == 25 || tick == 33,
                    WrathVisualGeometry.aftermathPulse(tick));
        assertFalse(WrathVisualGeometry.aftermathPulse(41));
    }
    @Test void spiralShrinksAndAshRaysStayInSourceBounds() {
        var first = WrathVisualGeometry.spiralPoint(1, 1, 1);
        assertNotNull(first);
        assertEquals(6.4, Math.hypot(first.x(), first.z()), 1e-9);
        assertNull(WrathVisualGeometry.spiralPoint(9, 1, 10));
        for (int ray = 1; ray <= 10; ray++) for (int step = 1; step <= 13; step++) {
            var p = WrathVisualGeometry.aftermathPoint(ray, step);
            assertEquals(1.2 + step * .62, Math.hypot(p.x(), p.z()), 1e-9);
        }
    }
}
