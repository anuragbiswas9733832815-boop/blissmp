package com.blissmp.features.gems.flux;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class VowGroundRulesTest {
    @Test void chargeAndRadiusStayWithinBounds() {
        assertEquals(0, VowGroundRules.charge(-1));
        assertEquals(0, VowGroundRules.charge(Double.NaN));
        assertEquals(0, VowGroundRules.charge(Double.POSITIVE_INFINITY));
        assertEquals(100, VowGroundRules.charge(120));
        assertEquals(0, VowGroundRules.radius(19.9));
        assertEquals(1, VowGroundRules.radius(20));
        assertEquals(5, VowGroundRules.radius(101));
        assertEquals(30_000L, VowGroundRules.COOLDOWN_MS);
    }
    @Test void reservationRequiresAvailableFiniteCharge() {
        assertTrue(VowGroundRules.canReserve(120, 100));
        assertTrue(VowGroundRules.canReserve(50, 50));
        assertFalse(VowGroundRules.canReserve(49, 50));
        assertFalse(VowGroundRules.canReserve(100, 0));
        assertFalse(VowGroundRules.canReserve(Double.NaN, 50));
        assertFalse(VowGroundRules.canReserve(200, 101));
    }
    @Test void damageUsesBukkitHealthUnits() {
        assertEquals(10, VowGroundRules.damage(100, 20), 1e-9);
        assertEquals(5, VowGroundRules.damage(50, 20), 1e-9);
        assertEquals(0, VowGroundRules.damage(50, Double.NaN));
        assertEquals(0, VowGroundRules.damage(-5, 20));
    }
}
