package com.blissmp.features;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class BlissOrbVisualTest {
    @Test void updatedModelRequiresExplicitOptIn() {
        assertEquals(BlissOrbVisual.Style.VANILLA, BlissOrbVisual.select(false, "updated"));
        assertEquals(BlissOrbVisual.Style.VANILLA, BlissOrbVisual.select(false, null));
        assertEquals(BlissOrbVisual.Style.LEGACY_PACK, BlissOrbVisual.select(true, null));
        assertEquals(BlissOrbVisual.Style.LEGACY_PACK, BlissOrbVisual.select(true, "legacy"));
        assertEquals(BlissOrbVisual.Style.LEGACY_PACK, BlissOrbVisual.select(true, "unrecognized"));
        assertEquals(BlissOrbVisual.Style.UPDATED_PACK, BlissOrbVisual.select(true, " UPDATED "));
    }
}
