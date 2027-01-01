package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class StrengthBountyTrailTest {
    @Test void sourceSpacingAndSixteenPointLimit() {
        assertEquals(0, StrengthBountyTrail.steps(0));
        assertEquals(0, StrengthBountyTrail.steps(.39));
        assertEquals(1, StrengthBountyTrail.steps(.4));
        assertEquals(2, StrengthBountyTrail.steps(.8));
        assertEquals(16, StrengthBountyTrail.steps(6.5));
        assertEquals(16, StrengthBountyTrail.steps(100));
        assertEquals(0, StrengthBountyTrail.steps(Double.NaN));
        assertEquals(0, StrengthBountyTrail.steps(Double.POSITIVE_INFINITY));
        assertEquals(0, StrengthBountyTrail.steps(-1));
    }

    @Test void normalizesHeadDirectionToFourTenthsAndRejectsInvalidVectors() {
        assertArrayEquals(new double[] {.24, .32, 0}, StrengthBountyTrail.step(3, 4, 0), 1e-12);
        assertArrayEquals(new double[] {0, 0, -.4}, StrengthBountyTrail.step(0, 0, -5), 1e-12);
        assertNull(StrengthBountyTrail.step(0, 0, 0));
        assertNull(StrengthBountyTrail.step(Double.NaN, 0, 0));
        assertNull(StrengthBountyTrail.step(Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE));
        assertEquals(5, StrengthBountyTrail.distance(3, 4, 0), 1e-12);
    }
}
