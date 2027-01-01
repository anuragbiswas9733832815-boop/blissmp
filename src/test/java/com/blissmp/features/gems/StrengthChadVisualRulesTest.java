package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class StrengthChadVisualRulesTest {
    @Test void offsetsFollowFacingAndSourceHalfBlockSides() {
        assertArrayEquals(new double[] {0, .6}, StrengthChadVisualRules.offset(0, .6, 0), 1e-9);
        assertArrayEquals(new double[] {-.5, .4}, StrengthChadVisualRules.offset(0, .4, .5), 1e-9);
        assertArrayEquals(new double[] {.5, .4}, StrengthChadVisualRules.offset(0, .4, -.5), 1e-9);
        assertArrayEquals(new double[] {-.4, -.5}, StrengthChadVisualRules.offset(90, .4, .5), 1e-9);
        assertNull(StrengthChadVisualRules.offset(Double.NaN, .4, .5));
        assertNull(StrengthChadVisualRules.offset(0, Double.POSITIVE_INFINITY, .5));
    }

    @Test void sourceCounterPatternsArePreserved() {
        boolean[][] expected = {{false, false, false}, {false, false, true},
                {true, false, true}, {true, true, true}};
        for (int counter = 0; counter < 4; counter++)
            for (int index = 0; index < 3; index++)
                assertEquals(Boolean.valueOf(expected[counter][index]), StrengthChadVisualRules.dust(counter, index));
        assertNull(StrengthChadVisualRules.dust(-1, 0));
        assertNull(StrengthChadVisualRules.dust(4, 0));
        assertNull(StrengthChadVisualRules.dust(0, 3));
    }
}
