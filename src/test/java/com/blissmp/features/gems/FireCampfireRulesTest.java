package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FireCampfireRulesTest {
    @Test void timerOnlyOwnsItsExactSession() {
        assertTrue(FireCampfireRules.ownsSession(true, true));
        assertFalse(FireCampfireRules.ownsSession(false, true));
        assertFalse(FireCampfireRules.ownsSession(true, false));
        assertFalse(FireCampfireRules.ownsSession(false, false));
    }
    @Test void campMustStillExistInLoadedChunkWithValidStand() {
        assertTrue(FireCampfireRules.present(true, true, true));
        assertFalse(FireCampfireRules.present(false, true, true));
        assertFalse(FireCampfireRules.present(true, false, true));
        assertFalse(FireCampfireRules.present(true, true, false));
    }
}
