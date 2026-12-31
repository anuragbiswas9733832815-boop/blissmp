package com.blissmp.features.gems;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.Test;

class PuffFallRulesTest {
    @Test void noArtificialCreditForZeroOrTinyDamage() {
        assertEquals(0, PuffFallRules.progress(0));
        assertEquals(0, PuffFallRules.progress(-1));
        assertEquals(0, PuffFallRules.progress(0.49));
        assertEquals(1, PuffFallRules.progress(0.5));
        assertEquals(4, PuffFallRules.progress(3.5));
    }

    @Test void handlesInvalidAndLargeValues() {
        assertEquals(0, PuffFallRules.progress(Double.NaN));
        assertEquals(0, PuffFallRules.progress(Double.POSITIVE_INFINITY));
        assertEquals(Integer.MAX_VALUE, PuffFallRules.progress(1e20));
    }
}
