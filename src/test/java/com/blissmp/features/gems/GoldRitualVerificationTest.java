package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GoldRitualVerificationTest {
    @Test void inventoryReceiptRequiresEverySlotToMatch() {
        java.util.function.Predicate<String> empty = value -> value == null || value.equals("AIR");
        assertTrue(GoldRitualInventory.matchesSlots(new String[]{"core", null, "reward"}, new String[]{"core", "AIR", "reward"}, empty));
        assertTrue(GoldRitualInventory.matchesSlots(new String[]{"AIR"}, new String[]{null}, empty));
        assertFalse(GoldRitualInventory.matchesSlots(new String[]{"core", null, "reward"}, new String[]{"core", "extra", "reward"}, empty));
        assertFalse(GoldRitualInventory.matchesSlots(new String[]{"core"}, new String[]{}, empty));
        assertFalse(GoldRitualInventory.matchesSlots(null, null, empty));
    }
    @Test void groundRemovalMustBecomeInvalidOrDead() {
        assertTrue(GoldRitualDroppedInputs.removed(false, false));
        assertTrue(GoldRitualDroppedInputs.removed(true, true));
        assertFalse(GoldRitualDroppedInputs.removed(true, false));
    }
}
