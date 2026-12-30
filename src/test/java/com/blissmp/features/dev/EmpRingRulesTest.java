package com.blissmp.features.dev;

import org.junit.jupiter.api.Test;
import java.util.HashSet;
import static org.junit.jupiter.api.Assertions.*;

class EmpRingRulesTest {
    @Test void reachAndColorMatchSource() {
        assertEquals(5.515, EmpRingRules.reach(1), 1e-9);
        assertEquals(28.9, EmpRingRules.reach(10), 1e-9);
        assertEquals((128 << 16) | (128 << 8) | 21, EmpRingRules.color(0, 0, 1));
        assertEquals((130 << 16) | (125 << 8) | 206, EmpRingRules.color(2, -3, 10));
    }
    @Test void sampledFootprintIsBoundedDistinctAndInsideAnnulus() {
        for (double size : new double[]{.25, 1, 5, 10}) {
            var columns = EmpRingRules.columns(size);
            assertFalse(columns.isEmpty());
            assertTrue(columns.size() <= EmpRingRules.MAX_COLUMNS);
            assertEquals(columns.size(), new HashSet<>(columns).size());
            for (var offset : columns) {
                double distance = Math.hypot(offset.x(), offset.z());
                assertTrue(distance >= 1.29 * size - 1);
                assertTrue(distance <= EmpRingRules.reach(size));
            }
        }
        assertTrue(EmpRingRules.columns(Double.NaN).isEmpty());
    }
    @Test void cliffShellsRequireExposedSolidAndRespectBound() {
        assertTrue(EmpRingRules.continueCliff(true, true, 1));
        assertTrue(EmpRingRules.continueCliff(true, true, 2));
        assertFalse(EmpRingRules.continueCliff(true, true, 3));
        assertFalse(EmpRingRules.continueCliff(false, true, 1));
        assertFalse(EmpRingRules.continueCliff(true, false, 1));
    }
    @Test void chunkTouchIncludesNeighborAcrossPositiveAndNegativeBoundaries() {
        assertTrue(EmpRingRules.touchesChunk(15, 0, new EmpRingRules.Offset(0, 0), 1, 0));
        assertFalse(EmpRingRules.touchesChunk(14, 0, new EmpRingRules.Offset(0, 0), 1, 0));
        assertTrue(EmpRingRules.touchesChunk(0, 0, new EmpRingRules.Offset(0, 0), -1, 0));
        assertFalse(EmpRingRules.touchesChunk(1, 1, new EmpRingRules.Offset(0, 0), -1, -1));
    }
}
