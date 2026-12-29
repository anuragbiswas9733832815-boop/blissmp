package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class GoldRestoreRulesTest {
    @Test void onlyReturnsValidRecordsForExactVictim() {
        UUID owner = UUID.randomUUID();
        assertEquals("flux", GoldRestoreRules.fragment(owner + "|flux", owner));
        assertNull(GoldRestoreRules.fragment(owner + "|flux", UUID.randomUUID()));
        assertNull(GoldRestoreRules.fragment(owner + "|flux|extra", owner));
        assertNull(GoldRestoreRules.fragment(owner + "|not-a-gem", owner));
        assertNull(GoldRestoreRules.fragment("broken|flux", owner));
        assertNull(GoldRestoreRules.fragment(null, owner));
    }
}
