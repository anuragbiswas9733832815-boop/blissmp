package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GoldFireArrowTest {
    @Test void deferredIgnitionRequiresTheSameLiveAirborneArrowAndAllowedEvent() {
        assertTrue(GoldFireArrow.mayIgnite(true, false, true, true, false, false, true));
        assertFalse(GoldFireArrow.mayIgnite(false, false, true, true, false, false, true));
        assertFalse(GoldFireArrow.mayIgnite(true, true, true, true, false, false, true));
        assertFalse(GoldFireArrow.mayIgnite(true, false, false, true, false, false, true));
        assertFalse(GoldFireArrow.mayIgnite(true, false, true, false, false, false, true));
        assertFalse(GoldFireArrow.mayIgnite(true, false, true, true, true, false, true));
        assertFalse(GoldFireArrow.mayIgnite(true, false, true, true, false, true, true));
        assertFalse(GoldFireArrow.mayIgnite(true, false, true, true, false, false, false));
    }
}
