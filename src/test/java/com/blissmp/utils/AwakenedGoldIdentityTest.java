package com.blissmp.utils;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class AwakenedGoldIdentityTest {
    @Test void recognizesUpdatedModelOrAwakenedLoreOnlyOnCrystals() {
        assertTrue(AwakenedGoldIdentity.matches(true, 4256, null, false));
        assertTrue(AwakenedGoldIdentity.matches(true, null, List.of("(Awakened)"), false));
        assertFalse(AwakenedGoldIdentity.matches(false, 4256, List.of("(Awakened)"), false));
        assertFalse(AwakenedGoldIdentity.matches(true, 4000, List.of("harvested:fire"), false));
        assertFalse(AwakenedGoldIdentity.matches(true, null, null, false));
    }
    @Test void dormantTemplateLoreIsNotAwakenedButOldItemsAreNotReclassified() {
        assertFalse(AwakenedGoldIdentity.matches(true, 10, List.of("(Dormant)"), false));
        assertTrue(AwakenedGoldIdentity.matches(true, 10, List.of("(Awakened)", "(Dormant)"), false));
        assertTrue(AwakenedGoldIdentity.matches(true, 11, List.of("(Awakened)"), false));
    }
    @Test void originalRitualMarkerRecognizesOnlyCrystalsAndRetainsHarvests() {
        assertTrue(AwakenedGoldIdentity.matches(true, 11, null, true));
        assertFalse(AwakenedGoldIdentity.matches(false, 11, null, true));
        assertFalse(AwakenedGoldIdentity.matches(true, 11, null, false));
        assertEquals("fire,life", AwakenedGoldIdentity.harvests(List.of("harvested:fire,life"), true));
        assertEquals("", AwakenedGoldIdentity.harvests(List.of("harvested:fire,life"), false));
        assertEquals("", AwakenedGoldIdentity.harvests(List.of("harvested:fire,life", "agh:"), true));
        assertEquals("speed", AwakenedGoldIdentity.harvests(List.of("harvested:fire", "agh:speed"), true));
        assertEquals("", AwakenedGoldIdentity.harvests(null, true));
    }
}
