package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AwakeningPasteRulesTest {
    @Test void restrictsSchematicNamesToTheConfiguredDirectories() {
        assertTrue(AwakeningPasteRules.validFileName("awakening.schem"));
        assertTrue(AwakeningPasteRules.validFileName("Awakening-1"));
        assertFalse(AwakeningPasteRules.validFileName("../server.properties"));
        assertFalse(AwakeningPasteRules.validFileName("foo/awakening.schem"));
        assertFalse(AwakeningPasteRules.validFileName("a..schem"));
        assertFalse(AwakeningPasteRules.validFileName(null));
    }
    @Test void centersBoundingBoxAndPlacesBottomAtFortyWithOriginOffset() {
        var bounds = new AwakeningPasteRules.Bounds(-4, -5, -8, 5, 14, 9);
        var p = AwakeningPasteRules.placement(bounds, 3, 7, -2, -64, 320);
        assertNotNull(p);
        assertEquals(3, p.x()); assertEquals(52, p.y()); assertEquals(-2, p.z());
        assertEquals(new AwakeningPasteRules.Bounds(-4, 40, -8, 5, 59, 9), p.bounds());
    }
    @Test void floorsNegativeCentersAndRejectsOversizedOrOutOfHeightBounds() {
        var p = AwakeningPasteRules.placement(new AwakeningPasteRules.Bounds(-4, 0, -4, -3, 0, -3), 0, 0, 0, -64, 320);
        assertNotNull(p); assertEquals(4, p.x()); assertEquals(4, p.z());
        assertNull(AwakeningPasteRules.placement(new AwakeningPasteRules.Bounds(0, 0, 0, 500, 500, 500), 0, 0, 0, -64, 1000));
        assertNull(AwakeningPasteRules.placement(new AwakeningPasteRules.Bounds(0, 0, 0, 1, 300, 1), 0, 0, 0, -64, 320));
        assertNull(AwakeningPasteRules.placement(new AwakeningPasteRules.Bounds(1, 0, 0, 0, 0, 0), 0, 0, 0, -64, 320));
    }
}
