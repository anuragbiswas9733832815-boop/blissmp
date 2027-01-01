package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GoldFluxArrowTest {
    @Test void impactInvalidatesOnlyThePendingClaimAndStaleTasksCannotClaimAgain() {
        GoldArrowPending pending = new GoldArrowPending();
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

    @Test void separatePendingSetsDoNotEraseAnotherEffect() {
        GoldArrowPending fire = new GoldArrowPending(), flux = new GoldArrowPending();
        java.util.UUID id = java.util.UUID.randomUUID();
        Object fireToken = fire.begin(id), fluxToken = flux.begin(id);
        fire.discard(id);
        assertFalse(fire.finish(id, fireToken));
        assertTrue(flux.finish(id, fluxToken));
    }

    @Test void pendingClaimsAreBoundedAndCanBeCleared() {
        GoldArrowPending pending = new GoldArrowPending();
        assertNull(pending.begin(null));
        for (int i = 0; i < GoldArrowPending.MAX_PENDING; i++) {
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
