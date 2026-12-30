package com.blissmp.features.dev;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static com.blissmp.features.dev.GoldenDreamWorldRules.Action.*;

class GoldenDreamWorldRulesTest {
    @Test void acceptsOnlyWorldActionsAndValidArgumentCounts() {
        assertEquals(CREATE, GoldenDreamWorldRules.action(new String[]{"goldendream", "WORLD", "create"}));
        assertEquals(STATUS, GoldenDreamWorldRules.action(new String[]{"goldendream", "world", "status"}));
        assertEquals(TP, GoldenDreamWorldRules.action(new String[]{"goldendream", "world", "tp", "Alex"}));
        assertEquals(LEAVE, GoldenDreamWorldRules.action(new String[]{"goldendream", "world", "leave"}));
        assertEquals(INVALID, GoldenDreamWorldRules.action(new String[]{"goldendream", "bots", "spawn"}));
        assertEquals(INVALID, GoldenDreamWorldRules.action(new String[]{"goldendream", "world", "create", "Alex"}));
        assertEquals(INVALID, GoldenDreamWorldRules.action(new String[]{"goldendream", "world", "tp", "Alex", "extra"}));
        assertEquals(INVALID, GoldenDreamWorldRules.action(new String[]{"goldendream", "world"}));
    }
}
