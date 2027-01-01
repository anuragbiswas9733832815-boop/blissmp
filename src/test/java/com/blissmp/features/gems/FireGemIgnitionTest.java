package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FireGemIgnitionTest {
    @Test void onlyEnabledAllowedEventsIgniteLiveEntitiesInTheirOriginalWorld() {
        assertTrue(FireGemIgnition.mayIgnite(true, false, true, false, true));
        assertFalse(FireGemIgnition.mayIgnite(false, false, true, false, true));
        assertFalse(FireGemIgnition.mayIgnite(true, true, true, false, true));
        assertFalse(FireGemIgnition.mayIgnite(true, false, false, false, true));
        assertFalse(FireGemIgnition.mayIgnite(true, false, true, true, true));
        assertFalse(FireGemIgnition.mayIgnite(true, false, true, false, false));
    }
}
