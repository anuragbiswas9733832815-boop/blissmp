package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BlackFlashGeometryTest {
    @Test void starAlternatesOuterAndInnerRadiusAndWraps() {
        double radius = 3.4;
        for (int i = 0; i < 10; i++) {
            var point = BlackFlashGeometry.point(i, radius, 20);
            assertEquals(i % 2 == 0 ? radius : radius * .42, Math.hypot(point.x(), point.y()), 1e-9);
        }
        assertEquals(BlackFlashGeometry.point(0, radius, 0), BlackFlashGeometry.point(10, radius, 0));
    }
    @Test void starExpandsAndIsCapped() {
        assertEquals(1.6, BlackFlashGeometry.radius(1), 1e-9);
        assertEquals(3.4, BlackFlashGeometry.radius(4), 1e-9);
        assertEquals(3.4, BlackFlashGeometry.radius(20), 1e-9);
    }
}
