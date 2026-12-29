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
