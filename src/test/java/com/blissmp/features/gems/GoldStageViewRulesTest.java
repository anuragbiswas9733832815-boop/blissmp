package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GoldStageViewRulesTest {
    @Test void onlyRealStagesAreClickable() {
        assertEquals(0, GoldStageViewRules.stage(1, 0));
        assertEquals(44, GoldStageViewRules.stage(1, 44));
        assertEquals(225, GoldStageViewRules.stage(6, 0));
        assertEquals(255, GoldStageViewRules.stage(6, 30));
        assertEquals(-1, GoldStageViewRules.stage(6, 31));
        assertEquals(-1, GoldStageViewRules.stage(0, 0));
        assertEquals(-1, GoldStageViewRules.stage(7, 0));
        assertFalse(GoldStageViewRules.isAction(6, 31));
    }

    @Test void arrowsExistOnlyWhereDisplayed() {
        assertFalse(GoldStageViewRules.isAction(1, 45));
        assertTrue(GoldStageViewRules.isAction(1, 53));
        assertTrue(GoldStageViewRules.isAction(6, 45));
        assertFalse(GoldStageViewRules.isAction(6, 53));
        assertFalse(GoldStageViewRules.isAction(3, 49));
        assertFalse(GoldStageViewRules.isAction(7, 45));
    }
}
