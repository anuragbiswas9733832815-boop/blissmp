package com.blissmp.features.events;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;

class EnergyGamesCommandRulesTest {
    @Test void normalizesUpdatedEventForms() {
        assertArrayEquals(new String[]{"Glowing", "Start"}, EnergyGamesCommandRules.normalize(new String[]{"Event", "Glowing", "Start"}));
        assertArrayEquals(new String[]{"double-energy", "end"}, EnergyGamesCommandRules.normalize(new String[]{"sub-event", "double", "end"}));
        assertArrayEquals(new String[]{"silence", "start"}, EnergyGamesCommandRules.normalize(new String[]{"subevent", "silence", "start"}));
        assertArrayEquals(new String[]{""}, EnergyGamesCommandRules.normalize(new String[]{"event"}));
        assertArrayEquals(new String[]{"", "start"}, EnergyGamesCommandRules.normalize(new String[]{"event", "start", "start"}));
    }
    @Test void keepsLegacyFormsUnchanged() {
        assertArrayEquals(new String[]{"glowing", "start"}, EnergyGamesCommandRules.normalize(new String[]{"glowing", "start"}));
        assertArrayEquals(new String[]{"rule", "accept", "12"}, EnergyGamesCommandRules.normalize(new String[]{"rule", "accept", "12"}));
        assertArrayEquals(new String[0], EnergyGamesCommandRules.normalize(new String[0]));
    }
}
