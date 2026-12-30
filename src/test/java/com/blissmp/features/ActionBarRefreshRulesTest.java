package com.blissmp.features;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ActionBarRefreshRulesTest {
    @Test void changedOrUncachedMessagesSendImmediately() {
        assertTrue(ActionBarRefreshRules.shouldSend(null, "ready", null, 0));
        assertTrue(ActionBarRefreshRules.shouldSend("ready", "cooldown", 10L, 11));
        assertTrue(ActionBarRefreshRules.shouldSend("ready", "ready", null, 10));
    }
    @Test void unchangedMessagesResendAtTheInterval() {
        long start = 123;
        assertFalse(ActionBarRefreshRules.shouldSend("READY", "ready", start,
                start + ActionBarRefreshRules.REFRESH_NANOS - 1));
        assertTrue(ActionBarRefreshRules.shouldSend("ready", "ready", start,
                start + ActionBarRefreshRules.REFRESH_NANOS));
        assertTrue(ActionBarRefreshRules.shouldSend("ready", "ready", start, start - 1));
    }
}
