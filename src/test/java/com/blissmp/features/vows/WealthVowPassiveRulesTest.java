package com.blissmp.features.vows;

import org.bukkit.Material;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class WealthVowPassiveRulesTest {
    @Test void matchesUpdatedOreCatalog() {
        assertTrue(WealthVowPassiveRules.bonusOre(Material.DEEPSLATE_DIAMOND_ORE));
        assertTrue(WealthVowPassiveRules.bonusOre(Material.NETHER_QUARTZ_ORE));
        assertTrue(WealthVowPassiveRules.bonusOre(Material.NETHER_GOLD_ORE));
        assertFalse(WealthVowPassiveRules.bonusOre(Material.ANCIENT_DEBRIS));
        assertFalse(WealthVowPassiveRules.bonusOre(Material.STONE));
    }

    @Test void doublesExperienceWithoutOverflow() {
        assertEquals(20, WealthVowPassiveRules.doubledExperience(10));
        assertEquals(-20, WealthVowPassiveRules.doubledExperience(-10));
        assertEquals(Integer.MAX_VALUE, WealthVowPassiveRules.doubledExperience(Integer.MAX_VALUE));
        assertEquals(Integer.MIN_VALUE, WealthVowPassiveRules.doubledExperience(Integer.MIN_VALUE));
    }
}
