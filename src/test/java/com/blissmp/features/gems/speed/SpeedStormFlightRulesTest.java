package com.blissmp.features.gems.speed;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static com.blissmp.features.gems.speed.SpeedStormFlightRules.Step.*;

class SpeedStormFlightRulesTest {
    @Test void onlyObservedAllowedImpactOrValidTimeoutStartsCloud() {
        assertEquals(CONTINUE, SpeedStormFlightRules.step(true, true, true, false, false, true, 10));
        assertEquals(LAND, SpeedStormFlightRules.step(true, true, true, true, false, false, 10));
        assertEquals(CONTINUE, SpeedStormFlightRules.step(true, true, true, true, true, true, 10));
        assertEquals(ABORT, SpeedStormFlightRules.step(true, true, true, true, true, false, 10));
        assertEquals(ABORT, SpeedStormFlightRules.step(true, true, true, false, false, false, 10));
        assertEquals(LAND, SpeedStormFlightRules.step(true, true, true, false, false, true, 200));
        assertEquals(ABORT, SpeedStormFlightRules.step(true, true, true, false, false, false, 200));
    }
    @Test void ownerWorldAndChunkChecksTakePrecedenceOverImpact() {
        assertEquals(ABORT, SpeedStormFlightRules.step(false, true, true, true, false, true, 1));
        assertEquals(ABORT, SpeedStormFlightRules.step(true, false, true, true, false, true, 1));
        assertEquals(ABORT, SpeedStormFlightRules.step(true, true, false, true, false, true, 1));
    }
}
