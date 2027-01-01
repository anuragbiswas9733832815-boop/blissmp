package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LifeVortexFlagClaimsTest {
    @Test void doesNotClearFlagsBeforeTheyWereClaimedOrWhenAlreadyOccupied() {
        var claims = new LifeVortexFlagClaims();
        assertFalse(claims.clearOwner(true));
        assertFalse(claims.clearGlobal(true));
        assertFalse(claims.claimOwner(true));
        assertFalse(claims.claimGlobal(true));
        assertFalse(claims.clearOwner(true));
        assertFalse(claims.clearGlobal(true));
    }

    @Test void cleanupOnlyClearsClaimedFlagsStillTrue() {
        var claims = new LifeVortexFlagClaims();
        assertTrue(claims.claimOwner(false));
        assertFalse(claims.claimOwner(false));
        assertTrue(claims.clearOwner(true));
        assertFalse(claims.clearOwner(false));
        assertFalse(claims.clearOwner(null));
        assertFalse(claims.clearGlobal(true));
        assertTrue(claims.claimGlobal(false));
        assertFalse(claims.claimGlobal(false));
        assertTrue(claims.clearGlobal(true));
        assertFalse(claims.clearGlobal("true"));
        assertFalse(claims.clearGlobal(null));
    }
}
