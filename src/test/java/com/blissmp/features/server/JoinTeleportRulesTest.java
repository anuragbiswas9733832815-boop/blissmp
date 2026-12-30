package com.blissmp.features.server;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class JoinTeleportRulesTest {
    @Test void allowsSourceCoordinatesOnlyWithinWorldHeight() {
        assertTrue(JoinTeleportRules.validCoordinates(691.5, 244, 298.5, -64, 320));
        assertFalse(JoinTeleportRules.validCoordinates(691.5, 244, 298.5, -64, 128));
        assertTrue(JoinTeleportRules.validCoordinates(0, -64, 0, -64, 320));
        assertFalse(JoinTeleportRules.validCoordinates(0, 320, 0, -64, 320));
    }

    @Test void rejectsNonFiniteAndExtremeCoordinates() {
        assertFalse(JoinTeleportRules.validCoordinates(Double.NaN, 100, 0, -64, 320));
        assertFalse(JoinTeleportRules.validCoordinates(0, Double.POSITIVE_INFINITY, 0, -64, 320));
        assertFalse(JoinTeleportRules.validCoordinates(30_000_000, 100, 0, -64, 320));
    }
}
