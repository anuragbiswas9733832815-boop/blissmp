package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GoldRitualWheelGeometryTest {
    @Test void switchingAwayFromCoreInterruptsOnlyAnUncancelledActiveWheel() {
        assertTrue(GoldRitualWheelGeometry.interruptHeldChange(true, false, false));
        assertFalse(GoldRitualWheelGeometry.interruptHeldChange(false, false, false));
        assertFalse(GoldRitualWheelGeometry.interruptHeldChange(true, true, false));
        assertFalse(GoldRitualWheelGeometry.interruptHeldChange(true, false, true));
    }
    @Test void displayLodgingRequiresOwnNearbyWaitingWheelAndCore() {
        assertTrue(GoldRitualWheelGeometry.canLodgeDisplay(true, true, true, true, true, 5.5 * 5.5));
        assertFalse(GoldRitualWheelGeometry.canLodgeDisplay(false, true, true, true, true, 0));
        assertFalse(GoldRitualWheelGeometry.canLodgeDisplay(true, false, true, true, true, 0));
        assertFalse(GoldRitualWheelGeometry.canLodgeDisplay(true, true, false, true, true, 0));
        assertFalse(GoldRitualWheelGeometry.canLodgeDisplay(true, true, true, false, true, 0));
        assertFalse(GoldRitualWheelGeometry.canLodgeDisplay(true, true, true, true, false, 0));
        assertFalse(GoldRitualWheelGeometry.canLodgeDisplay(true, true, true, true, true, 30.251));
        assertFalse(GoldRitualWheelGeometry.canLodgeDisplay(true, true, true, true, true, -1));
        assertFalse(GoldRitualWheelGeometry.canLodgeDisplay(true, true, true, true, true, Double.NaN));
    }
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
