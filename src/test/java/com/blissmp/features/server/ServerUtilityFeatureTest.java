package com.blissmp.features.server;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ServerUtilityFeatureTest {
    @Test
    void eggRollWaitsMatchSkriptFrameBoundaries() {
        assertEquals(2L, ServerUtilityFeature.delayAfterFrame(1));
        assertEquals(2L, ServerUtilityFeature.delayAfterFrame(9));
        assertEquals(3L, ServerUtilityFeature.delayAfterFrame(10));
        assertEquals(3L, ServerUtilityFeature.delayAfterFrame(15));
        assertEquals(5L, ServerUtilityFeature.delayAfterFrame(16));
        assertEquals(5L, ServerUtilityFeature.delayAfterFrame(19));
        assertEquals(8L, ServerUtilityFeature.delayAfterFrame(20));
        assertEquals(8L, ServerUtilityFeature.delayAfterFrame(24));
    }
}
