package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FireCrispRulesTest {
    @Test void doubleClickRequiresLessThanTwoTenthsOfASecond() {
        assertFalse(FireCrispRules.doubleClick(null, 1000));
        assertTrue(FireCrispRules.doubleClick(1000L, 1000));
        assertTrue(FireCrispRules.doubleClick(1000L, 1199));
        assertFalse(FireCrispRules.doubleClick(1000L, 1200));
        assertFalse(FireCrispRules.doubleClick(1000L, 999));
        assertFalse(FireCrispRules.doubleClick(Long.MIN_VALUE, Long.MAX_VALUE));
    }
    @Test void tallGrassUsesVineCategoryRatherThanSmallPlantCategory() {
        assertEquals("tall", FireCrispRules.plantCategory("TALL_GRASS"));
        for (String name : new String[]{"SHORT_GRASS", "FERN", "LARGE_FERN", "DEAD_BUSH", "SEAGRASS"})
            assertEquals("plant", FireCrispRules.plantCategory(name));
        assertEquals("", FireCrispRules.plantCategory("STONE"));
    }
}
