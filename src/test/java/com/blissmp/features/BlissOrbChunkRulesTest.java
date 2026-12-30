package com.blissmp.features;

import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BlissOrbChunkRulesTest {
    @Test void neverChecksEntityDataForAnUnloadedChunk() {
        AtomicInteger calls = new AtomicInteger();
        assertFalse(BlissOrbChunkRules.entitiesReady(false, () -> {
            calls.incrementAndGet();
            return true;
        }));
        assertEquals(0, calls.get());
        assertFalse(BlissOrbChunkRules.entitiesReady(true, () -> false));
        assertTrue(BlissOrbChunkRules.entitiesReady(true, () -> true));
    }
}
