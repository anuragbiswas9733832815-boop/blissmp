package com.blissmp.features.server;

import java.util.Set;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class EggRollDeliveryRulesTest {
    @Test void emptyOrExistingEggStorageSlotMakesRoom() {
        assertTrue(EggRollDeliveryRules.fitsInStorage(36, Set.of(0)::contains));
        assertTrue(EggRollDeliveryRules.fitsInStorage(36, Set.of(35)::contains));
    }
    @Test void fullStorageCannotAcceptEggJustBecauseOtherSlotsMayBeFree() {
        assertFalse(EggRollDeliveryRules.fitsInStorage(36, Set.of(36, 40)::contains));
        assertFalse(EggRollDeliveryRules.fitsInStorage(0, slot -> true));
    }
}
