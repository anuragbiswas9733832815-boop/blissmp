package com.blissmp.features.gems.speed;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class TerminalVelocityRulesTest {
    @Test void cooldownDependsOnInputPath() {
        assertEquals(31_000L, TerminalVelocityRules.cooldownMillis(false));
        assertEquals(33_000L, TerminalVelocityRules.cooldownMillis(true));
    }
}
