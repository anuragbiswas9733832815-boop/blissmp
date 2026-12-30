package com.blissmp.features;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BlissOrbRecoveryTest {
    @Test void retriesAreBoundedAndResetRestoresImmediateAttempt() {
        var recovery = new BlissOrbRecovery();
        assertTrue(recovery.shouldAttempt());
        for (int i = 1; i < BlissOrbRecovery.RETRY_INTERVAL_TICKS; i++) {
            assertFalse(recovery.shouldAttempt());
        }
        assertTrue(recovery.shouldAttempt());
        assertFalse(recovery.shouldAttempt());
        recovery.reset();
        assertTrue(recovery.shouldAttempt());
    }
}
