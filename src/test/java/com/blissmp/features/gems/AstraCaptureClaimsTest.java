package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class AstraCaptureClaimsTest {
    @Test void sharedClaimsRejectReentrancyAndKeepUncertainOutcomesLocked() {
        var claims = new AstraCaptureClaims();
        UUID owner = UUID.randomUUID();
        Object token = claims.begin(owner);
        assertNotNull(token);
        assertTrue(claims.blocked(owner));
        assertNull(claims.begin(owner));
        assertFalse(claims.uncertain(owner, new Object()));
        assertTrue(claims.uncertain(owner, token));
        assertTrue(claims.review(owner));
        assertTrue(claims.busy(owner));
        assertFalse(claims.clearReview(owner));
        claims.finish(owner, new Object());
        assertTrue(claims.busy(owner));
        claims.finish(owner, token);
        assertFalse(claims.busy(owner));
        assertTrue(claims.blocked(owner));
        assertNull(claims.begin(owner));
        assertTrue(claims.clearReview(owner));
        assertFalse(claims.blocked(owner));
        assertFalse(claims.clearReview(owner));
    }

    @Test void staleTokensCannotFinishNewClaimsAndCapacityIsBounded() {
        var claims = new AstraCaptureClaims();
        UUID owner = UUID.randomUUID();
        Object first = claims.begin(owner);
        claims.finish(owner, first);
        Object second = claims.begin(owner);
        assertNotSame(first, second);
        claims.finish(owner, first);
        assertFalse(claims.uncertain(owner, first));
        assertTrue(claims.busy(owner));
        for (int i = 1; i < AstraCaptureClaims.MAX_OWNERS; i++) assertNotNull(claims.begin(UUID.randomUUID()));
        UUID extra = UUID.randomUUID();
        assertNull(claims.begin(extra));
        claims.finish(owner, second);
        assertNotNull(claims.begin(extra));
    }
}
