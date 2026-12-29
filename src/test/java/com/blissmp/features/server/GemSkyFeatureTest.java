package com.blissmp.features.server;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GemSkyFeatureTest {
    @Test
    void acceptsOnlyKnownSafeGemModelNames() {
        assertTrue(GemSkyFeature.validGem("astra"));
        assertTrue(GemSkyFeature.validGem("fire"));
        assertFalse(GemSkyFeature.validGem("off"));
        assertFalse(GemSkyFeature.validGem("../other"));
        assertFalse(GemSkyFeature.validGem(null));
    }
}
