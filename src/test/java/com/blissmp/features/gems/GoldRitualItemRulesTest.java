package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class GoldRitualItemRulesTest {
    @Test void acceptsTaggedAndLegacyFragmentModels() {
        for (int id = 1; id <= 7; id++) {
            assertEquals(id, GoldRitualItemRules.fragmentId(true, "WIRE_FRAGMENT", id, 707 + id, ""));
            assertEquals(id, GoldRitualItemRules.fragmentId(true, null, null, 707 + id, ""));
        }
        assertEquals(-1, GoldRitualItemRules.fragmentId(false, null, null, 708, ""));
        assertEquals(-1, GoldRitualItemRules.fragmentId(true, null, null, 715, ""));
        assertEquals(4, GoldRitualItemRules.fragmentId(false, null, 4, null, "Wire Fragment"));
        assertEquals(-1, GoldRitualItemRules.fragmentId(true, null, null, null, "ordinary"));
    }

    @Test void fractionalModelCannotBecomeLegacyIdentityByRounding() {
        Integer fragmentModel = com.blissmp.utils.ExactModelData.integer(707.6f);
        Integer coreModel = com.blissmp.utils.ExactModelData.integer(719.6f);
        assertEquals(-1, GoldRitualItemRules.fragmentId(true, null, null, fragmentModel, "ordinary"));
        assertFalse(GoldRitualItemRules.core(null, coreModel, "ordinary"));
        // Explicit PDC identity still takes precedence over its visual model.
        assertEquals(2, GoldRitualItemRules.fragmentId(true, "WIRE_FRAGMENT", 2, fragmentModel, ""));
        assertTrue(GoldRitualItemRules.core("FRAGMENT_CORE", coreModel, ""));
    }

    @Test void checksDistinctFragmentIdsAndCoreCompatibility() {
        assertTrue(GoldRitualItemRules.allSeven(List.of(1, 2, 3, 4, 5, 6, 7)));
        assertFalse(GoldRitualItemRules.allSeven(List.of(1, 2, 3, 4, 5, 6, 6, 8)));
        assertTrue(GoldRitualItemRules.core("FRAGMENT_CORE", null, ""));
        assertTrue(GoldRitualItemRules.core(null, 721, ""));
        assertTrue(GoldRitualItemRules.core(null, null, "Fragment Core"));
        assertTrue(GoldRitualItemRules.core(null, null, "ʀᴇꜱᴛᴏʀᴀᴛɪᴏɴ ᴄᴏʀᴇ"));
        assertFalse(GoldRitualItemRules.core(null, 719, "ordinary"));
    }
}
