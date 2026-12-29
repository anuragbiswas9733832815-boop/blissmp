package com.blissmp.features.events;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class EnergySetRulesTest {
    @Test void appliesOnlyToMatchingPieceWithNoExistingEffect() {
        assertTrue(EnergySetRules.shouldApply("helmet", "helmet", false));
        assertFalse(EnergySetRules.shouldApply("helmet", "helmet", true));
        assertFalse(EnergySetRules.shouldApply("helmet", "boots", false));
        assertFalse(EnergySetRules.shouldApply("helmet", "", false));
        assertTrue(EnergySetRules.EFFECT_TICKS > 5);
        assertTrue(EnergySetRules.EFFECT_TICKS < 60);
    }
}
