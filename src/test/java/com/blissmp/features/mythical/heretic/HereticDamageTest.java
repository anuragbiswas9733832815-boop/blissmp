package com.blissmp.features.mythical.heretic;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class HereticDamageTest {
    @Test
    void bleedingAndGroundCritMultiplyRatherThanAdd() {
        assertEquals(1.0, HereticFeature.damageMultiplier(false, false));
        assertEquals(2.0, HereticFeature.damageMultiplier(true, false));
        assertEquals(1.5, HereticFeature.damageMultiplier(false, true));
        assertEquals(3.0, HereticFeature.damageMultiplier(true, true));
    }
}
