package com.blissmp.features.mythical.heretic;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class HereticDamageTest {
    @Test
    void bleedingAndGroundCritMultiplyRatherThanAdd() {
        assertEquals(1.0, HereticCombat.damageMultiplier(false, false));
        assertEquals(2.0, HereticCombat.damageMultiplier(true, false));
        assertEquals(1.5, HereticCombat.damageMultiplier(false, true));
        assertEquals(3.0, HereticCombat.damageMultiplier(true, true));
    }
}
