package com.blissmp.features.vows;

import org.junit.jupiter.api.Test;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class TrackVowFeatureTest {
    @Test
    void targetMustExistAndMustNotBeTheOwner() {
        UUID owner = UUID.fromString("4f47b495-bde8-472a-99e7-9cb0fa4e8802");
        UUID target = UUID.fromString("e36ca66f-c6ec-493b-9f0f-83fb1eed44da");
        assertTrue(TrackVowFeature.validTargetSelection(owner, target));
        assertFalse(TrackVowFeature.validTargetSelection(owner, owner));
        assertFalse(TrackVowFeature.validTargetSelection(owner, null));
        assertFalse(TrackVowFeature.validTargetSelection(null, target));
    }
}
