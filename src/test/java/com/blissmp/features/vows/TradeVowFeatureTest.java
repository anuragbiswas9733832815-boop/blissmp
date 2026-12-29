package com.blissmp.features.vows;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class TradeVowFeatureTest {
    @Test
    void cooldownMatchesEnergyScalingWithMinimum() {
        assertEquals(30, TradeVowFeature.cooldownSeconds(10));
        assertEquals(30, TradeVowFeature.cooldownSeconds(9));
        assertEquals(150, TradeVowFeature.cooldownSeconds(5));
        assertEquals(300, TradeVowFeature.cooldownSeconds(0));
    }

    @Test
    void repeatedTradesIncreaseRiskWithoutOverflow() {
        assertEquals(0, TradeVowFeature.riskPercent(0));
        assertEquals(5, TradeVowFeature.riskPercent(1));
        assertEquals(50, TradeVowFeature.riskPercent(10));
        assertEquals(100, TradeVowFeature.riskPercent(Integer.MAX_VALUE));
    }
}
