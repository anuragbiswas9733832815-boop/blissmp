package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LadderGeometryTest {
    @Test void openingUsesFiveSourceRadiiAndTwentyFourSpokes() {
        for (int ring = 1; ring <= 5; ring++) {
            for (int spoke = 1; spoke <= 24; spoke++) {
                var p = LadderGeometry.opening(spoke, ring);
                assertEquals(ring * 1.2, Math.hypot(p.x(), p.z()), 1e-9);
                assertEquals(.15, p.y(), 1e-9);
            }
        }
        assertThrows(IllegalArgumentException.class, () -> LadderGeometry.opening(0, 1));
        assertThrows(IllegalArgumentException.class, () -> LadderGeometry.opening(1, 6));
    }
    @Test void ongoingColumnUsesSourceRadiusHeightAndCadence() {
        for (int tick = -1; tick <= 62; tick++)
            assertEquals(tick > 0 && tick <= 60 && tick % 2 == 0, LadderGeometry.columnPulse(tick));
        var north = LadderGeometry.column(0, 0);
        assertEquals(1.8, north.x(), 1e-9); assertEquals(0, north.z(), 1e-9);
        var east = LadderGeometry.column(Math.PI / 2, 6);
        assertEquals(0, east.x(), 1e-9); assertEquals(1.8, east.z(), 1e-9); assertEquals(6, east.y(), 1e-9);
        assertThrows(IllegalArgumentException.class, () -> LadderGeometry.column(Double.NaN, 3));
        assertThrows(IllegalArgumentException.class, () -> LadderGeometry.column(0, -1));
        assertThrows(IllegalArgumentException.class, () -> LadderGeometry.column(0, 6.1));
    }
    @Test void followingRequiresSuccessfulUnredirectedTeleport() {
        assertTrue(LadderGeometry.followConfirmed(true, true, .01));
        assertFalse(LadderGeometry.followConfirmed(false, true, 0));
        assertFalse(LadderGeometry.followConfirmed(true, false, 0));
        assertFalse(LadderGeometry.followConfirmed(true, true, .011));
        assertFalse(LadderGeometry.followConfirmed(true, true, Double.NaN));
        assertFalse(LadderGeometry.followConfirmed(true, true, -1));
    }
}
