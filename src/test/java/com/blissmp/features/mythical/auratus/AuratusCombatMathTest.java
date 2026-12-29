package com.blissmp.features.mythical.auratus;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AuratusCombatMathTest {
    @Test void graceIsBoundedAndRequiresAnActivation() {
        assertFalse(AuratusCombatMath.withinGrace(1000, 0, 500));
        assertTrue(AuratusCombatMath.withinGrace(1499, 1000, 500));
        assertFalse(AuratusCombatMath.withinGrace(1500, 1000, 500));
        assertFalse(AuratusCombatMath.withinGrace(999, 1000, 500));
        assertFalse(AuratusCombatMath.withinGrace(1001, 1000, 0));
    }

    @Test void sneakShieldExtensionStopsAtTheUpdatedBoundary() {
        assertEquals(0, AuratusCombatMath.extendShieldCooldown(0));
        assertEquals(11, AuratusCombatMath.extendShieldCooldown(1));
        assertEquals(99, AuratusCombatMath.extendShieldCooldown(89));
        assertEquals(90, AuratusCombatMath.extendShieldCooldown(90));
        assertEquals(100, AuratusCombatMath.extendShieldCooldown(100));
    }
}
