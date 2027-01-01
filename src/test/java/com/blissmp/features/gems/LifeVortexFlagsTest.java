package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LifeVortexFlagsTest {
    @Test void buildsExistingFireCompatibleKeysFromWrittenBlockIdentity() {
        assertEquals("-unbreakable::TUFF at -1, 64, 16 in world",
                LifeVortexFlags.key(1, "TUFF", -1, 64, 16, "world"));
        assertEquals("-unbreakable2::ACACIA_LOG at 2, -5, 0 in My World",
                LifeVortexFlags.key(2, "ACACIA_LOG", 2, -5, 0, "My World"));
        assertEquals("-unbreakable3::DEAD_TUBE_CORAL_BLOCK at 0, 0, 0 in w",
                LifeVortexFlags.key(3, "DEAD_TUBE_CORAL_BLOCK", 0, 0, 0, "w"));
        assertNull(LifeVortexFlags.key(0, "TUFF", 0, 0, 0, "world"));
        assertNull(LifeVortexFlags.key(4, "TUFF", 0, 0, 0, "world"));
        assertNull(LifeVortexFlags.key(1, null, 0, 0, 0, "world"));
    }

    @Test void leavesExistingOrChangedFlagsAlone() {
        assertTrue(LifeVortexFlags.canClaim(false));
        assertFalse(LifeVortexFlags.canClaim(true));
        assertTrue(LifeVortexFlags.shouldClear(true));
        assertFalse(LifeVortexFlags.shouldClear(false));
        assertFalse(LifeVortexFlags.shouldClear(null));
        assertFalse(LifeVortexFlags.shouldClear("true"));
    }

    @Test void categoriesMapToTheirSourceFlags() {
        assertEquals(2, LifeVortexFlags.kind("plant"));
        assertEquals(2, LifeVortexFlags.kind("wood"));
        assertEquals(3, LifeVortexFlags.kind("leaves"));
        assertEquals(1, LifeVortexFlags.kind("terrain"));
        assertEquals(0, LifeVortexFlags.kind("water"));
        assertEquals(0, LifeVortexFlags.kind(null));
    }
}
