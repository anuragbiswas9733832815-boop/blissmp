package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class GoldTestSkyTest {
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
