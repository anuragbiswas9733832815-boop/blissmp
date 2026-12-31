package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AwakeningRitualMotionTest {
    @Test void arrivalEasesAndArcsIntoCenter() {
        assertEquals(0, AwakeningRitualMotion.arrival(0), 1e-9);
        assertEquals(.5, AwakeningRitualMotion.arrival(27), 1e-9);
        assertEquals(1, AwakeningRitualMotion.arrival(54), 1e-9);
        assertEquals(1.5, AwakeningRitualMotion.arrivalArc(27), 1e-9);
        assertEquals(0, AwakeningRitualMotion.arrivalArc(54), 1e-9);
        assertEquals(.7, AwakeningRitualMotion.scale(0), 1e-9);
        assertEquals(1.2, AwakeningRitualMotion.scale(54), 1e-9);
    }
    @Test void shrineBeamTimingsFollowSourceOrder() {
        assertEquals("strength", AwakeningRitualMotion.GEMS.get(0));
        assertEquals("puff", AwakeningRitualMotion.GEMS.get(7));
        for (int i = 0; i < 8; i++) {
            int start = 206 + 4 * i;
            int end = 256 + 5 * i;
            assertFalse(AwakeningRitualMotion.beamActive(start - 1, i));
            assertTrue(AwakeningRitualMotion.beamActive(start, i));
            assertEquals(0, AwakeningRitualMotion.beamProgress(start, i), 1e-9);
            assertEquals(.5, AwakeningRitualMotion.beamProgress(start + 5, i), 1e-9);
            assertEquals(1, AwakeningRitualMotion.beamProgress(start + 10, i), 1e-9);
            assertFalse(AwakeningRitualMotion.beamActive(end, i));
            assertTrue(AwakeningRitualMotion.swirlActive(end, i));
            assertTrue(AwakeningRitualMotion.crosses(end - 1, end + 1, end));
        }
    }
    @Test void beamSegmentsAndHeadFollowSourceProgressWithinBudget() {
        assertEquals(2, AwakeningRitualMotion.beamSegments(15, 0));
        assertEquals(19, AwakeningRitualMotion.beamSegments(15, .5));
        assertEquals(39, AwakeningRitualMotion.beamSegments(15, 1));
        assertEquals(96, AwakeningRitualMotion.beamSegments(120, 1));
        assertEquals(0, AwakeningRitualMotion.beamSegments(.09, .5));
        assertEquals(0, AwakeningRitualMotion.beamSegments(Double.NaN, .5));
        assertEquals(0, AwakeningRitualMotion.beamSegments(15, Double.NaN));
        assertEquals(0, AwakeningRitualMotion.beamFraction(0, 20, .5), 1e-9);
        assertEquals(.25, AwakeningRitualMotion.beamFraction(10, 20, .5), 1e-9);
        assertEquals(.5, AwakeningRitualMotion.beamFraction(20, 20, .5), 1e-9);
        assertTrue(Double.isNaN(AwakeningRitualMotion.beamFraction(21, 20, .5)));
        assertTrue(AwakeningRitualMotion.beamTipVisible(0));
        assertTrue(AwakeningRitualMotion.beamTipVisible(.999));
        assertFalse(AwakeningRitualMotion.beamTipVisible(1));
        assertFalse(AwakeningRitualMotion.beamTipVisible(Double.NaN));
        assertTrue(AwakeningRitualMotion.beamSpark(0));
        assertTrue(AwakeningRitualMotion.beamSpark(39));
        assertFalse(AwakeningRitualMotion.beamSpark(40));
        assertFalse(AwakeningRitualMotion.beamSpark(-1));
    }
    @Test void orbitDisplaysExistOnlyDuringTheSourceWindow() {
        assertFalse(AwakeningRitualMotion.orbitActive(129));
        assertTrue(AwakeningRitualMotion.orbitActive(130));
        assertTrue(AwakeningRitualMotion.orbitActive(311));
        assertFalse(AwakeningRitualMotion.orbitActive(312));
        assertTrue(AwakeningRitualMotion.crosses(454, 456, 455));
        assertFalse(AwakeningRitualMotion.crosses(456, 458, 455));
    }
    @Test void orbitUsesTiltedRotatingSourceGeometry() {
        var first = AwakeningRitualMotion.orbit(0, 0);
        assertEquals(1.7, first.x(), 1e-9);
        assertEquals(0, first.y(), 1e-9);
        assertEquals(0, first.z(), 1e-9);
        var side = AwakeningRitualMotion.orbit(0, 2);
        assertEquals(1.7 * Math.sin(Math.toRadians(18)), side.y(), 1e-9);
        assertEquals(1.7 * Math.cos(Math.toRadians(18)), side.z(), 1e-9);
    }
    @Test void cinematicPhasesUseSourceBoundaries() {
        assertFalse(AwakeningRitualMotion.shellPhase(63));
        assertTrue(AwakeningRitualMotion.shellPhase(64));
        assertTrue(AwakeningRitualMotion.shellPhase(300));
        assertFalse(AwakeningRitualMotion.shellPhase(301));
        assertFalse(AwakeningRitualMotion.ringPhase(99));
        assertTrue(AwakeningRitualMotion.ringPhase(316));
        assertFalse(AwakeningRitualMotion.ringPhase(317));
        assertTrue(AwakeningRitualMotion.ringPhase(570));
        assertFalse(AwakeningRitualMotion.ringPhase(630));
        assertFalse(AwakeningRitualMotion.trailsPhase(315));
        assertTrue(AwakeningRitualMotion.trailsPhase(316));
        assertTrue(AwakeningRitualMotion.trailsPhase(392));
        assertFalse(AwakeningRitualMotion.trailsPhase(393));
        assertFalse(AwakeningRitualMotion.vortexPhase(395));
        assertTrue(AwakeningRitualMotion.vortexPhase(480));
        assertFalse(AwakeningRitualMotion.vortexPhase(481));
        assertFalse(AwakeningRitualMotion.rainPhase(481));
        assertTrue(AwakeningRitualMotion.rainPhase(482));
        assertTrue(AwakeningRitualMotion.rainPhase(570));
        assertFalse(AwakeningRitualMotion.rainPhase(571));
    }
    @Test void trailGeometryAndShellRemainBounded() {
        for (int tick = 316; tick <= 392; tick++) for (int gem = 0; gem < 8; gem++)
            for (int trail = 1; trail <= 2; trail++) for (int segment = 0; segment < 8; segment++) {
                var point = AwakeningRitualMotion.trail(tick, gem, trail, segment);
                double radius = Math.hypot(point.x(), point.z());
                assertTrue(radius >= .899999 && radius <= 3.500001);
                assertTrue(point.y() >= -1.600001 && point.y() <= 1.810001);
            }
        assertTrue(AwakeningRitualMotion.shellRadius(200) > 2.6);
        assertTrue(AwakeningRitualMotion.shellRadius(201) < 2.4);
    }
    @Test void travelAndPhaseAccentsUseSourceWindows() {
        assertFalse(AwakeningRitualMotion.arrivalTrail(-1));
        assertTrue(AwakeningRitualMotion.arrivalTrail(0));
        assertTrue(AwakeningRitualMotion.arrivalTrail(54));
        assertFalse(AwakeningRitualMotion.arrivalTrail(55));
        assertTrue(AwakeningRitualMotion.arrivalWax(52));
        assertFalse(AwakeningRitualMotion.arrivalWax(54));
        assertFalse(AwakeningRitualMotion.departureTrail(629));
        assertTrue(AwakeningRitualMotion.departureTrail(630));
        assertTrue(AwakeningRitualMotion.departureTrail(645));
        assertFalse(AwakeningRitualMotion.departureTrail(646));
        assertFalse(AwakeningRitualMotion.rainWax(480));
        assertTrue(AwakeningRitualMotion.rainWax(483));
        assertFalse(AwakeningRitualMotion.rainWax(484));
        assertFalse(AwakeningRitualMotion.rainWax(573));
        assertFalse(AwakeningRitualMotion.finalRingRod(568));
        assertTrue(AwakeningRitualMotion.finalRingRod(572));
        assertFalse(AwakeningRitualMotion.finalRingRod(630));
    }
    @Test void returnEasesToPlayerAndRemainsBounded() {
        assertEquals(0, AwakeningRitualMotion.departure(630), 1e-9);
        assertEquals(.5, AwakeningRitualMotion.departure(638), 1e-9);
        assertEquals(1, AwakeningRitualMotion.departure(646), 1e-9);
        assertEquals(1.6, AwakeningRitualMotion.scale(646), 1e-9);
        assertEquals(1, AwakeningRitualMotion.ease(5), 1e-9);
        assertEquals(0, AwakeningRitualMotion.ease(-1), 1e-9);
        assertEquals(.12, AwakeningRitualMotion.bob(15), 1e-9);
    }
}
