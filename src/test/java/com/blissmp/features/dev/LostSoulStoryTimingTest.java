package com.blissmp.features.dev;

import static org.junit.jupiter.api.Assertions.*;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class LostSoulStoryTimingTest {
    @Test void stopsAfterExactly504ZeroIndexedFrames() {
        assertFalse(LostSoulStoryTiming.finished(-1));
        assertFalse(LostSoulStoryTiming.finished(502));
        assertTrue(LostSoulStoryTiming.finished(503));
        assertTrue(LostSoulStoryTiming.finished(504));
    }

    @Test void titlesUseTickDurationsRatherThanTenthsOfSeconds() {
        assertEquals(Duration.ofSeconds(1), LostSoulStoryTiming.INTRO_STAY);
        assertEquals(Duration.ofSeconds(30), LostSoulStoryTiming.LINE_STAY);
    }
}
