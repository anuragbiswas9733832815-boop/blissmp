package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class FrailerTimingTest {
    @Test void barDrainsForTwentySecondsAndClamps() {
        assertEquals(1f, FrailerTiming.progress(-1));
        assertEquals(1f, FrailerTiming.progress(0));
        assertEquals(0.5f, FrailerTiming.progress(200));
        assertEquals(0f, FrailerTiming.progress(400));
        assertEquals(0f, FrailerTiming.progress(401));
        assertEquals(60, FrailerTiming.LINE_TICKS);
    }
}
