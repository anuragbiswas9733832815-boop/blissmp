package com.blissmp.features;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SwapPaymentRulesTest {
    @Test void preservesAgreedCostAndRequiresFreshOfferIfCostIncreases() {
        assertEquals(SwapPaymentRules.Action.FREE, SwapPaymentRules.resolve(false, false));
        assertEquals(SwapPaymentRules.Action.REOFFER, SwapPaymentRules.resolve(false, true));
        assertEquals(SwapPaymentRules.Action.CONSUME, SwapPaymentRules.resolve(true, true));
        assertEquals(SwapPaymentRules.Action.CONSUME, SwapPaymentRules.resolve(true, false));
    }
}
