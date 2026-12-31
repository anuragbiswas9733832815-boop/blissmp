package com.blissmp.features.mythical.auratus;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AuratusPassiveMathTest {
    @Test void sneakBurstRequiresUncancelledEligibleSneakInSameWorld() {
        assertTrue(AuratusPassiveMath.sneakBurst(true, true, true, true, true, true, true, true));
        assertFalse(AuratusPassiveMath.sneakBurst(false, true, true, true, true, true, true, true));
        assertFalse(AuratusPassiveMath.sneakBurst(true, false, true, true, true, true, true, true));
        assertFalse(AuratusPassiveMath.sneakBurst(true, true, false, true, true, true, true, true));
        assertFalse(AuratusPassiveMath.sneakBurst(true, true, true, false, true, true, true, true));
        assertFalse(AuratusPassiveMath.sneakBurst(true, true, true, true, false, true, true, true));
        assertFalse(AuratusPassiveMath.sneakBurst(true, true, true, true, true, false, true, true));
        assertFalse(AuratusPassiveMath.sneakBurst(true, true, true, true, true, true, false, true));
        assertFalse(AuratusPassiveMath.sneakBurst(true, true, true, true, true, true, true, false));
    }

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
