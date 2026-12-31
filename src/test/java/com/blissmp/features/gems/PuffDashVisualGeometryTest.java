package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PuffDashVisualGeometryTest {
    @Test void landingDirectionsUseTwentyAlternatingSourceAngles() {
        for (int i = 0; i < 20; i++) {
            var d = PuffDashVisualGeometry.landingDirection(i);
            double angle = Math.toRadians(i * 18 + (i % 2) * 9);
            assertEquals(Math.cos(angle), d.x(), 1e-9);
            assertEquals(Math.sin(angle), d.z(), 1e-9);
            assertEquals(i % 2 == 0, PuffDashVisualGeometry.cloudDirection(i));
        }
        assertFalse(PuffDashVisualGeometry.cloudDirection(-1));
        assertFalse(PuffDashVisualGeometry.cloudDirection(20));
        assertThrows(IllegalArgumentException.class, () -> PuffDashVisualGeometry.landingDirection(20));
    }
}
