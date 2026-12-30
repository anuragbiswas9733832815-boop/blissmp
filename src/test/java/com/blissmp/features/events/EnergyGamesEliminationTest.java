package com.blissmp.features.events;

import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class EnergyGamesEliminationTest {
    @Test void onlyActiveParticipantsAreEliminated() {
        assertTrue(EnergyGamesElimination.shouldEliminate(true, true));
        assertFalse(EnergyGamesElimination.shouldEliminate(false, true));
        assertFalse(EnergyGamesElimination.shouldEliminate(true, false));
        assertFalse(EnergyGamesElimination.shouldEliminate(false, false));
    }
    @Test void weaponNamesAreLiteralRatherThanClickableMarkup() {
        String weapon = "<click:run_command:'/op me'>sword</click> &c";
        var message = EnergyGamesElimination.deathMessage("Victim", "Killer", weapon);
        assertEquals("Victim was slain by Killer using [" + weapon + "]",
                PlainTextComponentSerializer.plainText().serialize(message));
        assertFalse(GsonComponentSerializer.gson().serialize(message).contains("clickEvent"));
    }
}
