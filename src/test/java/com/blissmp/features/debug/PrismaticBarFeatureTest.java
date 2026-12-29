package com.blissmp.features.debug;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class PrismaticBarFeatureTest {
    @Test
    void percentRoundsToTwentyStepsAndClamps() {
        assertEquals(0, PrismaticBarFeature.barStep(-5));
        assertEquals(0, PrismaticBarFeature.barStep(2));
        assertEquals(1, PrismaticBarFeature.barStep(3));
        assertEquals(10, PrismaticBarFeature.barStep(50));
        assertEquals(20, PrismaticBarFeature.barStep(101));
    }
}
