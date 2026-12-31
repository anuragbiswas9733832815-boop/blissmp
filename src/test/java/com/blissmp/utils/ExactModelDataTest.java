package com.blissmp.utils;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ExactModelDataTest {
    @Test void acceptsIntegralFiniteValues() {
        assertEquals(708, ExactModelData.integer(708f));
        assertEquals(714, ExactModelData.integer(714f));
        assertEquals(720, ExactModelData.integer(720f));
        assertEquals(-1, ExactModelData.integer(-1f));
        assertEquals(0, ExactModelData.integer(-0f));
        assertEquals(Integer.MIN_VALUE, ExactModelData.integer((float) Integer.MIN_VALUE));
    }
    @Test void neverRoundsOrClampsAmbiguousModels() {
        assertNull(ExactModelData.integer(707.6f));
        assertNull(ExactModelData.integer(720.1f));
        assertNull(ExactModelData.integer(Float.NaN));
        assertNull(ExactModelData.integer(Float.POSITIVE_INFINITY));
        assertNull(ExactModelData.integer(Float.NEGATIVE_INFINITY));
        assertNull(ExactModelData.integer((float) Integer.MAX_VALUE));
        assertNull(ExactModelData.integer(null));
    }
}
