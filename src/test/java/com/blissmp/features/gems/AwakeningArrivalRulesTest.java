package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static com.blissmp.features.gems.AwakeningArrivalRules.State.*;

class AwakeningArrivalRulesTest {
    @Test void neverReplaceExistingOrManualArrivalWhenCreatingWorld() {
        assertTrue(AwakeningArrivalRules.seedArrival(true, false, false));
        assertFalse(AwakeningArrivalRules.seedArrival(false, false, false));
        assertFalse(AwakeningArrivalRules.seedArrival(true, true, false));
        assertFalse(AwakeningArrivalRules.seedArrival(true, false, true));
        assertFalse(AwakeningArrivalRules.seedArrival(true, true, true));
    }
    @Test void buildOnlyUpdatesMissingOrSameWorldAutomaticArrival() {
        assertTrue(AwakeningArrivalRules.updateBuiltArrival(false, false, false));
        assertTrue(AwakeningArrivalRules.updateBuiltArrival(true, true, false));
        assertFalse(AwakeningArrivalRules.updateBuiltArrival(true, false, false));
        assertFalse(AwakeningArrivalRules.updateBuiltArrival(false, false, true));
        assertFalse(AwakeningArrivalRules.updateBuiltArrival(true, true, true));
    }
    @Test void buildingCanonicalWorldDoesNotOverrideAnotherConfiguredWorld() {
        assertTrue(AwakeningArrivalRules.useBuiltWorld(null, "bliss_awakening"));
        assertTrue(AwakeningArrivalRules.useBuiltWorld(" ", "bliss_awakening"));
        assertTrue(AwakeningArrivalRules.useBuiltWorld("bliss_awakening", "bliss_awakening"));
        assertFalse(AwakeningArrivalRules.useBuiltWorld("custom_awakening", "bliss_awakening"));
        assertFalse(AwakeningArrivalRules.useBuiltWorld("BLISS_AWAKENING", "bliss_awakening"));
        assertFalse(AwakeningArrivalRules.useBuiltWorld(null, null));
        assertFalse(AwakeningArrivalRules.useBuiltWorld(null, ""));
    }
    @Test void identifiesTheReasonTeleportCannotProceed() {
        assertEquals(WORLD_UNLOADED, AwakeningArrivalRules.state(false, false, false, false));
        assertEquals(ARRIVAL_UNSET, AwakeningArrivalRules.state(true, false, false, false));
        assertEquals(ARRIVAL_WRONG_WORLD, AwakeningArrivalRules.state(true, true, false, true));
        assertEquals(ARRIVAL_UNSAFE, AwakeningArrivalRules.state(true, true, true, false));
        assertEquals(READY, AwakeningArrivalRules.state(true, true, true, true));
    }
}
