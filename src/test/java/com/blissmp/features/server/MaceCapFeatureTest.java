package com.blissmp.features.server;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MaceCapFeatureTest {
    @Test
    void capsHighDamageButPreservesSmallerHits() {
        assertEquals(3.5, MaceCapFeature.cappedDamage(50.0, 20.0));
        assertEquals(2.0, MaceCapFeature.cappedDamage(2.0, 20.0));
    }

    @Test
    void lethalBaseDamageLeavesHalfAHeartOrIsCancelled() {
        assertEquals(1.0, MaceCapFeature.cappedDamage(50.0, 2.0));
        assertEquals(2.5, MaceCapFeature.cappedDamage(3.5, 3.5));
        assertEquals(0.0, MaceCapFeature.cappedDamage(5.0, 1.0));
        assertEquals(0.0, MaceCapFeature.cappedDamage(5.0, 0.5));
    }
}
