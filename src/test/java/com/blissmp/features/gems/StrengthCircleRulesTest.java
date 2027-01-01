package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class StrengthCircleRulesTest {
    @Test void followsSourceSpacingForEachParticleLevel() {
        assertEquals(62, StrengthCircleRules.samples(1, "default"));
        assertEquals(41, StrengthCircleRules.samples(1, "less"));
        assertEquals(12, StrengthCircleRules.samples(1, "none"));
        assertEquals(62, StrengthCircleRules.samples(1, "exp"));
        assertEquals(0, StrengthCircleRules.samples(1, "unknown"));
        assertEquals(0, StrengthCircleRules.samples(1, null));
    }

    @Test void rejectsInvalidAndOversizedRadii() {
        assertEquals(0, StrengthCircleRules.samples(0, "default"));
        assertEquals(0, StrengthCircleRules.samples(-1, "default"));
        assertEquals(0, StrengthCircleRules.samples(Double.NaN, "default"));
        assertEquals(0, StrengthCircleRules.samples(Double.POSITIVE_INFINITY, "default"));
        assertEquals(0, StrengthCircleRules.samples(16.01, "default"));
        assertEquals(1005, StrengthCircleRules.samples(16, "default"));
    }
}
