package com.blissmp.features;

import org.bukkit.Material;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AuratusHudRulesTest {
    @Test void acceptsOnlyTheTwoUpdatedMaterialAndModelPairs() {
        assertTrue(AuratusHudRules.matchesModel(Material.COMMAND_BLOCK, 1));
        assertTrue(AuratusHudRules.matchesModel(Material.REPEATING_COMMAND_BLOCK, 101));
        assertFalse(AuratusHudRules.matchesModel(Material.COMMAND_BLOCK, 101));
        assertFalse(AuratusHudRules.matchesModel(Material.REPEATING_COMMAND_BLOCK, 1));
        assertFalse(AuratusHudRules.matchesModel(Material.CHAIN_COMMAND_BLOCK, 1));
        assertFalse(AuratusHudRules.matchesModel(Material.COMMAND_BLOCK, null));
        assertFalse(AuratusHudRules.matchesModel(null, 1));
    }
}
