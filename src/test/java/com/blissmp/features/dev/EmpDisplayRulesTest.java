package com.blissmp.features.dev;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class EmpDisplayRulesTest {
    @Test void validatesSizesAndClearDistance() {
        assertTrue(EmpDisplayRules.validSize(.25));
        assertTrue(EmpDisplayRules.validSize(10));
        assertFalse(EmpDisplayRules.validSize(.24));
        assertFalse(EmpDisplayRules.validSize(10.01));
        assertFalse(EmpDisplayRules.validSize(Double.NaN));
        assertFalse(EmpDisplayRules.validSize(Double.POSITIVE_INFINITY));
        assertTrue(EmpDisplayRules.inClearRadius(120 * 120));
        assertFalse(EmpDisplayRules.inClearRadius(120 * 120 + 1));
    }
}
