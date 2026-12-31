package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class IchorAcquisitionTest {
    static final class Fake implements IchorAcquisition.Access {
        Byte saved;
        boolean gravity = true, refuseMarker, failFreeze, failSlow, failRestore;
        int freezes, slows, restores;
        public Byte marker() { return saved; }
        public boolean gravity() { return gravity; }
        public void marker(byte previous) { if (!refuseMarker) saved = previous; }
        public void freeze() { freezes++; gravity = false; if (failFreeze) throw new IllegalStateException("freeze"); }
        public void slow() { slows++; if (failSlow) throw new IllegalStateException("slow"); }
        public void restore() {
            restores++;
            if (failRestore) throw new IllegalStateException("restore");
            if (saved != null) { gravity = saved != 0; saved = null; }
        }
    }
    @Test void recordsOriginalGravityBeforeFreezing() {
        Fake f = new Fake();
        assertEquals(IchorAcquisition.Status.ACQUIRED, IchorAcquisition.acquire(f).status());
        assertEquals(Byte.valueOf((byte) 1), f.saved); assertFalse(f.gravity); assertEquals(1, f.slows);
        f = new Fake(); f.gravity = false;
        assertEquals(IchorAcquisition.Status.ACQUIRED, IchorAcquisition.acquire(f).status());
        assertEquals(Byte.valueOf((byte) 0), f.saved);
    }
    @Test void existingOrUnconfirmedMarkerDoesNotFreeze() {
        Fake f = new Fake(); f.saved = 1;
        assertEquals(IchorAcquisition.Status.STALE_MARKER, IchorAcquisition.acquire(f).status());
        assertEquals(0, f.freezes); assertEquals(Byte.valueOf((byte) 1), f.saved);
        f = new Fake(); f.refuseMarker = true;
        assertEquals(IchorAcquisition.Status.RECOVERED, IchorAcquisition.acquire(f).status());
        assertEquals(0, f.freezes); assertTrue(f.gravity);
    }
    @Test void mutationFailureRestoresOrKeepsRecoveryPending() {
        Fake f = new Fake(); f.failFreeze = true;
        assertEquals(IchorAcquisition.Status.RECOVERED, IchorAcquisition.acquire(f).status());
        assertTrue(f.gravity); assertNull(f.saved); assertEquals(0, f.slows);
        f = new Fake(); f.failSlow = true; f.failRestore = true;
        var result = IchorAcquisition.acquire(f);
        assertEquals(IchorAcquisition.Status.RECOVERY_PENDING, result.status());
        assertFalse(f.gravity); assertEquals(Byte.valueOf((byte) 1), f.saved);
        assertEquals(1, result.failure().getSuppressed().length);
    }
}
