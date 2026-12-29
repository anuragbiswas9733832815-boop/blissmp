package com.blissmp.features.events;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class EnergyGamesSettingsTest {
    @Test void boundsHoursAndAvoidsIntegerOverflow() {
        assertEquals(1, EnergyGamesSettings.hours(-1));
        assertEquals(5, EnergyGamesSettings.hours(5));
        assertEquals(720, EnergyGamesSettings.hours(Integer.MAX_VALUE));
        assertEquals(2_592_000_000L, EnergyGamesSettings.hoursMillis(720));
    }
    @Test void boundsCostsToAStack() {
        assertEquals(1, EnergyGamesSettings.tokenCost(0));
        assertEquals(3, EnergyGamesSettings.tokenCost(3));
        assertEquals(64, EnergyGamesSettings.tokenCost(100));
    }
}
