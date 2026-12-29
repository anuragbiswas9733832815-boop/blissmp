package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LifeGemHealthTest {
    @Test
    void dragonEggSetsUpdatedBaseAndDragonGamesHeartsAreAdded() {
        assertEquals(10.0, LifeGemFeature.normalMaxHearts(false, null));
        assertEquals(20.0, LifeGemFeature.normalMaxHearts(true, null));
        assertEquals(13.0, LifeGemFeature.normalMaxHearts(false, 3));
        assertEquals(23.0, LifeGemFeature.normalMaxHearts(true, 3));
        assertEquals(20.0, LifeGemFeature.normalMaxHearts(true, "invalid"));
    }
}
