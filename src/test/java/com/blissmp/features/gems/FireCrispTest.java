package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class FireCrispTest {
    @Test
    void particleCountsUseUpdatedRingSpacingAndMinimum() {
        assertEquals(16, FireGemFeature.crispParticleCount(0.1, 0.3));
        assertEquals(209, FireGemFeature.crispParticleCount(10.0, 0.3));
        assertEquals(314, FireGemFeature.crispParticleCount(10.0, 0.2));
    }
}
