package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LifeConsumeRulesTest {
    @Test void commitRequiresAllPostEventChecks() {
        assertTrue(LifeConsumeRules.commit(true, false, true, true, true, true, true));
        assertFalse(LifeConsumeRules.commit(false, false, true, true, true, true, true));
        assertFalse(LifeConsumeRules.commit(true, true, true, true, true, true, true));
        assertFalse(LifeConsumeRules.commit(true, false, false, true, true, true, true));
        assertFalse(LifeConsumeRules.commit(true, false, true, false, true, true, true));
        assertFalse(LifeConsumeRules.commit(true, false, true, true, false, true, true));
        assertFalse(LifeConsumeRules.commit(true, false, true, true, true, false, true));
        assertFalse(LifeConsumeRules.commit(true, false, true, true, true, true, false));
    }

    @Test void saturationUsesBothTierChecksInSourceOrderAndClamps() {
        assertEquals(6f, LifeConsumeRules.saturation(4f, true, false));
        assertEquals(8f, LifeConsumeRules.saturation(4f, false, true));
        assertEquals(12f, LifeConsumeRules.saturation(4f, true, true));
        assertEquals(20f, LifeConsumeRules.saturation(19f, true, true));
        assertEquals(0f, LifeConsumeRules.saturation(-1f, true, false));
        assertTrue(Float.isNaN(LifeConsumeRules.saturation(Float.NaN, true, false)));
        assertTrue(Float.isNaN(LifeConsumeRules.saturation(Float.POSITIVE_INFINITY, true, true)));
    }
}
