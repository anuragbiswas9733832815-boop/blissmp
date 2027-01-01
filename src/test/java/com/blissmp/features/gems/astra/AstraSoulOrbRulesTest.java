package com.blissmp.features.gems.astra;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class AstraSoulOrbRulesTest {
    @Test void sessionsRequireLoadedChunksAndAreCapped() {
        assertTrue(AstraSoulOrbRules.canStart(127, true));
        assertFalse(AstraSoulOrbRules.canStart(128, true));
        assertFalse(AstraSoulOrbRules.canStart(0, false));
        assertFalse(AstraSoulOrbRules.canStart(-1, true));
        assertEquals(60, AstraSoulOrbRules.MAX_PULSES);
    }
    @Test void collectionRequiresSameWorldAndOneBlockSphere() {
        assertTrue(AstraSoulOrbRules.canCollect(true, 1));
        assertFalse(AstraSoulOrbRules.canCollect(false, 0));
        assertFalse(AstraSoulOrbRules.canCollect(true, 1.001));
        assertFalse(AstraSoulOrbRules.canCollect(true, Double.NaN));
    }
    @Test void captureKeepsFirstAndReplacesSecondWithoutMutatingInput() {
        assertEquals(List.of("ZOMBIE"), AstraSoulOrbRules.capture(null, "ZOMBIE"));
        assertEquals(List.of("ZOMBIE", "SKELETON"), AstraSoulOrbRules.capture(List.of("ZOMBIE"), "SKELETON"));
        List<Object> prior = List.of("ZOMBIE", "ZOMBIE");
        assertEquals(List.of("ZOMBIE", "CREEPER"), AstraSoulOrbRules.capture(prior, "CREEPER"));
        assertEquals(List.of("ZOMBIE", "ZOMBIE"), prior);
    }
}
