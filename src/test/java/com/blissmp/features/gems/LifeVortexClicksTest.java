package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class LifeVortexClicksTest {
    private static LifeVortexClicks.Click<String> click(long time, UUID world, String event) {
        return new LifeVortexClicks.Click<>(time, world, event, false, true);
    }

    @Test void pairsOnlyWithinWindowAndSameWorldAndClaimsAreSingleUse() {
        var clicks = new LifeVortexClicks<String>();
        UUID owner = UUID.randomUUID(), world = UUID.randomUUID(), otherWorld = UUID.randomUUID();
        assertNull(clicks.click(owner, click(1000, world, "first")));
        assertNull(clicks.click(owner, click(1200, world, "late")));
        assertNull(clicks.click(owner, click(1201, otherWorld, "world change")));
        var pair = clicks.click(owner, click(1300, otherWorld, "second"));
        assertNotNull(pair);
        assertEquals("world change", pair.first().event());
        assertNull(clicks.click(owner, click(1301, otherWorld, "third")));
        assertFalse(clicks.finish(owner, new Object()));
        assertTrue(clicks.finish(owner, pair.token()));
        assertFalse(clicks.finish(owner, pair.token()));
    }

    @Test void expiredHistoryReleasesCapacityWithoutInvalidatingPendingPairs() {
        var clicks = new LifeVortexClicks<String>();
        UUID world = UUID.randomUUID(), pendingOwner = UUID.randomUUID();
        clicks.click(pendingOwner, click(1000, world, "first"));
        var pair = clicks.click(pendingOwner, click(1001, world, "second"));
        assertNotNull(pair);
        for (int i = 1; i < LifeVortexClicks.MAX_OWNERS; i++)
            clicks.click(UUID.randomUUID(), click(1001, world, "first"));
        UUID newcomer = UUID.randomUUID();
        assertNull(clicks.click(newcomer, click(1201, world, "new first")));
        assertNotNull(clicks.click(newcomer, click(1202, world, "new second")));
        assertTrue(clicks.finish(pendingOwner, pair.token()));
    }

    @Test void clockRollbackDiscardsFutureFirstClicks() {
        var clicks = new LifeVortexClicks<String>();
        UUID world = UUID.randomUUID(), owner = UUID.randomUUID();
        clicks.click(owner, click(1000, world, "old first"));
        assertNull(clicks.click(owner, click(900, world, "new first")));
        var pair = clicks.click(owner, click(901, world, "second"));
        assertNotNull(pair);
        assertEquals("new first", pair.first().event());
    }

    @Test void boundsHistoryAndInvalidatesStalePairsOnRemoval() {
        var clicks = new LifeVortexClicks<String>();
        UUID world = UUID.randomUUID(), owner = UUID.randomUUID();
        assertNull(clicks.click(owner, click(1000, world, "first")));
        var pair = clicks.click(owner, click(1001, world, "second"));
        assertNotNull(pair);
        for (int i = 1; i < LifeVortexClicks.MAX_OWNERS; i++)
            clicks.click(UUID.randomUUID(), click(1000, world, "first"));
        UUID blocked = UUID.randomUUID();
        assertNull(clicks.click(blocked, click(1000, world, "ignored")));
        assertNull(clicks.click(blocked, click(1001, world, "still ignored")));
        clicks.remove(owner);
        assertFalse(clicks.finish(owner, pair.token()));
        assertNull(clicks.click(blocked, click(1002, world, "now first")));
        assertNotNull(clicks.click(blocked, click(1003, world, "now second")));
        clicks.clear();
    }
}
