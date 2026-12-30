package com.blissmp.features.server;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SpawnTeleportRulesTest {
    @Test void countdownRequiresSameWorldAndMovementWithinPointOneBlock() {
        assertFalse(SpawnTeleportRules.moved(true, 0.01));
        assertTrue(SpawnTeleportRules.moved(true, 0.01001));
        assertTrue(SpawnTeleportRules.moved(false, 0));
        assertTrue(SpawnTeleportRules.moved(true, Double.NaN));
    }

    @Test void onlyNearbyDestinationsCountAsReachingSpawn() {
        assertTrue(SpawnTeleportRules.reachedDestination(true, 0.25));
        assertFalse(SpawnTeleportRules.reachedDestination(true, 0.251));
        assertFalse(SpawnTeleportRules.reachedDestination(false, 0));
        assertFalse(SpawnTeleportRules.reachedDestination(true, Double.NaN));
    }
}
