package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GoldRitualSequenceTest {
    @Test void impactsOccurInOrderAtSourceIntervals() {
        assertEquals(0, GoldRitualSequence.stage(123));
        for (int i = 0; i < 7; i++) {
            int impact = 124 + 20 * i;
            assertEquals(impact, GoldRitualSequence.impact(i));
            assertEquals(i, GoldRitualSequence.stage(impact - 1));
            assertEquals(i + 1, GoldRitualSequence.stage(impact));
        }
        assertEquals(7, GoldRitualSequence.stage(500));
    }
    @Test void extractionAndShardMotionStayBounded() {
        assertEquals(0, GoldRitualSequence.extractionProgress(419), 1e-9);
        assertEquals(.5, GoldRitualSequence.extractionProgress(440), 1e-9);
        assertEquals(1, GoldRitualSequence.extractionProgress(460), 1e-9);
        assertEquals(1, GoldRitualSequence.extractionProgress(600), 1e-9);
        for (int i = 0; i < 4; i++) {
            var start = GoldRitualSequence.shard(460, i);
            assertEquals(0, Math.hypot(start.x(), start.z()), 1e-9);
            var end = GoldRitualSequence.shard(550, i);
            assertEquals(2.5, Math.hypot(end.x(), end.z()), 1e-9);
        }
    }
    @Test void frameReceptacleAndRewardTransitionsAreOrdered() {
        assertEquals(GoldRitualSequence.Visual.FRAME, GoldRitualSequence.visual(419));
        assertEquals(GoldRitualSequence.Visual.RECEPTACLE, GoldRitualSequence.visual(420));
        assertEquals(GoldRitualSequence.Visual.RECEPTACLE, GoldRitualSequence.visual(499));
        assertEquals(GoldRitualSequence.Visual.REWARD, GoldRitualSequence.visual(500));
    }
    @Test void fragmentsOrbitAtRadiusThenFlyToCenter() {
        for (int i = 0; i < 7; i++) {
            var orbit = GoldRitualSequence.fragment(0, i);
            assertEquals(4.5, Math.sqrt(orbit.x()*orbit.x() + orbit.y()*orbit.y() + orbit.z()*orbit.z()), 1e-9);
            var impact = GoldRitualSequence.fragment(GoldRitualSequence.impact(i), i);
            assertEquals(0, Math.sqrt(impact.x()*impact.x() + impact.y()*impact.y() + impact.z()*impact.z()), 1e-9);
        }
    }
}
