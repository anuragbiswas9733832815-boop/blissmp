package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GoldPhaseTest {
    @Test void damageIsCancelledOnlyAfterSuccessfulPhaseSetup() {
        java.util.List<String> calls = new java.util.ArrayList<>();
        assertFalse(GoldPhase.startAndCancel(() -> { calls.add("failed setup"); return false; },
                () -> calls.add("cancel")));
        assertEquals(java.util.List.of("failed setup"), calls);
        calls.clear();
        assertTrue(GoldPhase.startAndCancel(() -> { calls.add("setup"); return true; },
                () -> calls.add("cancel")));
        assertEquals(java.util.List.of("setup", "cancel"), calls);
    }
    @Test void joiningViewerIsHiddenOnlyDuringTheSameActivePhase() {
        assertTrue(GoldPhase.shouldHideViewer(true, true, false, true));
        assertFalse(GoldPhase.shouldHideViewer(false, true, false, true));
        assertFalse(GoldPhase.shouldHideViewer(true, false, false, true));
        assertFalse(GoldPhase.shouldHideViewer(true, true, true, true));
        assertFalse(GoldPhase.shouldHideViewer(true, true, false, false));
    }
    @Test void doesNotReplaceAnOwnedOrExternalPhase() {
        assertTrue(GoldPhase.canStart(false, false));
        assertFalse(GoldPhase.canStart(true, false));
        assertFalse(GoldPhase.canStart(false, true));
        assertFalse(GoldPhase.canStart(true, true));
    }
    @Test void goldPhaseRewardUsesFiniteHealthAtTheOriginalHit() {
        assertTrue(GoldPhase.lowHealthAtHit(0));
        assertTrue(GoldPhase.lowHealthAtHit(3.999));
        assertFalse(GoldPhase.lowHealthAtHit(4));
        assertFalse(GoldPhase.lowHealthAtHit(-1));
        assertFalse(GoldPhase.lowHealthAtHit(Double.NaN));
        assertFalse(GoldPhase.lowHealthAtHit(Double.POSITIVE_INFINITY));
    }
    @Test void expiryCallbackRequiresLiveOriginalPlayerSession() {
        assertTrue(GoldPhase.mayAward(true, true, false, true));
        assertFalse(GoldPhase.mayAward(false, true, false, true));
        assertFalse(GoldPhase.mayAward(true, false, false, true));
        assertFalse(GoldPhase.mayAward(true, true, true, true));
        assertFalse(GoldPhase.mayAward(true, true, false, false));
    }
}
