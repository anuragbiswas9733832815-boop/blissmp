package com.blissmp.features.mythical.auratus;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class AuratusPassiveMathTest {
    @Test void mendClampsAtZero() {
        assertEquals(7, AuratusPassiveMath.mendedDamage(10, 3));
        assertEquals(0, AuratusPassiveMath.mendedDamage(1, 3));
        assertEquals(10, AuratusPassiveMath.mendedDamage(10, -2));
    }

    @Test void graspUsesSkriptUnitChance() {
        assertEquals(0, AuratusPassiveMath.graspDamage(1, 10, 0.95));
        assertEquals(1, AuratusPassiveMath.graspDamage(1, 10, 0.5));
        assertEquals(9, AuratusPassiveMath.graspDamage(10, 10, 0));
        assertEquals(0, AuratusPassiveMath.graspDamage(5, 150, 0));
    }
}
