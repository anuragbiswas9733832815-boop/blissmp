package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GoldRitualVerificationTest {
    @Test void inventoryReceiptRequiresEverySlotToMatch() {
        assertTrue(GoldRitualInventory.matches(new Object[]{"core", null, "reward"}, new Object[]{"core", null, "reward"}));
        assertFalse(GoldRitualInventory.matches(new Object[]{"core", null, "reward"}, new Object[]{"core", "extra", "reward"}));
        assertFalse(GoldRitualInventory.matches(new Object[]{"core"}, new Object[]{}));
        assertFalse(GoldRitualInventory.matches(null, null));
    }
    @Test void groundRemovalMustBecomeInvalidOrDead() {
        assertTrue(GoldRitualDroppedInputs.removed(false, false));
        assertTrue(GoldRitualDroppedInputs.removed(true, true));
        assertFalse(GoldRitualDroppedInputs.removed(true, false));
    }
}
