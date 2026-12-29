package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class GoldPendingReturnRulesTest {
    @Test void supportsLegacyAndDistinctNewTokens() {
        String one = GoldPendingReturnRules.token("flux", UUID.randomUUID());
        String two = GoldPendingReturnRules.token("flux", UUID.randomUUID());
        assertNotEquals(one, two);
        assertEquals("flux", GoldPendingReturnRules.fragment(one));
        assertEquals("flux", GoldPendingReturnRules.fragment(two));
        assertEquals("flux", GoldPendingReturnRules.fragment("flux"));
    }
    @Test void rejectsInvalidAndUnsafeKeys() {
        assertNull(GoldPendingReturnRules.fragment("flux|bad"));
        assertNull(GoldPendingReturnRules.fragment("flux|" + UUID.randomUUID() + "|extra"));
        assertNull(GoldPendingReturnRules.fragment("unknown"));
        assertNull(GoldPendingReturnRules.fragment(null));
        assertThrows(IllegalArgumentException.class, () -> GoldPendingReturnRules.token("nope", UUID.randomUUID()));
    }
}
