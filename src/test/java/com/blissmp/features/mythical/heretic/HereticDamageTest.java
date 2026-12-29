package com.blissmp.features.mythical.heretic;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class HereticDamageTest {
    @Test
    void hardeningRollUsesUpdatedSixtyFortySplit() {
        assertEquals(12.0, HereticCombat.hardeningCap(1));
        assertEquals(12.0, HereticCombat.hardeningCap(60));
        assertEquals(14.0, HereticCombat.hardeningCap(61));
        assertEquals(14.0, HereticCombat.hardeningCap(100));
    }

    @Test
    void bleedingAndGroundCritMultiplyRatherThanAdd() {
        assertEquals(1.0, HereticCombat.damageMultiplier(false, false));
        assertEquals(2.0, HereticCombat.damageMultiplier(true, false));
        assertEquals(1.5, HereticCombat.damageMultiplier(false, true));
        assertEquals(3.0, HereticCombat.damageMultiplier(true, true));
    }
}
