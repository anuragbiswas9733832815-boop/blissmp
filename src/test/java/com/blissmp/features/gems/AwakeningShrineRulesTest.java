package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AwakeningShrineRulesTest {
    @Test void sourceLayoutParsesAndPreservesItsDuplicateStrengthPedestal() {
        assertEquals(8, AwakeningShrineRules.DEFAULTS.size());
        assertEquals(2, AwakeningShrineRules.DEFAULTS.stream().map(AwakeningShrineRules::parse)
                .filter(s -> s.gem().equals("strength")).count());
        for (String line : AwakeningShrineRules.DEFAULTS) assertEquals(line, AwakeningShrineRules.parse(line).serialize());
    }
    @Test void skyVariantAndRadiusAreBounded() {
        assertEquals(200, AwakeningShrineRules.skyRadius(Double.NaN));
        assertEquals(200, AwakeningShrineRules.skyRadius(0));
        assertEquals(200, AwakeningShrineRules.skyRadius(2049));
        assertEquals(150, AwakeningShrineRules.skyRadius(150));
        assertEquals(0xffffff, AwakeningShrineRules.skyColor(0));
        assertEquals(0xfffffe, AwakeningShrineRules.skyColor(1));
        assertEquals(0xffffff, AwakeningShrineRules.skyColor(-1));
        assertEquals(0xffffff, AwakeningShrineRules.skyColor(0x1000000));
    }
    @Test void ritualRequiresOneDormantGoldWithAllEightFragments() {
        String all = String.join(",", AwakeningShrineRules.GEMS);
        assertTrue(AwakeningShrineRules.ritualInput(true, false, 1, all));
        assertFalse(AwakeningShrineRules.ritualInput(false, false, 1, all));
        assertFalse(AwakeningShrineRules.ritualInput(true, true, 1, all));
        assertFalse(AwakeningShrineRules.ritualInput(true, false, 2, all));
        assertFalse(AwakeningShrineRules.ritualInput(true, false, 1, "fire,flux"));
        assertFalse(AwakeningShrineRules.ritualInput(true, false, 1, null));
    }
    @Test void invalidSpotsAndOffsetsAreRejected() {
        assertNull(AwakeningShrineRules.parse(null));
        assertNull(AwakeningShrineRules.parse("1,2,3,unknown"));
        assertNull(AwakeningShrineRules.parse("NaN,2,3,fire"));
        assertNull(AwakeningShrineRules.parse("30000001,2,3,fire"));
        assertNull(AwakeningShrineRules.parse("1,2,3,fire,extra"));
        assertFalse(AwakeningShrineRules.validOffset(Double.NaN));
        assertFalse(AwakeningShrineRules.validOffset(Double.POSITIVE_INFINITY));
        assertFalse(AwakeningShrineRules.validOffset(1025));
        assertTrue(AwakeningShrineRules.validOffset(-3.85));
        assertEquals("cyan", AwakeningShrineRules.color("flux"));
    }
}
