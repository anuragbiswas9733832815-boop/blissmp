package com.blissmp.features.gems.flux;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FluxVowRulesTest {
    @Test void arrowChanceUsesFifteenPercent() {
        assertFalse(FluxVowRules.arrowProc(-1));
        assertTrue(FluxVowRules.arrowProc(0));
        assertTrue(FluxVowRules.arrowProc(14));
        assertFalse(FluxVowRules.arrowProc(15));
        assertFalse(FluxVowRules.arrowProc(99));
    }
    @Test void targetedOverdriveStaysGated() {
        assertTrue(FluxVowRules.allyOverdrive(false, false));
        assertTrue(FluxVowRules.allyOverdrive(true, true));
        assertFalse(FluxVowRules.allyOverdrive(true, false));
    }
    @Test void flowRequiresEnabledFluxVow() {
        assertTrue(FluxVowRules.active("flux", false));
        assertTrue(FluxVowRules.active("FLUX", false));
        assertFalse(FluxVowRules.active("flux", true));
        assertFalse(FluxVowRules.active("fire", false));
        assertFalse(FluxVowRules.active(null, false));
        assertEquals(60, FluxVowRules.FLOW_TICKS);
        assertEquals(120_000L, FluxVowRules.OVERDRIVE_COOLDOWN_MS);
        assertEquals(4.0, FluxVowRules.OVERDRIVE_RADIUS);
    }
}
