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
    @Test void groundFragmentsMustStayNearTheirReservedPositions() {
        assertTrue(GoldRitualDroppedInputs.withinDrift(0, 0, 0));
        assertTrue(GoldRitualDroppedInputs.withinDrift(0, 8, 0));
        assertFalse(GoldRitualDroppedInputs.withinDrift(8, 1, 0));
        assertFalse(GoldRitualDroppedInputs.withinDrift(Double.NaN, 0, 0));
        assertFalse(GoldRitualDroppedInputs.withinDrift(Double.POSITIVE_INFINITY, 0, 0));
    }
    @Test void groundRemovalMustBecomeInvalidOrDead() {
        assertTrue(GoldRitualDroppedInputs.removed(false, false));
        assertTrue(GoldRitualDroppedInputs.removed(true, true));
        assertFalse(GoldRitualDroppedInputs.removed(true, false));
    }
}
