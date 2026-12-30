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
    @Test void startupScanUsesSmallBoundedBatches() {
        assertEquals(4, EmpDisplayRules.startupBatchEnd(0, 10));
        assertEquals(8, EmpDisplayRules.startupBatchEnd(4, 10));
        assertEquals(10, EmpDisplayRules.startupBatchEnd(8, 10));
        assertTrue(EmpDisplayRules.MAX_STARTUP_CHUNKS <= 4096);
    }
}
