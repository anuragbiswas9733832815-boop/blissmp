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
        assertTrue(WrathVisualGeometry.spiral(21));
        assertFalse(WrathVisualGeometry.spiral(22));
        assertFalse(WrathVisualGeometry.scatter(0));
        assertTrue(WrathVisualGeometry.scatter(1));
        assertTrue(WrathVisualGeometry.scatter(12));
        assertFalse(WrathVisualGeometry.scatter(13));
        for (int tick = 1; tick <= 40; tick++)
            assertEquals(tick == 1 || tick == 9 || tick == 17 || tick == 25 || tick == 33,
                    WrathVisualGeometry.aftermathPulse(tick));
        assertFalse(WrathVisualGeometry.aftermathPulse(41));
    }
    @Test void scatterUsesUniformDiskRadius() {
        var center = WrathVisualGeometry.disk(0, 0, 10);
        assertEquals(0, Math.hypot(center.x(), center.z()), 1e-9);
        var halfwayArea = WrathVisualGeometry.disk(Math.PI / 2, .25, 10);
        assertEquals(5, Math.hypot(halfwayArea.x(), halfwayArea.z()), 1e-9);
        assertEquals(5, halfwayArea.z(), 1e-9);
    }
    @Test void burstNormalizesDirectionAndScalesRadius() {
        var p = WrathVisualGeometry.burstPoint(3, 4, 0, 2);
        assertEquals(1.2, p.x(), 1e-9);
        assertEquals(1.6, p.y(), 1e-9);
        assertEquals(0, p.z(), 1e-9);
        assertEquals(new WrathVisualGeometry.Point3(0, 0, 0),
                WrathVisualGeometry.burstPoint(0, 0, 0, 2));
    }
    @Test void spiralShrinksAndAshRaysStayInSourceBounds() {
        var first = WrathVisualGeometry.spiralPoint(1, 1, 1);
        assertNotNull(first);
        assertEquals(6.4, Math.hypot(first.x(), first.z()), 1e-9);
        assertNull(WrathVisualGeometry.spiralPoint(9, 1, 10));
        for (int ray = 1; ray <= 10; ray++) for (int step = 1; step <= 13; step++) {
            for (double jitter : new double[] {-12, 0, 12}) {
                var p = WrathVisualGeometry.aftermathPoint(ray, step, jitter, 0);
                var extra = WrathVisualGeometry.aftermathPoint(ray, step, jitter, .3);
                assertEquals(1.2 + step * .62, Math.hypot(p.x(), p.z()), 1e-9);
                assertEquals(1.5 + step * .62, Math.hypot(extra.x(), extra.z()), 1e-9);
                assertEquals(0, p.x() * extra.z() - p.z() * extra.x(), 1e-9);
            }
        }
    }
}
