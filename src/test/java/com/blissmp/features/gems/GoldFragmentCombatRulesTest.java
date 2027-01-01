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
    @Test void legacySettingsOverrideConfigAndInvalidValuesDoNotFallThrough() {
        assertTrue(Double.isNaN(GoldFragmentCombatRules.setting(null, null)));
        assertEquals(.5, GoldFragmentCombatRules.setting(null, .5));
        assertEquals(2, GoldFragmentCombatRules.setting(2, .5));
        assertEquals(Double.NEGATIVE_INFINITY, GoldFragmentCombatRules.setting("bad", .5));
        assertEquals(Double.NEGATIVE_INFINITY, GoldFragmentCombatRules.setting(Double.NaN, 4));
        assertEquals(Double.NEGATIVE_INFINITY, GoldFragmentCombatRules.setting(null, Double.POSITIVE_INFINITY));
    }
    @Test void dolphinDurationsAreOptionalBoundedAndRespectLegacyPrecedence() {
        assertEquals(0, GoldFragmentCombatRules.dolphinTicks(null, null));
        assertEquals(40, GoldFragmentCombatRules.dolphinTicks(null, 2));
        assertEquals(30, GoldFragmentCombatRules.dolphinTicks(1.5, 2));
        assertEquals(1, GoldFragmentCombatRules.dolphinTicks(null, .05));
        assertEquals(1200, GoldFragmentCombatRules.dolphinTicks(null, 60));
        assertEquals(0, GoldFragmentCombatRules.dolphinTicks(null, .01));
        assertEquals(0, GoldFragmentCombatRules.dolphinTicks(null, 60.01));
        assertEquals(0, GoldFragmentCombatRules.dolphinTicks(-1, 2));
        assertEquals(0, GoldFragmentCombatRules.dolphinTicks(Double.NaN, 2));
        assertEquals(0, GoldFragmentCombatRules.dolphinTicks("bad", 2));
    }
    @Test void lifeBonusRejectsUnsetNegativeAndOverflow() {
        assertEquals(15, GoldFragmentCombatRules.lifeDamage(10, .5));
        assertEquals(10, GoldFragmentCombatRules.lifeDamage(10, 0));
        assertTrue(Double.isNaN(GoldFragmentCombatRules.lifeDamage(10, Double.NaN)));
        assertTrue(Double.isNaN(GoldFragmentCombatRules.lifeDamage(10, -1)));
        assertTrue(Double.isNaN(GoldFragmentCombatRules.lifeDamage(Double.MAX_VALUE, 2)));
    }
    @Test void conductionAccumulatesPerTargetAndPreservesSourceOvershoot() {
        assertEquals(.5, GoldFragmentCombatRules.conduction(3, false, .5, 4));
        assertEquals(1, GoldFragmentCombatRules.conduction(.5, true, .5, 4));
        assertEquals(4.2, GoldFragmentCombatRules.conduction(3.7, true, .5, 4), 1e-9);
        assertEquals(4.2, GoldFragmentCombatRules.conduction(4.2, true, .5, 4), 1e-9);
        assertEquals(5, GoldFragmentCombatRules.conduction(4, true, 1, Double.NaN));
        assertEquals(.5, GoldFragmentCombatRules.conduction(Double.NaN, true, .5, 4));
    }
    @Test void conductionRejectsInvalidOrOverflowingValues() {
        assertTrue(Double.isNaN(GoldFragmentCombatRules.conduction(0, false, Double.NaN, 4)));
        assertTrue(Double.isNaN(GoldFragmentCombatRules.conduction(0, false, -1, 4)));
        assertTrue(Double.isNaN(GoldFragmentCombatRules.conduction(0, false, .5, Double.POSITIVE_INFINITY)));
        assertTrue(Double.isNaN(GoldFragmentCombatRules.conduction(0, false, .5, -1)));
        assertTrue(Double.isNaN(GoldFragmentCombatRules.conduction(Double.MAX_VALUE, true, Double.MAX_VALUE, Double.NaN)));
    }
    @Test void conductionCommitRequiresUnchangedRevisionAndBothSavedValues() {
        assertTrue(GoldFragmentCombatRules.conductionSnapshot(true, null, null, null, null));
        assertTrue(GoldFragmentCombatRules.conductionSnapshot(true, "target", "target", 1.0, 1.0));
        assertFalse(GoldFragmentCombatRules.conductionSnapshot(false, "target", "target", 1.0, 1.0));
        assertFalse(GoldFragmentCombatRules.conductionSnapshot(true, "target", "other", 1.0, 1.0));
        assertFalse(GoldFragmentCombatRules.conductionSnapshot(true, "target", "target", 1.0, 2.0));
        assertFalse(GoldFragmentCombatRules.conductionSnapshot(true, null, "target", null, null));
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
