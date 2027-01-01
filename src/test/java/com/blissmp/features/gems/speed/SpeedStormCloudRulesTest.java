package com.blissmp.features.gems.speed;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SpeedStormCloudRulesTest {
    @Test void boundsActiveClouds() {
        assertTrue(SpeedStormCloudRules.capacity(0));
        assertTrue(SpeedStormCloudRules.capacity(63));
        assertFalse(SpeedStormCloudRules.capacity(64));
        assertFalse(SpeedStormCloudRules.capacity(-1));
    }
    @Test void ownerAndLoadedWorldMustRemainAvailable() {
        assertTrue(SpeedStormCloudRules.continueCloud(true, true, true, true));
        assertFalse(SpeedStormCloudRules.continueCloud(false, true, true, true));
        assertFalse(SpeedStormCloudRules.continueCloud(true, false, true, true));
        assertFalse(SpeedStormCloudRules.continueCloud(true, true, false, true));
        assertFalse(SpeedStormCloudRules.continueCloud(true, true, true, false));
    }
}
