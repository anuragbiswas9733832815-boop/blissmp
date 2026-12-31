package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BlackFlashGeometryTest {
    @Test void horizontalDirectionUsesSourceFallbackAndNormalization() {
        assertEquals(new BlackFlashGeometry.Point(0, 1), BlackFlashGeometry.forward(.01, .01));
        var forward = BlackFlashGeometry.forward(3, 4);
        assertEquals(.6, forward.x(), 1e-9);
        assertEquals(.8, forward.y(), 1e-9);
        assertEquals(-1, BlackFlashGeometry.forward(-.05, 0).x(), 1e-9);
    }
    @Test void starAlternatesOuterAndInnerRadiusAndWraps() {
        double radius = 3.4;
        for (int i = 0; i < 10; i++) {
            var point = BlackFlashGeometry.point(i, radius, 20);
            assertEquals(i % 2 == 0 ? radius : radius * .42, Math.hypot(point.x(), point.y()), 1e-9);
        }
        assertEquals(BlackFlashGeometry.point(0, radius, 0), BlackFlashGeometry.point(10, radius, 0));
    }
    @Test void risingTrailsAndSideStreaksMatchSource() {
        var point = BlackFlashGeometry.risingTrail(8, 1, 1);
        double growth = 1 - .04;
        assertEquals(Math.cos(Math.toRadians(75)) * growth * 3.2, point.x(), 1e-9);
        assertEquals(Math.sin(Math.toRadians(growth * 140)) * 4.5 - 1, point.y(), 1e-9);
        assertEquals(Math.sin(Math.toRadians(75)) * growth * 3.2, point.z(), 1e-9);
        assertEquals(8.8, BlackFlashGeometry.sideTrailDistance(8, false), 1e-9);
        assertEquals(.6, BlackFlashGeometry.sideTrailDistance(1, true), 1e-9);
        assertThrows(IllegalArgumentException.class, () -> BlackFlashGeometry.risingTrail(9, 1, 1));
        assertThrows(IllegalArgumentException.class, () -> BlackFlashGeometry.risingTrail(1, 7, 1));
        assertThrows(IllegalArgumentException.class, () -> BlackFlashGeometry.sideTrailDistance(0, false));
    }
    @Test void starExpandsAndIsCapped() {
        assertEquals(1.6, BlackFlashGeometry.radius(1), 1e-9);
        assertEquals(3.4, BlackFlashGeometry.radius(4), 1e-9);
        assertEquals(3.4, BlackFlashGeometry.radius(20), 1e-9);
    }
}
