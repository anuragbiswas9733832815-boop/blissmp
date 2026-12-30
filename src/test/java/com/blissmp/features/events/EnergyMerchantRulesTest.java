package com.blissmp.features.events;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class EnergyMerchantRulesTest {
    @Test void openingRequiresBothParticipantsAvailableInSameWorld() {
        assertTrue(EnergyMerchantRules.mayOpen(true, true, true, true));
        assertFalse(EnergyMerchantRules.mayOpen(false, true, true, true));
        assertFalse(EnergyMerchantRules.mayOpen(true, false, true, true));
        assertFalse(EnergyMerchantRules.mayOpen(true, true, false, true));
        assertFalse(EnergyMerchantRules.mayOpen(true, true, true, false));
    }
}
