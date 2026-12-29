package com.blissmp.features.mythical.auratus;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AuratusCombatMathTest {
    @Test void perfectParryUsesTickTiming() {
        assertTrue(AuratusCombatMath.withinOneTick(100, 100));
        assertTrue(AuratusCombatMath.withinOneTick(101, 100));
        assertFalse(AuratusCombatMath.withinOneTick(102, 100));
        assertFalse(AuratusCombatMath.withinOneTick(100, -1));
        assertFalse(AuratusCombatMath.withinOneTick(99, 100));
    }

    @Test void cooldownAcceptsValidNumbersAndFallsBackSafely() {
        assertEquals(20, AuratusCombatMath.cooldownSeconds(null, 20));
        assertEquals(20, AuratusCombatMath.cooldownSeconds(0, 20));
        assertEquals(20, AuratusCombatMath.cooldownSeconds(Double.NaN, 20));
        assertEquals(12.5, AuratusCombatMath.cooldownSeconds("12.5", 20));
        assertEquals(20, AuratusCombatMath.cooldownSeconds("invalid", 20));
    }

    @Test void graceIsBoundedAndRequiresAnActivation() {
        assertFalse(AuratusCombatMath.withinGrace(1000, 0, 500));
        assertTrue(AuratusCombatMath.withinGrace(1499, 1000, 500));
        assertFalse(AuratusCombatMath.withinGrace(1500, 1000, 500));
        assertFalse(AuratusCombatMath.withinGrace(999, 1000, 500));
        assertFalse(AuratusCombatMath.withinGrace(1001, 1000, 0));
    }

    @Test void chainSettingsRejectInvalidNumbersAndSpeedDoesNotDrop() {
        assertEquals(1.35, AuratusCombatMath.boundedNumber(null, 1.35, 0.05, 10));
        assertEquals(1.35, AuratusCombatMath.boundedNumber(Double.NaN, 1.35, 0.05, 10));
        assertEquals(1.35, AuratusCombatMath.boundedNumber(0, 1.35, 0.05, 10));
        assertEquals(2.0, AuratusCombatMath.boundedNumber(2, 1.35, 0.05, 10));
        assertEquals(2.48, AuratusCombatMath.nextChainSpeed(2.4, 2.48, 0.2));
        assertEquals(3, AuratusCombatMath.nextChainSpeed(3, 2.48, 0.2));
        assertEquals(1.5, AuratusCombatMath.nextChainSpeed(1.5, 2.48, 0));
    }

    @Test void reelProgressRequiresRealProgressWithinSixTicks() {
        var progress = new AuratusCombatMath.ReelProgress();
        assertFalse(progress.stalled(10));
        for (int i = 0; i < 5; i++) assertFalse(progress.stalled(9.95));
        assertTrue(progress.stalled(9.95));
        assertFalse(progress.stalled(9.8));
        for (int i = 0; i < 5; i++) assertFalse(progress.stalled(9.8));
        assertTrue(progress.stalled(9.8));
    }

    @Test void returnSpeedAcceleratesAndCaps() {
        assertEquals(5.25, AuratusCombatMath.returnSpeed(5.25, .15, 1));
        assertEquals(5.4, AuratusCombatMath.returnSpeed(5.25, .15, 2), 1e-9);
        assertEquals(7.5, AuratusCombatMath.returnSpeed(5.25, .15, 100));
    }

    @Test void leashBodyUsesHorizontalRadiusAndEntityHeight() {
        assertTrue(AuratusCombatMath.inLeashBody(1.4, -0.3, 0, 1.8));
        assertTrue(AuratusCombatMath.inLeashBody(0, 2.1, 0, 1.8));
        assertFalse(AuratusCombatMath.inLeashBody(1.41, 1, 0, 1.8));
        assertFalse(AuratusCombatMath.inLeashBody(0, -0.31, 0, 1.8));
        assertFalse(AuratusCombatMath.inLeashBody(0, 2.11, 0, 1.8));
    }

    @Test void chainRefundIsMeleeOnlyAndCanBeDisabled() {
        assertTrue(AuratusCombatMath.refundChains(false, null));
        assertTrue(AuratusCombatMath.refundChains(false, true));
        assertFalse(AuratusCombatMath.refundChains(false, false));
        assertFalse(AuratusCombatMath.refundChains(true, true));
        assertFalse(AuratusCombatMath.refundChains(true, null));
    }

    @Test void liftRequiresRecentOwnUntrustedTargetInRadius() {
        assertTrue(AuratusCombatMath.liftEligible(true, false, 16, 5999, 1000));
        assertFalse(AuratusCombatMath.liftEligible(true, false, 16, 6000, 1000));
        assertFalse(AuratusCombatMath.liftEligible(false, false, 1, 1001, 1000));
        assertFalse(AuratusCombatMath.liftEligible(true, true, 1, 1001, 1000));
        assertFalse(AuratusCombatMath.liftEligible(true, false, 16.01, 1001, 1000));
        assertFalse(AuratusCombatMath.liftEligible(true, false, 1, 999, 1000));
    }

    @Test void sneakShieldExtensionStopsAtTheUpdatedBoundary() {
        assertEquals(0, AuratusCombatMath.extendShieldCooldown(0));
        assertEquals(11, AuratusCombatMath.extendShieldCooldown(1));
        assertEquals(99, AuratusCombatMath.extendShieldCooldown(89));
        assertEquals(90, AuratusCombatMath.extendShieldCooldown(90));
        assertEquals(100, AuratusCombatMath.extendShieldCooldown(100));
    }
}
