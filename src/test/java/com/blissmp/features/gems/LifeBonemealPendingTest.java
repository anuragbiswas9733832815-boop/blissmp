package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class LifeBonemealPendingTest {
    @Test void boundsClaimsAndRejectsStaleCompletions() {
        var pending = new LifeBonemealPending();
        UUID id = UUID.randomUUID();
        Object first = pending.begin(id);
        assertNotNull(first);
        assertNull(pending.begin(id));
        for (int i = 1; i < LifeBonemealPending.MAX_PENDING; i++) assertNotNull(pending.begin(UUID.randomUUID()));
        assertNull(pending.begin(UUID.randomUUID()));
        assertFalse(pending.finish(id, new Object()));
        assertTrue(pending.finish(id, first));
        Object second = pending.begin(id);
        assertFalse(pending.finish(id, first));
        pending.clear();
        assertFalse(pending.finish(id, second));
    }
}
