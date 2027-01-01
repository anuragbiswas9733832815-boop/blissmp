package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GoldLifeParticlesTest {
    @Test void renderingRequiresEnabledAllowedLiveTargetInLoadedOriginalWorld() {
        assertTrue(GoldLifeParticles.eligible(true, false, true, false, true, true));
        assertFalse(GoldLifeParticles.eligible(false, false, true, false, true, true));
        assertFalse(GoldLifeParticles.eligible(true, true, true, false, true, true));
        assertFalse(GoldLifeParticles.eligible(true, false, false, false, true, true));
        assertFalse(GoldLifeParticles.eligible(true, false, true, true, true, true));
        assertFalse(GoldLifeParticles.eligible(true, false, true, false, false, true));
        assertFalse(GoldLifeParticles.eligible(true, false, true, false, true, false));
    }
}
