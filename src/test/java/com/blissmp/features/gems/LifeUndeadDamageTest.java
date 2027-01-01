package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LifeUndeadDamageTest {
    @Test void sourceTierMultipliersAndPrecedence() {
        assertEquals(15, LifeUndeadDamage.calculate(10, 1, 1));
        assertEquals(20, LifeUndeadDamage.calculate(10, 2, 1));
        assertEquals(20, LifeUndeadDamage.calculate(10, 2, 2));
        assertTrue(Double.isNaN(LifeUndeadDamage.calculate(10, 0, 0)));
    }

    @Test void rejectsInvalidOrOverflowingDamage() {
        assertTrue(Double.isNaN(LifeUndeadDamage.calculate(-1, 2, 2)));
        assertTrue(Double.isNaN(LifeUndeadDamage.calculate(Double.NaN, 2, 2)));
        assertTrue(Double.isNaN(LifeUndeadDamage.calculate(Double.POSITIVE_INFINITY, 1, 1)));
        assertTrue(Double.isNaN(LifeUndeadDamage.calculate(Double.MAX_VALUE, 2, 2)));
        assertEquals(0, LifeUndeadDamage.calculate(0, 2, 2));
    }
}
