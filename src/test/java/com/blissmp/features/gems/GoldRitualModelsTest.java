package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GoldRitualModelsTest {
    @Test void coreModelsGlowAndWheelBoundsMatchSource() {
        assertEquals(720, GoldRitualModels.CORE);
        assertEquals(721, GoldRitualModels.WHEEL_CORE);
        assertEquals(0xffaa00, GoldRitualModels.GOLD_GLOW_RGB);
        assertEquals(.7f, GoldRitualModels.WHEEL_CORE_BOUNDS);
        assertEquals(.45f, GoldRitualModels.WHEEL_FRAGMENT_BOUNDS);
    }
    @Test void crownSparkModelsFollowSourceStages() {
        for (int age = 0; age < 32; age++) assertEquals(1 + age / 4, GoldRitualModels.crownSpark(age));
        assertThrows(IllegalArgumentException.class, () -> GoldRitualModels.crownSpark(-1));
        assertThrows(IllegalArgumentException.class, () -> GoldRitualModels.crownSpark(32));
    }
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
