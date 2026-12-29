package com.blissmp.features.events;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class EnergyGamesArmorRulesTest {
    @Test void onlyNetheriteArmorIsConverted() {
        assertEquals("DIAMOND_HELMET", EnergyGamesArmorRules.diamondType("NETHERITE_HELMET"));
        assertEquals("DIAMOND_CHESTPLATE", EnergyGamesArmorRules.diamondType("NETHERITE_CHESTPLATE"));
        assertEquals("DIAMOND_LEGGINGS", EnergyGamesArmorRules.diamondType("NETHERITE_LEGGINGS"));
        assertEquals("DIAMOND_BOOTS", EnergyGamesArmorRules.diamondType("NETHERITE_BOOTS"));
        assertNull(EnergyGamesArmorRules.diamondType("NETHERITE_SWORD"));
        assertNull(EnergyGamesArmorRules.diamondType("DIAMOND_HELMET"));
        assertNull(EnergyGamesArmorRules.diamondType("AIR"));
    }
}
