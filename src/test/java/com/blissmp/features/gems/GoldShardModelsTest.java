package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import java.util.HashSet;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

class GoldShardModelsTest {
    @Test void sourceModelRangesAreDistinctForAllEightGems() {
        Set<Integer> values = new HashSet<>();
        for (int i = 0; i < GoldShardModels.GEMS.size(); i++) {
            String gem = GoldShardModels.GEMS.get(i);
            assertEquals(i * 6 + 1, GoldShardModels.model(gem, 1));
            assertEquals(i * 6 + 6, GoldShardModels.model(gem, 6));
            for (int stage = 1; stage <= 6; stage++) assertTrue(values.add(GoldShardModels.model(gem, stage)));
        }
        assertEquals(48, values.size());
        assertEquals(7, GoldShardModels.model("FIRE", 1));
        assertEquals(-1, GoldShardModels.model("gold", 1));
        assertEquals(-1, GoldShardModels.model(null, 1));
        assertEquals(-1, GoldShardModels.model("fire", 7));
    }

    @Test void harvestAnimationTimingMatchesSourceBoundaries() {
        assertEquals(0, GoldHarvestTiming.rise(0), 1e-9);
        assertEquals(.75, GoldHarvestTiming.rise(20), 1e-9);
        assertFalse(GoldHarvestTiming.ringDue(19, 0));
        assertTrue(GoldHarvestTiming.ringDue(20, 0));
        assertTrue(GoldHarvestTiming.ringDue(79, 3));
        assertFalse(GoldHarvestTiming.ringDue(80, 3));
        assertEquals(0, GoldHarvestTiming.descent(320), 1e-9);
        assertEquals(.5, GoldHarvestTiming.descent(327), 1e-9);
        assertEquals(1, GoldHarvestTiming.descent(334), 1e-9);
        assertEquals(334, GoldHarvestTiming.DURATION);
    }

    @Test void harvestMotionAndTrailsMatchScriptMath() {
        assertEquals(.03, GoldHarvestTiming.wobble(0, 0), 1e-9);
        for (int tick = 0; tick < 300; tick++) {
            for (int shard = 0; shard < 4; shard++) {
                assertTrue(Math.abs(GoldHarvestTiming.wobble(tick, shard * 1.3)) <= 1.2);
            }
        }
        assertTrue(GoldHarvestTiming.shardProgress(299, 1) < 0);
        assertEquals(.01, GoldHarvestTiming.shardProgress(300, 1), 1e-9);
        assertEquals(0, GoldHarvestTiming.smoothstep(0), 1e-9);
        assertEquals(.5, GoldHarvestTiming.smoothstep(.5), 1e-9);
        assertEquals(1, GoldHarvestTiming.smoothstep(1), 1e-9);
    }

    @Test void builderMasksRetainSourceOrderAndAllCombinations() {
        var all = GoldGemFeature.goldGemHarvestList(255);
        assertEquals(java.util.List.of("strength", "fire", "speed", "wealth", "flux", "astra", "life", "puff"), all);
        for (int mask = 0; mask < 256; mask++) {
            var chosen = GoldGemFeature.goldGemHarvestList(mask);
            assertEquals(Integer.bitCount(mask), chosen.size());
            assertEquals(mask, GoldGemFeature.goldGemIndex(chosen));
        }
    }

    @Test void shardGuidePositionsNeverUseBottomRowOrNinthColumn() {
        Set<Integer> slots = new HashSet<>();
        for (int gem = 0; gem < 8; gem++) for (int stage = 1; stage <= 4; stage++) {
            int slot = GoldShardModels.slot(gem, stage);
            assertTrue(slot < 36);
            assertTrue(slot % 9 < 8);
            assertTrue(slots.add(slot));
        }
        assertEquals(32, slots.size());
        assertEquals(-1, GoldShardModels.slot(8, 1));
        assertEquals(-1, GoldShardModels.slot(0, 5));
    }
}
