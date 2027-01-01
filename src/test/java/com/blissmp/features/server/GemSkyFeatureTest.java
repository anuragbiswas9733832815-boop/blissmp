package com.blissmp.features.server;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GemSkyFeatureTest {
    @Test
    void spawnRequiresTheConfirmedLiveCallbackDisplay() {
        assertTrue(GemSkyFeature.displayReady(true, true, true, false));
        assertFalse(GemSkyFeature.displayReady(false, true, true, false));
        assertFalse(GemSkyFeature.displayReady(true, false, true, false));
        assertFalse(GemSkyFeature.displayReady(true, true, false, false));
        assertFalse(GemSkyFeature.displayReady(true, true, true, true));
    }

    @Test
    void acceptsOnlyKnownSafeGemModelNames() {
        assertTrue(GemSkyFeature.validGem("astra"));
        assertTrue(GemSkyFeature.validGem("fire"));
        assertFalse(GemSkyFeature.validGem("off"));
        assertFalse(GemSkyFeature.validGem("../other"));
        assertFalse(GemSkyFeature.validGem(null));
    }
}
