package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GoldPhaseTest {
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
    @Test void expiryCallbackRequiresLiveOriginalPlayerSession() {
        assertTrue(GoldPhase.mayAward(true, true, false, true));
        assertFalse(GoldPhase.mayAward(false, true, false, true));
        assertFalse(GoldPhase.mayAward(true, false, false, true));
        assertFalse(GoldPhase.mayAward(true, true, true, true));
        assertFalse(GoldPhase.mayAward(true, true, false, false));
    }
}
