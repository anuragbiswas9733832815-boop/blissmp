package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static com.blissmp.features.gems.AwakeningArrivalRules.State.*;

class AwakeningArrivalRulesTest {
    @Test void identifiesTheReasonTeleportCannotProceed() {
        assertEquals(WORLD_UNLOADED, AwakeningArrivalRules.state(false, false, false, false));
        assertEquals(ARRIVAL_UNSET, AwakeningArrivalRules.state(true, false, false, false));
        assertEquals(ARRIVAL_WRONG_WORLD, AwakeningArrivalRules.state(true, true, false, true));
        assertEquals(ARRIVAL_UNSAFE, AwakeningArrivalRules.state(true, true, true, false));
        assertEquals(READY, AwakeningArrivalRules.state(true, true, true, true));
    }
}
