package com.blissmp.features.mythical.heretic;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class HereticDamageTest {
    @Test
    void linkParticleStepsFollowUpdatedDensityAndLimits() {
        assertEquals(2, HereticCombat.linkSteps(0.1));
        assertEquals(7, HereticCombat.linkSteps(2.0));
        assertEquals(28, HereticCombat.linkSteps(100.0));
    }

    @Test
    void crashSweepUsesUpdatedHorizontalAndVerticalBounds() {
        org.bukkit.Location start = new org.bukkit.Location(null, 0, 0, 0);
        assertEquals(3.5, HereticCombat.segmentHitDist(start, 4, 0, 0, 16,
                new org.bukkit.Location(null, 2, 4, 3.5), 3.5, 4), 0.00001);
        assertEquals(999999.0, HereticCombat.segmentHitDist(start, 4, 0, 0, 16,
                new org.bukkit.Location(null, 2, 4.01, 0), 3.5, 4));
        assertEquals(999999.0, HereticCombat.segmentHitDist(start, 4, 0, 0, 16,
                new org.bukkit.Location(null, 2, 0, 3.51), 3.5, 4));
        assertEquals(1.0, HereticCombat.segmentHitDist(start, 0, 0, 0, 0,
                new org.bukkit.Location(null, 1, 0, 0), 3.5, 4), 0.00001);
    }

    @Test
    void puddleLinesPulseTwicePerCycle() {
        assertEquals(0.0, HereticCombat.puddleProgress(0));
        assertEquals(1.0, HereticCombat.puddleProgress(16));
        assertEquals(0.0, HereticCombat.puddleProgress(32));
        assertEquals(1.0, HereticCombat.puddleProgress(48));
        assertEquals(0.0, HereticCombat.puddleProgress(64));
    }

    @Test
    void fountainThrowsBeginImmediatelyAndTravelForSixFrames() {
        org.junit.jupiter.api.Assertions.assertTrue(HereticCombat.launchThrowAt(0));
        org.junit.jupiter.api.Assertions.assertTrue(HereticCombat.launchThrowAt(20));
        org.junit.jupiter.api.Assertions.assertFalse(HereticCombat.launchThrowAt(1));
        org.junit.jupiter.api.Assertions.assertFalse(HereticCombat.launchThrowAt(300));
        assertEquals(0.0, HereticCombat.throwProgress(1));
        assertEquals(0.8, HereticCombat.throwProgress(5));
        assertEquals(1.0, HereticCombat.throwProgress(6));
    }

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
