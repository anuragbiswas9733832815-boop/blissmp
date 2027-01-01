package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class LifeConsumePendingTest {
    @Test void capAndSingleOwnerClaimAreEnforced() {
        var pending = new LifeConsumePending();
        UUID owner = UUID.randomUUID();
        Object token = pending.begin(owner);
        assertNotNull(token);
        assertNull(pending.begin(owner));
        for (int i = 1; i < LifeConsumePending.MAX_PENDING; i++) assertNotNull(pending.begin(UUID.randomUUID()));
        assertNull(pending.begin(UUID.randomUUID()));
        assertFalse(pending.finish(owner, new Object()));
        assertTrue(pending.finish(owner, token));
        assertFalse(pending.finish(owner, token));
        assertNotNull(pending.begin(UUID.randomUUID()));
    }

    @Test void staleClaimCannotFinishNewSession() {
        var pending = new LifeConsumePending();
        UUID owner = UUID.randomUUID();
        Object old = pending.begin(owner);
        pending.clear();
        Object next = pending.begin(owner);
        assertFalse(pending.finish(owner, old));
        assertTrue(pending.finish(owner, next));
        assertNull(pending.begin(null));
    }
}
