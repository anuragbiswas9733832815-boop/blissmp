package com.blissmp.features.dev;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class LostSoulBeginningRulesTest {
    @Test void runs240FramesAndOnlyShowsCircleInSecondHalf() {
        assertFalse(LostSoulBeginningRules.renderFrame(0));
        assertTrue(LostSoulBeginningRules.renderFrame(1));
        assertTrue(LostSoulBeginningRules.renderFrame(240));
        assertFalse(LostSoulBeginningRules.renderFrame(241));
        assertFalse(LostSoulBeginningRules.showCircle(120));
        assertTrue(LostSoulBeginningRules.showCircle(121));
        assertTrue(LostSoulBeginningRules.showCircle(240));
        assertFalse(LostSoulBeginningRules.showCircle(241));
    }

    @Test void usesOneBasedSoulAndSpiralIndices() {
        assertEquals(122.0, LostSoulBeginningRules.soulAngle(1, 1));
        assertEquals(362.0, LostSoulBeginningRules.soulAngle(1, 3));
        assertEquals(116.0, LostSoulBeginningRules.spiralAngle(1, 1, 1));
        assertEquals(728.0, LostSoulBeginningRules.spiralAngle(1, 4, 20));
    }
}
