package com.blissmp.features.events;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class EnchantedObsidianVisualStyleTest {
    @Test void displayRequiresExplicitOptIn() {
        assertFalse(EnchantedObsidianVisualStyle.useItemDisplay(null));
        assertFalse(EnchantedObsidianVisualStyle.useItemDisplay("legacy"));
        assertFalse(EnchantedObsidianVisualStyle.useItemDisplay("unknown"));
        assertTrue(EnchantedObsidianVisualStyle.useItemDisplay("item-display"));
        assertTrue(EnchantedObsidianVisualStyle.useItemDisplay("  ITEM-DISPLAY  "));
    }
}
