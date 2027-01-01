package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GoldTestSkyTest {
    @Test void previewPositionMustBeFiniteInHeightAndLoaded() {
        assertTrue(GoldTestSky.validPosition(0, -64, 0, -64, 320, true));
        assertTrue(GoldTestSky.validPosition(0, 319.99, 0, -64, 320, true));
        assertFalse(GoldTestSky.validPosition(0, -64.01, 0, -64, 320, true));
        assertFalse(GoldTestSky.validPosition(0, 320, 0, -64, 320, true));
        assertFalse(GoldTestSky.validPosition(0, 80, 0, -64, 320, false));
        assertFalse(GoldTestSky.validPosition(Double.NaN, 80, 0, -64, 320, true));
        assertFalse(GoldTestSky.validPosition(0, Double.POSITIVE_INFINITY, 0, -64, 320, true));
        assertFalse(GoldTestSky.validPosition(0, 80, Double.NEGATIVE_INFINITY, -64, 320, true));
    }
    @Test void durationIsBoundedAndHonoursLegacyOverride() {
        assertEquals(200, GoldTestSky.durationTicks(null, 10));
        assertEquals(40, GoldTestSky.durationTicks(2, 10));
        assertEquals(20, GoldTestSky.durationTicks(-1, 10));
        assertEquals(1200, GoldTestSky.durationTicks(1e300, 10));
        assertEquals(200, GoldTestSky.durationTicks(Double.NaN, 1));
        assertEquals(200, GoldTestSky.durationTicks(null, Double.POSITIVE_INFINITY));
        assertEquals(30, GoldTestSky.durationTicks("invalid", 1.5));
    }
}
