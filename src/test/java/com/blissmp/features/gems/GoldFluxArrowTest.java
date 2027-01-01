package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GoldFluxArrowTest {
    @Test void impactInvalidatesOnlyThePendingClaimAndStaleTasksCannotClaimAgain() {
        GoldFluxArrow.Pending pending = new GoldFluxArrow.Pending();
        java.util.UUID a = java.util.UUID.randomUUID(), b = java.util.UUID.randomUUID();
        Object first = pending.begin(a), other = pending.begin(b);
        assertNotNull(first);
        assertNotNull(other);
        assertNull(pending.begin(a));
        pending.discard(a);
        Object replacement = pending.begin(a);
        assertNotNull(replacement);
        assertFalse(pending.finish(a, first));
        assertTrue(pending.finish(a, replacement));
        assertTrue(pending.finish(b, other));
        assertFalse(pending.finish(b, other));
    }

    @Test void pendingClaimsAreBoundedAndCanBeCleared() {
        GoldFluxArrow.Pending pending = new GoldFluxArrow.Pending();
        assertNull(pending.begin(null));
        for (int i = 0; i < GoldFluxArrow.MAX_PENDING; i++) {
            assertNotNull(pending.begin(new java.util.UUID(0, i)));
        }
        assertNull(pending.begin(java.util.UUID.randomUUID()));
        pending.clear();
        assertNotNull(pending.begin(java.util.UUID.randomUUID()));
    }

    @Test void chargeRequiresTheOriginalAllowedAndValidAirborneArrow() {
        assertTrue(GoldFluxArrow.mayCharge(true, false, true, true, false, false, true));
        assertFalse(GoldFluxArrow.mayCharge(false, false, true, true, false, false, true));
        assertFalse(GoldFluxArrow.mayCharge(true, true, true, true, false, false, true));
        assertFalse(GoldFluxArrow.mayCharge(true, false, false, true, false, false, true));
        assertFalse(GoldFluxArrow.mayCharge(true, false, true, false, false, false, true));
        assertFalse(GoldFluxArrow.mayCharge(true, false, true, true, true, false, true));
        assertFalse(GoldFluxArrow.mayCharge(true, false, true, true, false, true, true));
        assertFalse(GoldFluxArrow.mayCharge(true, false, true, true, false, false, false));
    }
}
