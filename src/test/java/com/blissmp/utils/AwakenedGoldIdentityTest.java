package com.blissmp.utils;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class AwakenedGoldIdentityTest {
    @Test void recognizesUpdatedModelOrAwakenedLoreOnlyOnCrystals() {
        assertTrue(AwakenedGoldIdentity.matches(true, 4256, null));
        assertTrue(AwakenedGoldIdentity.matches(true, null, List.of("(Awakened)")));
        assertFalse(AwakenedGoldIdentity.matches(false, 4256, List.of("(Awakened)")));
        assertFalse(AwakenedGoldIdentity.matches(true, 4000, List.of("harvested:fire")));
        assertFalse(AwakenedGoldIdentity.matches(true, null, null));
    }
}
