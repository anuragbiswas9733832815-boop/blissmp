package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GoldRitualCrownGeometryTest {
    @Test void sevenFragmentsOrbitAtSourceRadiusWithBoundedBob() {
        for (int i = 0; i < 7; i++) {
            var p = GoldRitualCrownGeometry.point(120, i);
            assertEquals(.48, Math.hypot(p.x(), p.z()), 1e-9);
            assertTrue(p.y() >= .395 && p.y() <= .445);
            double length = Math.sqrt(Math.pow(GoldRitualCrownGeometry.axis(i, 0), 2)
                    + Math.pow(GoldRitualCrownGeometry.axis(i, 1), 2)
                    + Math.pow(GoldRitualCrownGeometry.axis(i, 2), 2));
            assertTrue(length > 0);
        }
    }
    @Test void rotationAndFirstFragmentFollowSourceTiming() {
        var p = GoldRitualCrownGeometry.point(0, 0);
        assertEquals(.48, p.x(), 1e-9);
        assertEquals(.42, p.y(), 1e-9);
        assertEquals(0, p.z(), 1e-9);
        assertEquals(.68, GoldRitualCrownGeometry.rotation(10, 0), 1e-9);
        assertEquals(1.4, GoldRitualCrownGeometry.rotation(0, 1), 1e-9);
    }
}
