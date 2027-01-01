package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class StrengthBountyDropPendingTest {
    @Test void claimsAreBoundedSingleUseAndClearable() {
        var pending = new StrengthBountyDropPending();
        UUID id = UUID.randomUUID();
        Object token = pending.begin(id);
        assertNotNull(token);
        assertNull(pending.begin(id));
        assertFalse(pending.finish(id, new Object()));
        assertTrue(pending.finish(id, token));
        assertFalse(pending.finish(id, token));
        for (int i = 0; i < StrengthBountyDropPending.MAX_PENDING; i++) assertNotNull(pending.begin(UUID.randomUUID()));
        assertNull(pending.begin(UUID.randomUUID()));
        pending.clear();
        assertNotNull(pending.begin(id));
    }

    @Test void allDeferredChecksMustPass() {
        assertTrue(StrengthBountyDropPending.ready(true, false, true, true, true, true, true, true));
        assertFalse(StrengthBountyDropPending.ready(false, false, true, true, true, true, true, true));
        assertFalse(StrengthBountyDropPending.ready(true, true, true, true, true, true, true, true));
        assertFalse(StrengthBountyDropPending.ready(true, false, false, true, true, true, true, true));
        assertFalse(StrengthBountyDropPending.ready(true, false, true, false, true, true, true, true));
        assertFalse(StrengthBountyDropPending.ready(true, false, true, true, false, true, true, true));
        assertFalse(StrengthBountyDropPending.ready(true, false, true, true, true, false, true, true));
        assertFalse(StrengthBountyDropPending.ready(true, false, true, true, true, true, false, true));
        assertFalse(StrengthBountyDropPending.ready(true, false, true, true, true, true, true, false));
    }
}
