package com.blissmp.features.gems.speed;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SpeedStormTrailTest {
    @Test void samplesFollowSourceSpacingWithinBound() {
        assertEquals(2, SpeedStormTrail.samples(.1));
        assertEquals(3, SpeedStormTrail.samples(1.5));
        assertEquals(64, SpeedStormTrail.samples(1000));
        assertEquals(0, SpeedStormTrail.samples(0));
        assertEquals(0, SpeedStormTrail.samples(Double.NaN));
        assertEquals(0, SpeedStormTrail.samples(Double.POSITIVE_INFINITY));
    }
}
