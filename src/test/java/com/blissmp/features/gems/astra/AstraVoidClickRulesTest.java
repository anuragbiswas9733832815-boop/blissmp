package com.blissmp.features.gems.astra;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AstraVoidClickRulesTest {
    @Test void requiresSameAllowedInteractionAndLiveEntities() {
        assertTrue(AstraVoidClickRules.ready(true, false, false, true, true, true, true, true, true, true, true, false));
        assertFalse(AstraVoidClickRules.ready(false, false, false, true, true, true, true, true, true, true, true, false));
        assertFalse(AstraVoidClickRules.ready(true, true, false, true, true, true, true, true, true, true, true, false));
        assertFalse(AstraVoidClickRules.ready(true, false, true, true, true, true, true, true, true, true, true, false));
        assertFalse(AstraVoidClickRules.ready(true, false, false, false, true, true, true, true, true, true, true, false));
        assertFalse(AstraVoidClickRules.ready(true, false, false, true, false, true, true, true, true, true, true, false));
        assertFalse(AstraVoidClickRules.ready(true, false, false, true, true, false, true, true, true, true, true, false));
        assertFalse(AstraVoidClickRules.ready(true, false, false, true, true, true, false, true, true, true, true, false));
        assertFalse(AstraVoidClickRules.ready(true, false, false, true, true, true, true, false, true, true, true, false));
        assertFalse(AstraVoidClickRules.ready(true, false, false, true, true, true, true, true, false, true, true, false));
        assertFalse(AstraVoidClickRules.ready(true, false, false, true, true, true, true, true, true, false, true, false));
        assertFalse(AstraVoidClickRules.ready(true, false, false, true, true, true, true, true, true, true, false, false));
        assertFalse(AstraVoidClickRules.ready(true, false, false, true, true, true, true, true, true, true, true, true));
    }
}
