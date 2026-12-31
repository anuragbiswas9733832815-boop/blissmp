package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GoldRitualModelsTest {
    @Test void wireFragmentAndFrameRangesMatchSourceWithoutOverlap() {
        for (int stage = 0; stage <= 7; stage++) assertEquals(700 + stage, GoldRitualModels.frame(stage));
        for (int id = 1; id <= 7; id++) assertEquals(707 + id, GoldRitualModels.fragment(id));
        assertEquals(10, GoldRitualModels.RECEPTACLE);
        assertThrows(IllegalArgumentException.class, () -> GoldRitualModels.frame(-1));
        assertThrows(IllegalArgumentException.class, () -> GoldRitualModels.frame(8));
        assertThrows(IllegalArgumentException.class, () -> GoldRitualModels.fragment(0));
        assertThrows(IllegalArgumentException.class, () -> GoldRitualModels.fragment(8));
    }
}
