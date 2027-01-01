package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LifeCircleTimelineTest {
    @Test void sourceHasTwelveFiftyTickCyclesWithTwoOpeningRings() {
        int repairs = 0;
        int rings = 0;
        for (int tick = 0; tick < LifeCircleTimeline.DURATION; tick++) {
            if (LifeCircleTimeline.repair(tick)) repairs++;
            rings += LifeCircleTimeline.rings(tick);
        }
        assertEquals(600, LifeCircleTimeline.DURATION);
        assertEquals(12, repairs);
        assertEquals(132, rings);
        assertEquals(2, LifeCircleTimeline.rings(0));
        assertEquals(1, LifeCircleTimeline.rings(5));
        assertEquals(1, LifeCircleTimeline.rings(45));
        assertEquals(0, LifeCircleTimeline.rings(49));
        assertEquals(2, LifeCircleTimeline.rings(50));
        assertTrue(LifeCircleTimeline.repair(550));
        assertFalse(LifeCircleTimeline.finished(599));
        assertTrue(LifeCircleTimeline.finished(600));
        assertEquals(0, LifeCircleTimeline.rings(600));
        assertFalse(LifeCircleTimeline.repair(-1));
    }
}
