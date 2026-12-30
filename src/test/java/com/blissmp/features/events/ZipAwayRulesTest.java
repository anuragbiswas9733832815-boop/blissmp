package com.blissmp.features.events;

import org.bukkit.Material;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ZipAwayRulesTest {
    @Test void requiresActualFluxEnergyAndAnAllowedInteraction() {
        assertTrue(ZipAwayRules.eligible("flux", 4, false, false));
        assertFalse(ZipAwayRules.eligible("flux", 3, false, false));
        assertFalse(ZipAwayRules.eligible("flux", null, false, false));
        assertFalse(ZipAwayRules.eligible("gold", 10, false, false));
        assertFalse(ZipAwayRules.eligible("flux", 5, true, false));
        assertFalse(ZipAwayRules.eligible("flux", 5, false, true));
    }

    @Test void onlySuccessfulNearbyTeleportsEarnProgress() {
        assertTrue(ZipAwayRules.reached(true, true, true, true, 0.25));
        assertFalse(ZipAwayRules.reached(false, true, true, true, 0));
        assertFalse(ZipAwayRules.reached(true, false, true, true, 0));
        assertFalse(ZipAwayRules.reached(true, true, false, true, 0));
        assertFalse(ZipAwayRules.reached(true, true, true, false, 0));
        assertFalse(ZipAwayRules.reached(true, true, true, true, 0.251));
        assertFalse(ZipAwayRules.reached(true, true, true, true, Double.NaN));
        assertFalse(ZipAwayRules.reached(true, true, true, true, -1));
    }

    @Test void shatteredUsesUpdatedBrokenGemIcon() {
        var shattered = AdvancementsFeature.DEFINITIONS.stream()
                .filter(def -> def.key().equals("shattered")).findFirst().orElseThrow();
        assertEquals(Material.AMETHYST_SHARD, shattered.iconMaterial());
        assertEquals(Integer.valueOf(99), shattered.iconCmd());
    }
}
