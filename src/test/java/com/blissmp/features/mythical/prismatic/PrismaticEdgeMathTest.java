package com.blissmp.features.mythical.prismatic;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PrismaticEdgeMathTest {
    @Test void comboUsesInclusiveWindowAndReachIsCapped() {
        assertEquals(2, PrismaticEdgeMath.nextCombo(1, 40, 40));
        assertEquals(1, PrismaticEdgeMath.nextCombo(1, 41, 40));
        assertEquals(1, PrismaticEdgeMath.nextCombo(1, -1, 40));
        assertEquals(.25, PrismaticEdgeMath.reachBonus(1, 3, .25, 5));
        assertEquals(2, PrismaticEdgeMath.reachBonus(30, 3, .25, 5));
    }

    @Test void parryWindowsAndCooldownBoundaries() {
        assertEquals(PrismaticEdgeMath.ParryResult.NONE, PrismaticEdgeMath.parryResult(-1, 8, 18));
        assertEquals(PrismaticEdgeMath.ParryResult.PERFECT, PrismaticEdgeMath.parryResult(8, 8, 18));
        assertEquals(PrismaticEdgeMath.ParryResult.WEAK, PrismaticEdgeMath.parryResult(9, 8, 18));
        assertEquals(PrismaticEdgeMath.ParryResult.WEAK, PrismaticEdgeMath.parryResult(18, 8, 18));
        assertEquals(PrismaticEdgeMath.ParryResult.NONE, PrismaticEdgeMath.parryResult(19, 8, 18));
        assertEquals(300, PrismaticEdgeMath.cooldownTicks(15, 1));
        assertEquals(3, PrismaticEdgeMath.cooldownTicks(.125, 1));
        assertEquals(0, PrismaticEdgeMath.cooldownTicks(15, 0));
    }

    @Test void riposteWindowAndConeBoundaries() {
        assertTrue(PrismaticEdgeMath.riposteAvailable(40, 40));
        assertFalse(PrismaticEdgeMath.riposteAvailable(41, 40));
        assertFalse(PrismaticEdgeMath.riposteAvailable(-1, 40));
        assertTrue(PrismaticEdgeMath.inRiposteCone(0, 1, 0, 1));
        assertFalse(PrismaticEdgeMath.inRiposteCone(0, 1, 1, 0));
        assertFalse(PrismaticEdgeMath.inRiposteCone(0, 1, 0, -1));
        assertFalse(PrismaticEdgeMath.inRiposteCone(0, 1, 0, 0));
    }

    @Test void doubleTapAndDashChainRespectInclusiveWindows() {
        assertFalse(PrismaticEdgeMath.doubleTap(-1, 10, 7));
        assertTrue(PrismaticEdgeMath.doubleTap(10, 17, 7));
        assertFalse(PrismaticEdgeMath.doubleTap(10, 18, 7));
        assertFalse(PrismaticEdgeMath.doubleTap(10, 9, 7));
        assertEquals(3, PrismaticEdgeMath.nextDashCount(2, 10, 60, 50));
        assertEquals(1, PrismaticEdgeMath.nextDashCount(2, 10, 61, 50));
        assertEquals(.22, PrismaticEdgeMath.dashVertical(0, 1.25, .22), 1e-9);
        assertEquals(1.25, PrismaticEdgeMath.dashVertical(1, 1.25, .22), 1e-9);
        assertEquals(-1.25, PrismaticEdgeMath.dashVertical(-1, 1.25, .22), 1e-9);
    }

    @Test void chargeAndConfigurationAreBounded() {
        assertEquals(9, PrismaticEdgeMath.charge(8.5, 1));
        assertEquals(0, PrismaticEdgeMath.charge(.5, -1));
        assertEquals(1.25, PrismaticEdgeMath.charge(1, .25));
        assertEquals(3, PrismaticEdgeMath.config(Double.NaN, 3, 0, 10));
        assertEquals(3, PrismaticEdgeMath.config(11, 3, 0, 10));
    }
}
