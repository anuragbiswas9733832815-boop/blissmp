package com.blissmp.features.vows;

import org.junit.jupiter.api.Test;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class LinkVowFeatureTest {
    @Test
    void partnerIdsAreValidatedBeforeLookup() {
        UUID id = UUID.fromString("c435845d-7f11-4e33-8f1e-99de4d1509fb");
        assertEquals(id, LinkVowFeature.parsePartner(id));
        assertEquals(id, LinkVowFeature.parsePartner(id.toString()));
        assertNull(LinkVowFeature.parsePartner("not-a-uuid"));
        assertNull(LinkVowFeature.parsePartner(null));
        assertNull(LinkVowFeature.parsePartner(7));
    }
}
