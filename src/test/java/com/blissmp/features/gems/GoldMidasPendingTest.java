package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class GoldMidasPendingTest {
    @Test void claimsAreBoundedAndCannotBeCompletedTwice() {
        var pending = new GoldMidasPending();
        UUID first = UUID.randomUUID();
        Object token = pending.begin(first);
        assertNotNull(token);
        assertNull(pending.begin(first));
        assertFalse(pending.finish(first, new Object()));
        for (int i = 1; i < GoldMidasPending.MAX_PENDING; i++) assertNotNull(pending.begin(UUID.randomUUID()));
        assertNull(pending.begin(UUID.randomUUID()));
        assertTrue(pending.finish(first, token));
        assertFalse(pending.finish(first, token));
        assertNotNull(pending.begin(UUID.randomUUID()));
    }

    @Test void staleTasksCannotConsumeClaimsAfterClear() {
        var pending = new GoldMidasPending();
        UUID id = UUID.randomUUID();
        Object old = pending.begin(id);
        pending.clear();
        Object current = pending.begin(id);
        assertFalse(pending.finish(id, old));
        assertTrue(pending.finish(id, current));
        assertNull(pending.begin(null));
    }
}
