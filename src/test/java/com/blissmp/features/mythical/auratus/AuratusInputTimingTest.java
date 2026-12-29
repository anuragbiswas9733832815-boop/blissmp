package com.blissmp.features.mythical.auratus;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AuratusInputTimingTest {
    @Test void fallbackSuppressesRecentLeftRightAndDrop() {
        assertTrue(AuratusInputTiming.allowSwing(1000, null, null));
        assertFalse(AuratusInputTiming.allowSwing(1000, 851L, null));
        assertTrue(AuratusInputTiming.allowSwing(1000, 850L, null));
        assertFalse(AuratusInputTiming.allowSwing(1000, null, 751L));
        assertTrue(AuratusInputTiming.allowSwing(1000, null, 750L));
    }
}
