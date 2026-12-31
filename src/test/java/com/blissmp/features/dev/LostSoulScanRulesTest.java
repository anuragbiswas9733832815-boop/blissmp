package com.blissmp.features.dev;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class LostSoulScanRulesTest {
    @Test void includesSphereBoundaryButNotBoundingBoxCorners() {
        assertTrue(LostSoulScanRules.withinRadius(0, 0, 0, 64));
        assertTrue(LostSoulScanRules.withinRadius(0, 64, 0, 64));
        assertFalse(LostSoulScanRules.withinRadius(64, 64, 0, 64));
        assertTrue(LostSoulScanRules.withinRadius(1200, 0, 1600, 2000));
        assertFalse(LostSoulScanRules.withinRadius(1200, 1, 1600, 2000));
    }

    @Test void rejectsInvalidInputs() {
        assertFalse(LostSoulScanRules.withinRadius(Double.NaN, 0, 0, 64));
        assertFalse(LostSoulScanRules.withinRadius(0, Double.POSITIVE_INFINITY, 0, 64));
        assertFalse(LostSoulScanRules.withinRadius(0, 0, 0, -1));
        assertFalse(LostSoulScanRules.withinRadius(0, 0, 0, Double.POSITIVE_INFINITY));
    }
}
