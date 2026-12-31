package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GoldShardDeliveryTest {
    @Test void confirmsOnlyValidAliveUnmodifiedSpawn() {
        assertTrue(GoldShardDelivery.confirmed(true, true, false, true));
        assertFalse(GoldShardDelivery.confirmed(false, false, false, false));
        assertFalse(GoldShardDelivery.confirmed(true, false, false, true));
        assertFalse(GoldShardDelivery.confirmed(true, true, true, true));
        assertFalse(GoldShardDelivery.confirmed(true, true, false, false));
    }
}
