package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GoldFragmentCombatRulesTest {
    @Test void puffGuardsOnlyEnabledPhysicalFarmlandInteractions() {
        assertTrue(GoldFragmentCombatRules.protectsFarmland(true, true, false, true));
        assertFalse(GoldFragmentCombatRules.protectsFarmland(false, true, false, true));
        assertFalse(GoldFragmentCombatRules.protectsFarmland(true, false, false, true));
        assertFalse(GoldFragmentCombatRules.protectsFarmland(true, true, true, true));
        assertFalse(GoldFragmentCombatRules.protectsFarmland(true, true, false, false));
    }
    @Test void fireMeleeProcExcludesSelfAndDisabledAndUsesFifteenPercent() {
        assertTrue(GoldFragmentCombatRules.fireMelee(false, false, true, 0));
        assertTrue(GoldFragmentCombatRules.fireMelee(false, false, true, 14));
        assertFalse(GoldFragmentCombatRules.fireMelee(false, false, true, 15));
        assertFalse(GoldFragmentCombatRules.fireMelee(false, false, true, -1));
        assertFalse(GoldFragmentCombatRules.fireMelee(true, false, true, 0));
        assertFalse(GoldFragmentCombatRules.fireMelee(false, true, true, 0));
        assertFalse(GoldFragmentCombatRules.fireMelee(false, false, false, 0));
    }
    @Test void bowProcsRequireArrowsAndTheirOwnFragment() {
        assertTrue(GoldFragmentCombatRules.arrowProc(true, false, true, 14, 15));
        assertFalse(GoldFragmentCombatRules.arrowProc(true, false, true, 15, 15));
        assertTrue(GoldFragmentCombatRules.arrowProc(true, false, true, 19, 20));
        assertFalse(GoldFragmentCombatRules.arrowProc(true, false, true, 20, 20));
        assertFalse(GoldFragmentCombatRules.arrowProc(false, false, true, 0, 20));
        assertFalse(GoldFragmentCombatRules.arrowProc(true, true, true, 0, 20));
        assertFalse(GoldFragmentCombatRules.arrowProc(true, false, false, 0, 20));
        assertFalse(GoldFragmentCombatRules.arrowProc(true, false, true, -1, 20));
    }
}
