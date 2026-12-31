package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GoldRitualCommitTest {
    static final class Fake implements GoldRitualCommit.Access<String> {
        String claim;
        boolean quarantined, refuseClaim, failWrite, failClear, leaveClaim;
        int writes;
        public boolean blocked() { return claim != null || quarantined; }
        public void claim(String token) { if (!refuseClaim) claim = token; }
        public String claim() { return claim; }
        public void clear() { if (failClear) throw new IllegalStateException("clear"); if (!leaveClaim) claim = null; }
        public boolean exists() { return claim != null; }
        public String write() { writes++; if (failWrite) throw new IllegalStateException("write"); return "done"; }
        public void quarantine() { quarantined = true; }
    }
    @Test void successClearsClaimAndReturnsResult() {
        Fake f = new Fake();
        var result = GoldRitualCommit.apply(f, "attempt");
        assertEquals(GoldRitualCommit.Status.SUCCESS, result.status());
        assertEquals("done", result.value());
        assertEquals(1, f.writes);
        assertFalse(f.blocked());
    }
    @Test void existingOrUnconfirmedClaimPreventsWrites() {
        Fake f = new Fake(); f.claim = "old";
        assertEquals(GoldRitualCommit.Status.BLOCKED, GoldRitualCommit.apply(f, "new").status());
        assertEquals(0, f.writes);
        f = new Fake(); f.refuseClaim = true;
        assertEquals(GoldRitualCommit.Status.PREPARE_FAILED, GoldRitualCommit.apply(f, "new").status());
        assertEquals(0, f.writes);
        assertTrue(f.blocked());
    }
    @Test void partialOrUnconfirmedWritesRemainQuarantined() {
        Fake f = new Fake(); f.failWrite = true;
        assertEquals(GoldRitualCommit.Status.REVIEW, GoldRitualCommit.apply(f, "attempt").status());
        assertTrue(f.blocked()); assertEquals("attempt", f.claim);
        f = new Fake(); f.failClear = true;
        assertEquals(GoldRitualCommit.Status.REVIEW, GoldRitualCommit.apply(f, "attempt").status());
        assertTrue(f.blocked());
        f = new Fake(); f.leaveClaim = true;
        assertEquals(GoldRitualCommit.Status.REVIEW, GoldRitualCommit.apply(f, "attempt").status());
        assertTrue(f.blocked());
    }
}
