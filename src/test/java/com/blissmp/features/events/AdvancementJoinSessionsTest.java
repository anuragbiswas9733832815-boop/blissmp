package com.blissmp.features.events;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AdvancementJoinSessionsTest {
    @Test void newerLoginInvalidatesOldSyncWithoutRemovingTheNewOne() {
        var sessions = new AdvancementJoinSessions();
        UUID player = UUID.randomUUID();
        Object old = sessions.begin(player);
        Object current = sessions.begin(player);
        assertFalse(sessions.finish(player, old));
        assertTrue(sessions.finish(player, current));
        assertFalse(sessions.finish(player, current));
    }

    @Test void quitAndDisableInvalidateOnlyPendingSessions() {
        var sessions = new AdvancementJoinSessions();
        UUID first = UUID.randomUUID(), second = UUID.randomUUID();
        Object old = sessions.begin(first), other = sessions.begin(second);
        sessions.remove(first);
        assertFalse(sessions.finish(first, old));
        assertTrue(sessions.finish(second, other));
        Object pending = sessions.begin(first);
        sessions.clear();
        assertFalse(sessions.finish(first, pending));
        assertFalse(sessions.finish(first, null));
    }
}
