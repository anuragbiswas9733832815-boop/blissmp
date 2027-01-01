package com.blissmp.features.gems.speed;

import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class TerminalVelocityRulesTest {
    @Test void cooldownDependsOnInputPath() {
        assertEquals(31_000L, TerminalVelocityRules.cooldownMillis(false));
        assertEquals(33_000L, TerminalVelocityRules.cooldownMillis(true));
    }
    @Test void confirmsOnlyAcceptedArrivalAndDistinguishesRejectedAndUncertain() {
        assertEquals(TerminalVelocityRules.TeleportOutcome.CONFIRMED,
                TerminalVelocityRules.teleportOutcome(true, true, 4, true, .25));
        assertEquals(TerminalVelocityRules.TeleportOutcome.REJECTED,
                TerminalVelocityRules.teleportOutcome(false, true, 0, true, 4));
        assertEquals(TerminalVelocityRules.TeleportOutcome.UNCERTAIN,
                TerminalVelocityRules.teleportOutcome(true, true, 4, true, .26));
        assertEquals(TerminalVelocityRules.TeleportOutcome.UNCERTAIN,
                TerminalVelocityRules.teleportOutcome(false, true, 1, true, 4));
        assertEquals(TerminalVelocityRules.TeleportOutcome.UNCERTAIN,
                TerminalVelocityRules.teleportOutcome(false, false, Double.NaN, false, Double.NaN));
    }
    @Test void respectsBlockDenialsAndNewAirItemDenials() {
        assertTrue(TerminalVelocityRules.clickAllowed(true, false, false, false));
        assertFalse(TerminalVelocityRules.clickAllowed(true, false, true, false));
        assertFalse(TerminalVelocityRules.clickAllowed(true, false, false, true));
        assertTrue(TerminalVelocityRules.clickAllowed(false, true, true, true));
        assertTrue(TerminalVelocityRules.clickAllowed(false, false, false, false));
        assertFalse(TerminalVelocityRules.clickAllowed(false, false, true, false));
    }
    @Test void oneFollowUpFailureDoesNotSuppressOtherEffects() {
        List<String> applied = new ArrayList<>();
        List<RuntimeException> errors = new ArrayList<>();
        TerminalVelocityRules.effects(List.of(() -> { throw new IllegalStateException("visual"); },
                () -> applied.add("sound"), () -> applied.add("message")), errors::add);
        assertEquals(List.of("sound", "message"), applied);
        assertEquals(1, errors.size());
    }
}
