package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GoldShrineRulesTest {
    @Test void namesCannotEscapeVariableNamespace() {
        assertTrue(GoldShrineRules.validName("awgem_1-test"));
        assertFalse(GoldShrineRules.validName(""));
        assertFalse(GoldShrineRules.validName("a::b"));
        assertFalse(GoldShrineRules.validName("x".repeat(33)));
        assertFalse(GoldShrineRules.validName(null));
    }

    @Test void savedLocationsMustBeFiniteAndInsideCoordinateBounds() {
        assertTrue(GoldShrineRules.validLocation(1.5, -64, 38.398, 179.4f, 1.3f));
        assertTrue(GoldShrineRules.validLocation(30_000_000, 0, -30_000_000, 0, 0));
        assertFalse(GoldShrineRules.validLocation(30_000_001, 0, 0, 0, 0));
        assertFalse(GoldShrineRules.validLocation(0, Double.POSITIVE_INFINITY, 0, 0, 0));
        assertFalse(GoldShrineRules.validLocation(0, 0, Double.NaN, 0, 0));
        assertFalse(GoldShrineRules.validLocation(0, 0, 0, Float.NaN, 0));
        assertFalse(GoldShrineRules.validLocation(0, 0, 0, 0, Float.POSITIVE_INFINITY));
    }

    @Test void presetAndHexColoursAreValidated() {
        assertEquals(0xffd73c, GoldShrineRules.color("GOLD"));
        assertEquals(0x28aae6, GoldShrineRules.color("aqua"));
        assertEquals(0xffd773, GoldShrineRules.color("#FFD773"));
        assertEquals(0, GoldShrineRules.color("000000"));
        assertNull(GoldShrineRules.color("#fffffg"));
        assertNull(GoldShrineRules.color("###fff"));
        assertNull(GoldShrineRules.color(null));
        assertEquals(0xffd73c, GoldShrineRules.savedColor("255,215,60"));
        assertEquals(0x123456, GoldShrineRules.savedColor(0x123456));
        assertEquals(0xffffff, GoldShrineRules.savedColor(0xffffffL));
        assertEquals(42, GoldShrineRules.savedColor(42.0));
        assertNull(GoldShrineRules.savedColor(0x100000000L));
        assertNull(GoldShrineRules.savedColor(-0x100000000L));
        assertNull(GoldShrineRules.savedColor(1.5));
        assertNull(GoldShrineRules.savedColor(Double.NaN));
        assertNull(GoldShrineRules.savedColor(Double.POSITIVE_INFINITY));
        assertNull(GoldShrineRules.savedColor("256,1,2"));
        assertNull(GoldShrineRules.savedColor("1,no,2"));
    }
}
