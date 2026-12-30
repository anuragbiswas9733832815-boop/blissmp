package com.blissmp.features;

import org.junit.jupiter.api.Test;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

class GemSlotRulesTest {
    @Test void prefersOffhandThenFirstStorageSlotAndIgnoresArmor() {
        assertEquals(40, GemSlotRules.firstGem(Set.of(1, 40)::contains));
        assertEquals(1, GemSlotRules.firstGem(Set.of(8, 1, 36)::contains));
        assertEquals(-1, GemSlotRules.firstGem(Set.of(36, 37, 38, 39)::contains));
        assertEquals(-1, GemSlotRules.firstGem(slot -> false));
    }
}
