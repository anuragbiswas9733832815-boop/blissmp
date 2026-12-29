package com.blissmp.features.events;

import org.junit.jupiter.api.Test;
import java.util.HashMap;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class DeathRecoveryUnitsTest {
    @Test void awakeningAndOrdinaryGoldNeverMaskEachOther() {
        String ordinary = DeathSystemFeature.goldIdentity(false);
        String awakened = DeathSystemFeature.goldIdentity(true);
        assertNotEquals(ordinary, awakened);
        Map<String, Integer> present = new HashMap<>();
        present.put(ordinary, 1);
        assertEquals(1, DeathSystemFeature.consumeAvailableGemUnits(present, awakened, 1));
        assertEquals(0, DeathSystemFeature.consumeAvailableGemUnits(present, ordinary, 1));
    }

    @Test void splitOrMergedStacksReconcileByTotalQuantity() {
        Map<String, Integer> present = new HashMap<>();
        present.put("gold", 3);
        assertEquals(0, DeathSystemFeature.consumeAvailableGemUnits(present, "gold", 1));
        assertEquals(0, DeathSystemFeature.consumeAvailableGemUnits(present, "gold", 2));
        assertEquals(2, DeathSystemFeature.consumeAvailableGemUnits(present, "gold", 2));
        present.put("fire", 2);
        assertEquals(1, DeathSystemFeature.consumeAvailableGemUnits(present, "fire", 3));
        assertEquals(0, DeathSystemFeature.consumeAvailableGemUnits(present, "fire", -1));
    }
}
