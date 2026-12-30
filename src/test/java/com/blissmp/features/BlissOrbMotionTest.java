package com.blissmp.features;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class BlissOrbMotionTest {
    @Test void updatedBobHasOneBlockAmplitudeAndEightSecondPeriod() {
        assertEquals(0, BlissOrbMotion.nextPhase(159));
        assertEquals(1, BlissOrbMotion.nextPhase(0));
        assertEquals(0.0, BlissOrbMotion.offset(0), 1.0e-9);
        assertEquals(1.0, BlissOrbMotion.offset(40), 1.0e-9);
        assertEquals(0.0, BlissOrbMotion.offset(80), 1.0e-9);
        assertEquals(-1.0, BlissOrbMotion.offset(120), 1.0e-9);
        assertEquals(0.0, BlissOrbMotion.offset(160), 1.0e-9);
    }
}
