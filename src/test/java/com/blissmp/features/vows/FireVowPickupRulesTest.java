package com.blissmp.features.vows;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FireVowPickupRulesTest {
    @Test void accountsForPartialAndCancelledPickup() {
        assertEquals(0, FireVowPickupRules.picked(64, 0, true));
        assertEquals(12, FireVowPickupRules.picked(64, 52, false));
        assertEquals(0, FireVowPickupRules.picked(64, 64, false));
        assertEquals(0, FireVowPickupRules.picked(64, 100, false));
        assertEquals(64, FireVowPickupRules.picked(64, -1, false));
    }
    @Test void cannotConvertExistingInventoryOrMoreThanPicked() {
        assertEquals(0, FireVowPickupRules.convertible(64, 64, 32));
        assertEquals(10, FireVowPickupRules.convertible(64, 74, 32));
        assertEquals(8, FireVowPickupRules.convertible(64, 80, 8));
        assertEquals(0, FireVowPickupRules.convertible(64, 40, 32));
        assertEquals(0, FireVowPickupRules.convertible(0, 12, -3));
    }
}
