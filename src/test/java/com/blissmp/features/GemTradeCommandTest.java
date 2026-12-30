package com.blissmp.features;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GemTradeCommandTest {
    @Test void routesUpdatedCommandsWithoutChangingTradeCommand() {
        assertEquals(GemTradeCommand.Action.HELP, GemTradeCommand.parse("gemtrade", new String[]{}));
        assertEquals(GemTradeCommand.Action.SEND, GemTradeCommand.parse("gemtrade", new String[]{"Steve"}));
        assertEquals(GemTradeCommand.Action.ACCEPT, GemTradeCommand.parse("gemtrade", new String[]{"ACCEPT"}));
        assertEquals(GemTradeCommand.Action.ACCEPT, GemTradeCommand.parse("gemtradeaccept", new String[]{}));
        assertEquals(GemTradeCommand.Action.DECLINE, GemTradeCommand.parse("gemtrade", new String[]{"deny"}));
        assertEquals(GemTradeCommand.Action.DECLINE, GemTradeCommand.parse("gemtrade", new String[]{"decline"}));
    }
}
