package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GoldFireIgnitionTest {
    @Test void ignitionRequiresAnAllowedEventAndLiveTargetInOriginalWorld() {
        assertTrue(GoldFireIgnition.mayIgnite(false, true, false, true));
        assertFalse(GoldFireIgnition.mayIgnite(true, true, false, true));
        assertFalse(GoldFireIgnition.mayIgnite(false, false, false, true));
        assertFalse(GoldFireIgnition.mayIgnite(false, true, true, true));
        assertFalse(GoldFireIgnition.mayIgnite(false, true, false, false));
    }
}
