package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RaylerGeometryTest {
    @Test void helixHasOppositeStrands() {
        var first = RaylerGeometry.helix(3, 1);
        var second = RaylerGeometry.helix(3, 2);
        assertEquals(2.8, Math.hypot(first.x(), first.y()), 1e-9);
        assertEquals(-first.x(), second.x(), 1e-9);
        assertEquals(-first.y(), second.y(), 1e-9);
    }

    @Test void ringsUseThreeScaledGemOutlines() {
        for (int layer = 1; layer <= 3; layer++) {
            double scale = 1.6 * (.5 + layer * .17);
            var top = RaylerGeometry.ring(layer, 0, 0);
            assertEquals(0, top.x(), 1e-9);
            assertEquals(scale, top.y(), 1e-9);
            var nextVertex = RaylerGeometry.ring(layer, 1, 0);
            assertEquals(.55 * scale, nextVertex.x(), 1e-9);
            assertEquals(.45 * scale, nextVertex.y(), 1e-9);
        }
    }
}
