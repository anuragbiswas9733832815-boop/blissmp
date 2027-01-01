package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GoldFluxArrowTest {
    @Test void chargeRequiresTheOriginalAllowedAndValidAirborneArrow() {
        assertTrue(GoldFluxArrow.mayCharge(true, false, true, true, false, false, true));
        assertFalse(GoldFluxArrow.mayCharge(false, false, true, true, false, false, true));
        assertFalse(GoldFluxArrow.mayCharge(true, true, true, true, false, false, true));
        assertFalse(GoldFluxArrow.mayCharge(true, false, false, true, false, false, true));
        assertFalse(GoldFluxArrow.mayCharge(true, false, true, false, false, false, true));
        assertFalse(GoldFluxArrow.mayCharge(true, false, true, true, true, false, true));
        assertFalse(GoldFluxArrow.mayCharge(true, false, true, true, false, true, true));
        assertFalse(GoldFluxArrow.mayCharge(true, false, true, true, false, false, false));
    }
}
