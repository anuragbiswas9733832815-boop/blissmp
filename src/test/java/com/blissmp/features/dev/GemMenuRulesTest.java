package com.blissmp.features.dev;

import static org.junit.jupiter.api.Assertions.*;
import org.bukkit.event.inventory.ClickType;
import org.junit.jupiter.api.Test;

class GemMenuRulesTest {
    @Test void onlyUncancelledTopLeftAndRightClicksActivate() {
        assertTrue(GemMenuRules.activate(false, true, ClickType.LEFT));
        assertTrue(GemMenuRules.activate(false, true, ClickType.RIGHT));
        assertFalse(GemMenuRules.activate(true, true, ClickType.LEFT));
        assertFalse(GemMenuRules.activate(false, false, ClickType.LEFT));
        for (ClickType click : new ClickType[] {ClickType.SHIFT_LEFT, ClickType.SHIFT_RIGHT,
                ClickType.NUMBER_KEY, ClickType.DOUBLE_CLICK, ClickType.DROP, ClickType.MIDDLE}) {
            assertFalse(GemMenuRules.activate(false, true, click));
        }
    }

    @Test void deferredTransitionRequiresEverySessionCheck() {
        assertTrue(GemMenuRules.deferred(true, true, true, true));
        assertFalse(GemMenuRules.deferred(false, true, true, true));
        assertFalse(GemMenuRules.deferred(true, false, true, true));
        assertFalse(GemMenuRules.deferred(true, true, false, true));
        assertFalse(GemMenuRules.deferred(true, true, true, false));
    }
}
