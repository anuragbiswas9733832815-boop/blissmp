package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LifePrecinctTimelineTest {
    @Test void expansionHasTwelveOneBasedFrames() {
        assertFalse(LifePrecinctTimeline.expanding(0));
        for (int frame = 1; frame <= 12; frame++) {
            assertTrue(LifePrecinctTimeline.expanding(frame));
            assertFalse(LifePrecinctTimeline.finalRing(frame));
            assertEquals(3.0 * frame / 12, LifePrecinctTimeline.radius(frame), 1e-9);
        }
        assertFalse(LifePrecinctTimeline.expanding(13));
    }

    @Test void finalRingOccursOnThreeSeparateFrames() {
        assertFalse(LifePrecinctTimeline.finalRing(12));
        for (int frame = 13; frame <= 15; frame++) assertTrue(LifePrecinctTimeline.finalRing(frame));
        assertFalse(LifePrecinctTimeline.finalRing(16));
    }
}
