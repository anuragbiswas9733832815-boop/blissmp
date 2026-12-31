package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AwakeningCommitTest {
    private static final class Fake implements AwakeningCommit.Access<String> {
        String item = "input", claim;
        boolean throwWrite, alterWrite, loseClaim, retainClaim, changeBeforeWrite, throwAfterClear;
        int reads, writes;
        public boolean claimed() { return claim != null; }
        public String claim() { return claim; }
        public void claim(String token) { if (!loseClaim) claim = token; }
        public void clearClaim() { if (!retainClaim) claim = null; if (throwAfterClear) throw new IllegalStateException(); }
        public String read() { if (changeBeforeWrite && ++reads == 2) item = "other"; return item; }
        public void write(String value) {
            writes++;
            item = alterWrite ? "other" : value;
            if (throwWrite) throw new IllegalStateException();
        }
    }
    @Test void successRequiresVerifiedReplacementAndClaimCleanup() {
        Fake fake = new Fake();
        assertEquals(AwakeningCommit.Result.SUCCESS, AwakeningCommit.apply(fake, "input", "reward", "slot=2"));
        assertEquals("reward", fake.item);
        assertNull(fake.claim);
        assertEquals(1, fake.writes);
    }
    @Test void changedInputOrExistingClaimPreventsWriting() {
        Fake changed = new Fake(); changed.item = "other";
        assertEquals(AwakeningCommit.Result.CHANGED, AwakeningCommit.apply(changed, "input", "reward", "slot=2"));
        assertEquals(0, changed.writes);
        Fake claimed = new Fake(); claimed.claim = "older";
        assertEquals(AwakeningCommit.Result.BLOCKED, AwakeningCommit.apply(claimed, "input", "reward", "slot=2"));
        assertEquals("older", claimed.claim);
        assertEquals(0, claimed.writes);
        Fake raced = new Fake(); raced.changeBeforeWrite = true;
        assertEquals(AwakeningCommit.Result.CHANGED, AwakeningCommit.apply(raced, "input", "reward", "slot=2"));
        assertNull(raced.claim);
        assertEquals(0, raced.writes);
        Fake racedWithClaim = new Fake(); racedWithClaim.changeBeforeWrite = true; racedWithClaim.retainClaim = true;
        assertEquals(AwakeningCommit.Result.REVIEW, AwakeningCommit.apply(racedWithClaim, "input", "reward", "slot=2"));
        assertEquals("slot=2", racedWithClaim.claim);
        assertEquals(0, racedWithClaim.writes);
    }
    @Test void unconfirmedWritesOrCleanupRetainClaimsForReview() {
        Fake thrown = new Fake(); thrown.throwWrite = true;
        assertEquals(AwakeningCommit.Result.REVIEW, AwakeningCommit.apply(thrown, "input", "reward", "slot=2"));
        assertEquals("reward", thrown.item);
        assertEquals("slot=2", thrown.claim);
        assertEquals(AwakeningCommit.Result.BLOCKED, AwakeningCommit.apply(thrown, "input", "reward", "retry"));
        assertEquals(1, thrown.writes);
        Fake altered = new Fake(); altered.alterWrite = true;
        assertEquals(AwakeningCommit.Result.REVIEW, AwakeningCommit.apply(altered, "input", "reward", "slot=2"));
        assertEquals("slot=2", altered.claim);
        Fake retain = new Fake(); retain.retainClaim = true;
        assertEquals(AwakeningCommit.Result.REVIEW, AwakeningCommit.apply(retain, "input", "reward", "slot=2"));
        assertEquals("reward", retain.item);
        assertEquals("slot=2", retain.claim);
        Fake clearedThenThrown = new Fake(); clearedThenThrown.throwAfterClear = true;
        assertEquals(AwakeningCommit.Result.REVIEW, AwakeningCommit.apply(clearedThenThrown, "input", "reward", "slot=2"));
        assertEquals("slot=2", clearedThenThrown.claim);
    }
    @Test void unverifiedClaimNeverPermitsAWrite() {
        Fake fake = new Fake(); fake.loseClaim = true;
        assertEquals(AwakeningCommit.Result.PREPARE_FAILED, AwakeningCommit.apply(fake, "input", "reward", "slot=2"));
        assertEquals("input", fake.item);
        assertEquals(0, fake.writes);
    }
}
