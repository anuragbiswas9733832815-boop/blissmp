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

    @Test void longSlashNeedsSeparateClicksAndChecksHeightAndCone() {
        assertTrue(PrismaticEdgeMath.longDoubleClick(10, 22, 12));
        assertFalse(PrismaticEdgeMath.longDoubleClick(10, 10, 12));
        assertFalse(PrismaticEdgeMath.longDoubleClick(10, 23, 12));
        assertFalse(PrismaticEdgeMath.longDoubleClick(-1, 1, 12));
        assertTrue(PrismaticEdgeMath.inLongCone(0, 1, 0, 3, 1));
        assertTrue(PrismaticEdgeMath.inLongCone(0, 1, 0, 0, 0));
        assertFalse(PrismaticEdgeMath.inLongCone(0, 1, 0, 3.01, 1));
        assertFalse(PrismaticEdgeMath.inLongCone(0, 1, 1, 0, 0));
    }

    @Test void displayBarUsesChargeAndSixTickColorCycle() {
        assertEquals(-1, PrismaticEdgeMath.displayBarColor(0, 1, 0));
        assertEquals(1, PrismaticEdgeMath.displayBarColor(1, 1.5, 0));
        assertEquals(2, PrismaticEdgeMath.displayBarColor(1, 1.5, 6));
        assertEquals(0, PrismaticEdgeMath.displayBarColor(7, 0, 6));
    }

    @Test void starPreservesSignAndNarrowsBetweenAxes() {
        assertEquals(1, PrismaticEdgeMath.starCoordinate(1), 1e-9);
        assertEquals(-1, PrismaticEdgeMath.starCoordinate(-1), 1e-9);
        assertEquals(0, PrismaticEdgeMath.starCoordinate(0), 1e-9);
        assertTrue(PrismaticEdgeMath.starCoordinate(.5) < .5);
        assertEquals(-.0625, PrismaticEdgeMath.signedPower(-.5, 4), 1e-9);
        assertEquals(.0625, PrismaticEdgeMath.signedPower(.5, 4), 1e-9);
        assertEquals(-PrismaticEdgeMath.starCoordinate(.5), PrismaticEdgeMath.starCoordinate(-.5), 1e-9);
    }

    @Test void fragileBlocksMatchScriptWithoutBreakingHardBlocks() {
        for (String name : new String[]{"OAK_LEAVES", "WHITE_STAINED_GLASS_PANE", "VINE", "TALL_GRASS", "SNOW", "KELP_PLANT", "MANGROVE_ROOTS"})
            assertTrue(PrismaticEdgeMath.fragile(name), name);
        for (String name : new String[]{"STONE", "CHEST", "BEDROCK", "SNOW_BLOCK", "GRASS_BLOCK", "OAK_LOG"})
            assertFalse(PrismaticEdgeMath.fragile(name), name);
    }

    @Test void miniSlashCooldownUsesFractionalTickBoundary() {
        assertTrue(PrismaticEdgeMath.miniReady(-1, 0, 8));
        assertFalse(PrismaticEdgeMath.miniReady(10, 17, 8));
        assertTrue(PrismaticEdgeMath.miniReady(10, 18, 8));
        assertFalse(PrismaticEdgeMath.miniReady(10, 9, 0));
    }

    @Test void hudGlyphsClampChargeAndHonorVisibility() {
        assertEquals("", PrismaticEdgeHud.glyphs(9, false, false, true));
        assertEquals(PrismaticEdgeHud.glyphs(9, true, true, true),
                PrismaticEdgeHud.glyphs(100, true, true, true));
        assertEquals(PrismaticEdgeHud.glyphs(0, true, true, false),
                PrismaticEdgeHud.glyphs(-1, true, true, false));
        assertNotEquals(PrismaticEdgeHud.glyphs(9, true, true, true),
                PrismaticEdgeHud.glyphs(9, true, true, false));
    }

    @Test void chargeAndConfigurationAreBounded() {
        assertEquals(9, PrismaticEdgeMath.charge(8.5, 1));
        assertEquals(0, PrismaticEdgeMath.charge(.5, -1));
        assertEquals(1.25, PrismaticEdgeMath.charge(1, .25));
        assertEquals(3, PrismaticEdgeMath.config(Double.NaN, 3, 0, 10));
        assertEquals(3, PrismaticEdgeMath.config(11, 3, 0, 10));
    }
}
