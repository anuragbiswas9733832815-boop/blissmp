package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LifeVortexBlockRulesTest {
    @Test void conversionRequiresAnUnchangedLoadedOriginalAndRealChange() {
        assertTrue(LifeVortexBlockRules.convert(true, "stone", "stone", "tuff"));
        assertFalse(LifeVortexBlockRules.convert(false, "stone", "stone", "tuff"));
        assertFalse(LifeVortexBlockRules.convert(true, "stone", "dirt", "tuff"));
        assertFalse(LifeVortexBlockRules.convert(true, "stone", "stone", "stone"));
        assertFalse(LifeVortexBlockRules.convert(true, null, "stone", "tuff"));
        assertFalse(LifeVortexBlockRules.convert(true, "stone", null, "tuff"));
        assertFalse(LifeVortexBlockRules.convert(true, "stone", "stone", null));
    }

    @Test void restorationRequiresTheExactRecordedWriteInALoadedChunk() {
        assertTrue(LifeVortexBlockRules.restore(true, "stone", "tuff", "tuff"));
        assertFalse(LifeVortexBlockRules.restore(false, "stone", "tuff", "tuff"));
        assertFalse(LifeVortexBlockRules.restore(true, "stone", "tuff", "dirt"));
        assertFalse(LifeVortexBlockRules.restore(true, null, "tuff", "tuff"));
        assertFalse(LifeVortexBlockRules.restore(true, "stone", null, "tuff"));
        assertFalse(LifeVortexBlockRules.restore(true, "stone", "tuff", null));
    }
}
