package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GoldDamageGateTest {
    @Test void requiresOneMatchingUncancelledPositiveDamageEvent() {
        Object event = new Object();
        GoldDamageGate<Object> gate = new GoldDamageGate<>();
        assertFalse(gate.allows(event, false, 1, true));
        gate.observe(event);
        assertSame(event, gate.single());
        assertTrue(gate.allows(event, false, 1, true));
        assertFalse(gate.allows(new Object(), false, 1, true));
        assertFalse(gate.allows(event, true, 1, true));
        assertFalse(gate.allows(event, false, 0, true));
        assertFalse(gate.allows(event, false, Double.NaN, true));
        assertFalse(gate.allows(event, false, Double.POSITIVE_INFINITY, true));
        assertFalse(gate.allows(event, false, 1, false));
    }
    @Test void armorMustStillMatchItsPreDamageSnapshot() {
        assertTrue(GoldDamageGate.unchanged("original", "original"));
        assertFalse(GoldDamageGate.unchanged("original", "modified"));
        assertFalse(GoldDamageGate.unchanged("original", null));
        assertFalse(GoldDamageGate.unchanged(null, null));
        assertFalse(GoldDamageGate.unchanged(null, "new armor"));
    }
    @Test void nestedOrReentrantDamageIsAmbiguous() {
        Object first = new Object();
        GoldDamageGate<Object> gate = new GoldDamageGate<>();
        gate.observe(first);
        gate.observe(new Object());
        assertNull(gate.single());
        assertFalse(gate.allows(first, false, 1, true));
        gate.observe(first);
        assertNull(gate.single());
    }
}
