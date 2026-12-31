package com.blissmp.features.gems.flux;

import org.junit.jupiter.api.Test;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class FluxArrowChargesTest {
    @Test void chargeBelongsOnlyToItsOwnArrowAndIsConsumedOnce() {
        var charges = new FluxArrowCharges.Ledger(4, 100);
        UUID charged = UUID.randomUUID(), other = UUID.randomUUID();
        charges.mark(charged, 10);
        assertTrue(charges.marked(charged, 11));
        assertFalse(charges.consume(other, 11));
        assertTrue(charges.consume(charged, 11));
        assertFalse(charges.consume(charged, 11));
    }
    @Test void missedOrCancelledArrowsExpireOrCanBeForgotten() {
        var charges = new FluxArrowCharges.Ledger(4, 100);
        UUID a = UUID.randomUUID(), b = UUID.randomUUID();
        charges.mark(a, 10);
        charges.mark(b, 20);
        assertTrue(charges.marked(a, 109));
        assertFalse(charges.consume(a, 110));
        charges.forget(b);
        assertFalse(charges.marked(b, 21));
    }
    @Test void oldestIsEvictedAndRemarkingRefreshesOrder() {
        var charges = new FluxArrowCharges.Ledger(2, 100);
        UUID a = UUID.randomUUID(), b = UUID.randomUUID(), c = UUID.randomUUID();
        charges.mark(a, 0);
        charges.mark(b, 1);
        charges.mark(a, 2);
        charges.mark(c, 3);
        assertTrue(charges.marked(a, 3));
        assertFalse(charges.marked(b, 3));
        assertTrue(charges.marked(c, 3));
        charges.clear();
        assertFalse(charges.marked(a, 4));
        assertFalse(charges.marked(c, 4));
    }
    @Test void expirationAndCapacityRemainBounded() {
        assertThrows(IllegalArgumentException.class, () -> new FluxArrowCharges.Ledger(0, 1));
        assertThrows(IllegalArgumentException.class, () -> new FluxArrowCharges.Ledger(1, 0));
        var charges = new FluxArrowCharges.Ledger(1, 100);
        UUID a = UUID.randomUUID(), b = UUID.randomUUID();
        charges.mark(a, 0);
        charges.mark(b, 100);
        assertFalse(charges.marked(a, 100));
        assertTrue(charges.marked(b, 100));
    }
}
