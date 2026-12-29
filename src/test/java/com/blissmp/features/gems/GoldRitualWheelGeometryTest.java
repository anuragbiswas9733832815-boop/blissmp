package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GoldRitualWheelGeometryTest {
    @Test void positionsFormVerticalWheelFacingPlayer() {
        for (int i = 0; i < 7; i++) {
            var p = GoldRitualWheelGeometry.point(22, i, 3, 4);
            assertEquals(1.35, Math.sqrt(p.x() * p.x() + p.y() * p.y() + p.z() * p.z()), 1e-9);
            assertEquals(0, p.x() * 3 + p.z() * 4, 1e-9);
        }
    }
    @Test void lodgingUsesClampedSevenTickSmoothstep() {
        assertEquals(0, GoldRitualWheelGeometry.lodgeProgress(-1));
        assertEquals(1, GoldRitualWheelGeometry.lodgeProgress(3) + GoldRitualWheelGeometry.lodgeProgress(4), 1e-9);
        assertEquals(1, GoldRitualWheelGeometry.lodgeProgress(7));
        assertEquals(1, GoldRitualWheelGeometry.lodgeProgress(9));
    }
    @Test void zeroDistanceUsesStableFallbackAndTiming() {
        var first = GoldRitualWheelGeometry.point(0, 0, 0, 0);
        assertEquals(-1.35, first.x(), 1e-9);
        assertEquals(0, first.y(), 1e-9);
        var later = GoldRitualWheelGeometry.point(10, 0, 0, 0);
        assertEquals(1.35 * Math.sin(.45), later.y(), 1e-9);
    }
}
