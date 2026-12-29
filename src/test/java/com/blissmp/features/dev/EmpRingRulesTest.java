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
}
