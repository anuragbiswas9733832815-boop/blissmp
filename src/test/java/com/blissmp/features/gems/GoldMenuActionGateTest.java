package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GoldMenuActionGateTest {
    @Test void actionIsSingleUseAndReleasesAfterCompletion() {
        var gate = new GoldMenuActionGate();
        Object first = gate.begin();
        assertNotNull(first);
        assertNull(gate.begin());
        assertTrue(gate.finish(first, true));
        assertFalse(gate.finish(first, true));
        assertNotNull(gate.begin());
    }

    @Test void closedOrInvalidViewsCannotExecuteStaleActions() {
        var gate = new GoldMenuActionGate();
        Object closed = gate.begin();
        gate.cancel();
        Object current = gate.begin();
        assertFalse(gate.finish(closed, true));
        assertFalse(gate.finish(current, false));
        assertFalse(gate.finish(current, true));
        assertNotNull(gate.begin());
    }
}
