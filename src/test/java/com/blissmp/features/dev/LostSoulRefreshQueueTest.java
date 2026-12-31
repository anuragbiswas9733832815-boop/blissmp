package com.blissmp.features.dev;

import static org.junit.jupiter.api.Assertions.*;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class LostSoulRefreshQueueTest {
    @Test void coalescesAndReleasesClaims() {
        LostSoulRefreshQueue queue = new LostSoulRefreshQueue();
        UUID id = UUID.randomUUID();
        Object token = queue.claim(id);
        assertNotNull(token);
        assertNull(queue.claim(id));
        assertTrue(queue.finish(id, token));
        assertFalse(queue.finish(id, token));
        assertNotNull(queue.claim(id));
    }

    @Test void staleCallbackCannotConsumeNewSessionClaim() {
        LostSoulRefreshQueue queue = new LostSoulRefreshQueue();
        UUID id = UUID.randomUUID();
        Object old = queue.claim(id);
        queue.cancel(id);
        Object current = queue.claim(id);
        assertFalse(queue.finish(id, old));
        assertNull(queue.claim(id));
        assertTrue(queue.finish(id, current));
        Object disabled = queue.claim(id);
        queue.clear();
        assertFalse(queue.finish(id, disabled));
    }
}
