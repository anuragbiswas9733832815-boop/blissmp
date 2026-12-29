package com.blissmp.features.vows;

import org.bukkit.Material;
import org.bukkit.entity.EntityType;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LifeVowPassiveRulesTest {
    @Test void identifiesOnlyUpdatedUndead() {
        assertTrue(LifeVowPassiveRules.undead(EntityType.WITHER));
        assertTrue(LifeVowPassiveRules.undead(EntityType.ZOMBIFIED_PIGLIN));
        assertTrue(LifeVowPassiveRules.undead(EntityType.ZOGLIN));
        assertFalse(LifeVowPassiveRules.undead(EntityType.CREEPER));
        assertFalse(LifeVowPassiveRules.undead(EntityType.PLAYER));
    }
    @Test void bonemealExcludesSourceTerrain() {
        assertFalse(LifeVowPassiveRules.bonemealTarget(Material.GRASS_BLOCK));
        assertFalse(LifeVowPassiveRules.bonemealTarget(Material.SAND));
        assertFalse(LifeVowPassiveRules.bonemealTarget(Material.GRAVEL));
        assertFalse(LifeVowPassiveRules.bonemealTarget(Material.MOSS_BLOCK));
        assertTrue(LifeVowPassiveRules.bonemealTarget(Material.WHEAT));
    }
    @Test void appleLevelsAndSaturation() {
        assertEquals(1, LifeVowPassiveRules.absorptionAmplifier(Material.GOLDEN_APPLE));
        assertEquals(4, LifeVowPassiveRules.absorptionAmplifier(Material.ENCHANTED_GOLDEN_APPLE));
        assertEquals(-1, LifeVowPassiveRules.absorptionAmplifier(Material.BREAD));
        assertEquals(12f, LifeVowPassiveRules.doubledSaturation(6f));
        assertEquals(20f, LifeVowPassiveRules.doubledSaturation(13f));
        assertEquals(0f, LifeVowPassiveRules.doubledSaturation(-1f));
    }
}
