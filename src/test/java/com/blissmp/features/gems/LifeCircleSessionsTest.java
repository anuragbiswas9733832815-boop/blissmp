package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class LifeCircleSessionsTest {
    @Test void ownerIsReleasedAfterFailureAndCannotHaveTwoTimers() {
        var sessions = new LifeCircleSessions();
        var errors = new ArrayList<RuntimeException>();
        UUID owner = UUID.randomUUID();
        var first = sessions.begin(owner, () -> { throw new IllegalStateException("cleanup"); }, errors::add);
        assertNotNull(first);
        assertNull(sessions.begin(owner, () -> {}, errors::add));
        sessions.stop(owner);
        assertFalse(first.active());
        assertFalse(sessions.contains(owner));
        assertEquals(1, errors.size());
        assertNotNull(sessions.begin(owner, () -> {}, errors::add));
    }

    @Test void disableStopsEveryOwnerEvenIfCancellationFails() {
        var sessions = new LifeCircleSessions();
        var calls = new ArrayList<String>();
        var errors = new ArrayList<RuntimeException>();
        UUID a = UUID.randomUUID(), b = UUID.randomUUID();
        var first = sessions.begin(a, () -> calls.add("a"), errors::add);
        var second = sessions.begin(b, () -> calls.add("b"), errors::add);
        first.track(() -> { throw new IllegalStateException("cancel"); });
        second.track(() -> calls.add("cancel b"));
        sessions.stopAll();
        sessions.stopAll();
        assertFalse(sessions.contains(a));
        assertFalse(sessions.contains(b));
        assertTrue(calls.containsAll(List.of("a", "b", "cancel b")));
        assertEquals(3, calls.size());
        assertEquals(1, errors.size());
    }
}
