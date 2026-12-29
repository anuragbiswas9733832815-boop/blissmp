package com.blissmp.features.vows;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class PinityVowFeatureTest {
    @Test
    void triplesLevelsAndDurationsWithSafeBounds() {
        assertEquals(2, PinityVowFeature.scaledAmplifier(0));
        assertEquals(5, PinityVowFeature.scaledAmplifier(1));
        assertEquals(254, PinityVowFeature.scaledAmplifier(100));
        assertEquals(600, PinityVowFeature.scaledDuration(200));
        assertEquals(-1, PinityVowFeature.scaledDuration(-1));
        assertEquals(Integer.MAX_VALUE, PinityVowFeature.scaledDuration(Integer.MAX_VALUE));
    }
}
