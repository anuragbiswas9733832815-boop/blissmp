package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GemTutorialNavigationTest {
    @Test void mainPageRoutesOnlyItsButtons() {
        assertEquals("astra", GemTutorialNavigation.action(true, 13));
        assertEquals("fire", GemTutorialNavigation.action(true, 19));
        assertEquals("flux", GemTutorialNavigation.action(true, 20));
        assertEquals("strength", GemTutorialNavigation.action(true, 21));
        assertEquals("life", GemTutorialNavigation.action(true, 22));
        assertEquals("speed", GemTutorialNavigation.action(true, 23));
        assertEquals("puff", GemTutorialNavigation.action(true, 24));
        assertEquals("wealth", GemTutorialNavigation.action(true, 25));
        assertEquals("close", GemTutorialNavigation.action(true, 33));
        assertNull(GemTutorialNavigation.action(true, 40));
        assertNull(GemTutorialNavigation.action(true, -999));
    }
    @Test void subpagesOnlyRouteTheBackButton() {
        assertEquals("back", GemTutorialNavigation.action(false, 40));
        assertNull(GemTutorialNavigation.action(false, 13));
        assertNull(GemTutorialNavigation.action(false, 33));
        assertNull(GemTutorialNavigation.action(false, 45));
    }
}
