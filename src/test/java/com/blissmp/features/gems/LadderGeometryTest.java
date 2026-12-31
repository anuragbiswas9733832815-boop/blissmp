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
    @Test void followingRequiresSuccessfulUnredirectedTeleport() {
        assertTrue(LadderGeometry.followConfirmed(true, true, .01));
        assertFalse(LadderGeometry.followConfirmed(false, true, 0));
        assertFalse(LadderGeometry.followConfirmed(true, false, 0));
        assertFalse(LadderGeometry.followConfirmed(true, true, .011));
        assertFalse(LadderGeometry.followConfirmed(true, true, Double.NaN));
        assertFalse(LadderGeometry.followConfirmed(true, true, -1));
    }
}
