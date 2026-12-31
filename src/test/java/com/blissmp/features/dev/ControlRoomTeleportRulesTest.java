package com.blissmp.features.dev;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ControlRoomTeleportRulesTest {
    @Test void fixedCenterMatchesNativeControlRoom() {
        assertEquals(0.5, ControlRoomTeleportRules.CENTER_X);
        assertEquals(73.0, ControlRoomTeleportRules.CENTER_Y);
        assertEquals(0.5, ControlRoomTeleportRules.CENTER_Z);
    }
    @Test void commandRequiresOperatorPlayerAndExactTpSubcommand() {
        assertEquals(ControlRoomTeleportRules.Request.DENIED, ControlRoomTeleportRules.request(false, true, new String[]{"tp"}));
        assertEquals(ControlRoomTeleportRules.Request.PLAYER_REQUIRED, ControlRoomTeleportRules.request(true, false, new String[]{"tp"}));
        assertEquals(ControlRoomTeleportRules.Request.USAGE, ControlRoomTeleportRules.request(true, true, new String[]{}));
        assertEquals(ControlRoomTeleportRules.Request.USAGE, ControlRoomTeleportRules.request(true, true, new String[]{"tp", "player"}));
        assertEquals(ControlRoomTeleportRules.Request.USAGE, ControlRoomTeleportRules.request(true, true, new String[]{"build"}));
        assertEquals(ControlRoomTeleportRules.Request.TELEPORT, ControlRoomTeleportRules.request(true, true, new String[]{"TP"}));
    }
    @Test void neverRebindsAnUnloadedNamedWorldToTheLegacyWorld() {
        assertTrue(ControlRoomTeleportRules.mayBindFallback(null));
        assertTrue(ControlRoomTeleportRules.mayBindFallback("  "));
        assertFalse(ControlRoomTeleportRules.mayBindFallback("bliss_controlvoid"));
        assertFalse(ControlRoomTeleportRules.mayBindFallback("custom_controlroom"));
    }
    @Test void rejectsInvalidSavedCoordinates() {
        assertTrue(ControlRoomTeleportRules.validCoordinates(.5, 73, .5, 0, 0));
        assertTrue(ControlRoomTeleportRules.validCoordinates(-30_000_000, 73, 30_000_000, 180, 90));
        assertFalse(ControlRoomTeleportRules.validCoordinates(30_000_001, 73, 0, 0, 0));
        assertFalse(ControlRoomTeleportRules.validCoordinates(0, Double.NaN, 0, 0, 0));
        assertFalse(ControlRoomTeleportRules.validCoordinates(0, 73, Double.POSITIVE_INFINITY, 0, 0));
        assertFalse(ControlRoomTeleportRules.validCoordinates(0, 73, 0, Float.NaN, 0));
    }
    @Test void onlyReportsSuccessWhenAcceptedAndNearSavedArrival() {
        assertTrue(ControlRoomTeleportRules.arrived(true, true, .25));
        assertFalse(ControlRoomTeleportRules.arrived(false, true, 0));
        assertFalse(ControlRoomTeleportRules.arrived(true, false, 0));
        assertFalse(ControlRoomTeleportRules.arrived(true, true, .251));
        assertFalse(ControlRoomTeleportRules.arrived(true, true, Double.NaN));
        assertFalse(ControlRoomTeleportRules.arrived(true, true, -1));
    }
}
