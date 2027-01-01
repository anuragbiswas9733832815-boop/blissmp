package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GoldFireIgnitionTest {
    @Test void ignitionRequiresAnEnabledListenerAllowedEventAndLiveTargetInOriginalWorld() {
        assertTrue(GoldFireIgnition.mayIgnite(true, false, true, false, true));
        assertFalse(GoldFireIgnition.mayIgnite(false, false, true, false, true));
        assertFalse(GoldFireIgnition.mayIgnite(true, true, true, false, true));
        assertFalse(GoldFireIgnition.mayIgnite(true, false, false, false, true));
        assertFalse(GoldFireIgnition.mayIgnite(true, false, true, true, true));
        assertFalse(GoldFireIgnition.mayIgnite(true, false, true, false, false));
    }
    @Test void ignitionNeverShortensExistingFire() {
        assertEquals(80, GoldFireIgnition.fireTicks(-20));
        assertEquals(80, GoldFireIgnition.fireTicks(0));
        assertEquals(80, GoldFireIgnition.fireTicks(80));
        assertEquals(160, GoldFireIgnition.fireTicks(160));
    }
}
