package com.blissmp.features.events;

import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class EnergyTrackerRulesTest {
    @Test void expiredTrackersTakePrecedenceOverOfflineTargets() {
        assertEquals(EnergyTrackerRules.State.EXPIRED, EnergyTrackerRules.state(100, 100, false));
        assertEquals(EnergyTrackerRules.State.EXPIRED, EnergyTrackerRules.state(101, 100, true));
        assertEquals(EnergyTrackerRules.State.TARGET_OFFLINE, EnergyTrackerRules.state(99, 100, false));
        assertEquals(EnergyTrackerRules.State.TRACKING, EnergyTrackerRules.state(99, 100, true));
    }

    @Test void onlyValidTopMenuClicksCanSelectTargets() {
        assertTrue(EnergyTrackerRules.selectable(false, true, true, true));
        assertFalse(EnergyTrackerRules.selectable(true, true, true, true));
        assertFalse(EnergyTrackerRules.selectable(false, false, true, true));
        assertFalse(EnergyTrackerRules.selectable(false, true, false, true));
        assertFalse(EnergyTrackerRules.selectable(false, true, true, false));
    }

    @Test void deferredSelectionRequiresCurrentViewAndHeldTracker() {
        assertTrue(EnergyTrackerRules.canStart(true, true, true));
        assertFalse(EnergyTrackerRules.canStart(false, true, true));
        assertFalse(EnergyTrackerRules.canStart(true, false, true));
        assertFalse(EnergyTrackerRules.canStart(true, true, false));
    }

    @Test void targetNameIsLiteralAndCrossWorldStatusIsClear() {
        var plain = PlainTextComponentSerializer.plainText();
        assertEquals("Tracking <red>name - 1h 0m 0s", plain.serialize(
                EnergyTrackerMessages.hunterStatus("<red>name", true, "1h 0m 0s")));
        assertEquals("Tracking Alex (different world) - 0h 0m 1s", plain.serialize(
                EnergyTrackerMessages.hunterStatus("Alex", false, "0h 0m 1s")));
    }
}
