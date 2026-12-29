package com.blissmp.features.gems.flux;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FluxVowRulesTest {
    @Test void flowRequiresEnabledFluxVow() {
        assertTrue(FluxVowRules.active("flux", false));
        assertTrue(FluxVowRules.active("FLUX", false));
        assertFalse(FluxVowRules.active("flux", true));
        assertFalse(FluxVowRules.active("fire", false));
        assertFalse(FluxVowRules.active(null, false));
        assertEquals(60, FluxVowRules.FLOW_TICKS);
    }
}
