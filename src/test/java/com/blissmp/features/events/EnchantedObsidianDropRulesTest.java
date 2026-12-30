package com.blissmp.features.events;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class EnchantedObsidianDropRulesTest {
    @Test void missingOrEmptyTemplatesCannotConsumeTheBlock() {
        assertFalse(EnchantedObsidianDropRules.usable(false, true, 0));
        assertFalse(EnchantedObsidianDropRules.usable(true, true, 1));
        assertFalse(EnchantedObsidianDropRules.usable(true, false, 0));
        assertTrue(EnchantedObsidianDropRules.usable(true, false, 1));
    }
    @Test void customDropRequiresAllowedBreakAndSuppressedVanillaDrops() {
        assertFalse(EnchantedObsidianDropRules.customDrop(false, false, false));
        assertFalse(EnchantedObsidianDropRules.customDrop(true, true, false));
        assertFalse(EnchantedObsidianDropRules.customDrop(true, false, true));
        assertTrue(EnchantedObsidianDropRules.customDrop(true, false, false));
    }
}
