package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class StrengthBountyGuiGateTest {
    @Test void requiresTrackedInventoryInsteadOfMatchingNames() {
        Object tracked = new Object();
        assertTrue(StrengthBountyGuiGate.matches(tracked, tracked));
        assertFalse(StrengthBountyGuiGate.matches(tracked, new Object()));
        assertFalse(StrengthBountyGuiGate.matches(null, tracked));
        assertFalse(StrengthBountyGuiGate.matches(null, null));
    }

    @Test void handoffRequiresCurrentLivePickerAndTarget() {
        assertTrue(StrengthBountyGuiGate.open(true, true, true, true, true, true, true, false));
        assertFalse(StrengthBountyGuiGate.open(false, true, true, true, true, true, true, false));
        assertFalse(StrengthBountyGuiGate.open(true, false, true, true, true, true, true, false));
        assertFalse(StrengthBountyGuiGate.open(true, true, false, true, true, true, true, false));
        assertFalse(StrengthBountyGuiGate.open(true, true, true, false, true, true, true, false));
        assertFalse(StrengthBountyGuiGate.open(true, true, true, true, false, true, true, false));
        assertFalse(StrengthBountyGuiGate.open(true, true, true, true, true, false, true, false));
        assertFalse(StrengthBountyGuiGate.open(true, true, true, true, true, true, false, false));
        assertFalse(StrengthBountyGuiGate.open(true, true, true, true, true, true, true, true));
    }
}
