package com.blissmp.features.gems;

import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PuffDoubleJumpRulesTest {
    @Test void energyStrengthMatchesUpdatedGem() {
        assertNull(PuffDoubleJumpRules.strength(-1));
        assertNull(PuffDoubleJumpRules.strength(0));
        assertEquals(0.4, PuffDoubleJumpRules.strength(1));
        assertEquals(0.5, PuffDoubleJumpRules.strength(2));
        assertEquals(0.6, PuffDoubleJumpRules.strength(3));
        assertEquals(0.7, PuffDoubleJumpRules.strength(4));
        assertEquals(1.0, PuffDoubleJumpRules.strength(5));
    }
    @Test void armWindowExpiresOnlyAfterThreeSeconds() {
        assertFalse(PuffDoubleJumpRules.expired(1000L, 4000L));
        assertTrue(PuffDoubleJumpRules.expired(1000L, 4001L));
        assertFalse(PuffDoubleJumpRules.expired(1000L, 999L));
    }
    @Test void jumpRecheckRequiresOnlineLivingPlayerInSameWorld() {
        assertTrue(PuffDoubleJumpRules.shouldRecheckJump(true, true, true));
        assertFalse(PuffDoubleJumpRules.shouldRecheckJump(false, true, true));
        assertFalse(PuffDoubleJumpRules.shouldRecheckJump(true, false, true));
        assertFalse(PuffDoubleJumpRules.shouldRecheckJump(true, true, false));
    }
    @Test void trailFinishesOnLandingDisconnectOrFortyTicks() {
        assertFalse(PuffDoubleJumpRules.endTrail(true, false, 39));
        assertTrue(PuffDoubleJumpRules.endTrail(true, false, 40));
        assertTrue(PuffDoubleJumpRules.endTrail(true, true, 1));
        assertTrue(PuffDoubleJumpRules.endTrail(false, false, 1));
    }
    @Test void launchUsesLookDirectionAndLeavesInputUntouched() {
        Vector look = new Vector(.3, -.5, .8);
        Vector normal = PuffDoubleJumpRules.velocity(look, .6, false);
        assertEquals(.3, normal.getX(), 1e-9);
        assertEquals(.6, normal.getY(), 1e-9);
        assertEquals(.8, normal.getZ(), 1e-9);
        Vector glide = PuffDoubleJumpRules.velocity(look, .6, true);
        assertEquals(.57, glide.getX(), 1e-9);
        assertEquals(-.47, glide.getY(), 1e-9);
        assertEquals(1.52, glide.getZ(), 1e-9);
        assertEquals(-.5, look.getY(), 1e-9);
    }
}
