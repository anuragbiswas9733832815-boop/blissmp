package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PuffGroupParticleRulesTest {
    @Test void matchesSourceDensityAndSmokeSettings() {
        assertEquals(31, PuffGroupParticleRules.count(.5, "default"));
        assertEquals(20, PuffGroupParticleRules.count(.5, "less"));
        assertEquals(6, PuffGroupParticleRules.count(.5, "none"));
        assertEquals(0, PuffGroupParticleRules.count(.5, "unset"));
        assertEquals(0, PuffGroupParticleRules.count(0, "default"));
        assertTrue(PuffGroupParticleRules.smoke("default"));
        assertFalse(PuffGroupParticleRules.smoke("less"));
        assertFalse(PuffGroupParticleRules.smoke("none"));
    }
}
