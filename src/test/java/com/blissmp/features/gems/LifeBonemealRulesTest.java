package com.blissmp.features.gems;

import org.bukkit.Material;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LifeBonemealRulesTest {
    @Test void excludesTheFourSourceTerrainTypes() {
        assertFalse(LifeBonemealRules.target(null));
        assertFalse(LifeBonemealRules.target(Material.GRASS_BLOCK));
        assertFalse(LifeBonemealRules.target(Material.SAND));
        assertFalse(LifeBonemealRules.target(Material.GRAVEL));
        assertFalse(LifeBonemealRules.target(Material.MOSS_BLOCK));
        assertTrue(LifeBonemealRules.target(Material.WHEAT));
    }

    @Test void requiresEveryDeferredCondition() {
        assertTrue(LifeBonemealRules.commit(true, true, true, true, true, true, true, true, true, true));
        assertFalse(LifeBonemealRules.commit(false, true, true, true, true, true, true, true, true, true));
        assertFalse(LifeBonemealRules.commit(true, false, true, true, true, true, true, true, true, true));
        assertFalse(LifeBonemealRules.commit(true, true, false, true, true, true, true, true, true, true));
        assertFalse(LifeBonemealRules.commit(true, true, true, false, true, true, true, true, true, true));
        assertFalse(LifeBonemealRules.commit(true, true, true, true, false, true, true, true, true, true));
        assertFalse(LifeBonemealRules.commit(true, true, true, true, true, false, true, true, true, true));
        assertFalse(LifeBonemealRules.commit(true, true, true, true, true, true, false, true, true, true));
        assertFalse(LifeBonemealRules.commit(true, true, true, true, true, true, true, false, true, true));
        assertFalse(LifeBonemealRules.commit(true, true, true, true, true, true, true, true, false, true));
        assertFalse(LifeBonemealRules.commit(true, true, true, true, true, true, true, true, true, false));
    }
}
