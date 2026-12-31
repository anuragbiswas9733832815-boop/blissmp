package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GoldReturnDeliveryTest {
    @Test void invalidOrAmbiguousRecordsCannotBeAutomaticallyDelivered() {
        assertTrue(GoldReturnDelivery.validRecord(true, false, 1));
        assertFalse(GoldReturnDelivery.validRecord(false, false, 1));
        assertFalse(GoldReturnDelivery.validRecord(true, true, 1));
        assertFalse(GoldReturnDelivery.validRecord(true, false, 0));
        assertFalse(GoldReturnDelivery.validRecord(true, false, 2));
        assertEquals(GoldReturnDelivery.Result.REVIEW, GoldReturnDelivery.preflight(true, true, true));
        assertEquals(GoldReturnDelivery.Result.REVIEW, GoldReturnDelivery.preflight(true, false, false));
        assertEquals(GoldReturnDelivery.Result.INVALID, GoldReturnDelivery.preflight(false, false, true));
        assertEquals(GoldReturnDelivery.Result.WAIT, GoldReturnDelivery.preflight(false, true, false));
        assertNull(GoldReturnDelivery.preflight(false, true, true));
    }
    @Test void claimsAreBoundToTheirExactIndexedItemKey() {
        String key = "GoldPendingReturnItem::player::fire|token";
        assertEquals("GoldReturnClaim::" + key, GoldReturnDelivery.claimKey(key));
        assertNotEquals(GoldReturnDelivery.claimKey(key), GoldReturnDelivery.claimKey(key + "2"));
    }
}
