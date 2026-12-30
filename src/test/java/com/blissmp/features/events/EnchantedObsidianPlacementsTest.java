package com.blissmp.features.events;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class EnchantedObsidianPlacementsTest {
    @Test void checksAreSingleUseAndScopedToTheirBlock() {
        var placements = new EnchantedObsidianPlacements();
        Object a = placements.begin("a");
        Object b = placements.begin("b");
        assertTrue(placements.take("a", a));
        assertFalse(placements.take("a", a));
        assertTrue(placements.take("b", b));
    }
    @Test void laterChangesInvalidateOnlyTheirOwnPendingCheck() {
        var placements = new EnchantedObsidianPlacements();
        Object a = placements.begin("a");
        Object replacement = placements.begin("a");
        Object b = placements.begin("b");
        assertFalse(placements.take("a", a));
        assertTrue(placements.take("a", replacement));
        placements.invalidate("b");
        assertFalse(placements.take("b", b));
        Object c = placements.begin("c");
        placements.clear();
        assertFalse(placements.take("c", c));
    }
}
