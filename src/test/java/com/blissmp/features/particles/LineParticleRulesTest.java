package com.blissmp.features.particles;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LineParticleRulesTest {
    @Test void capsConcurrentVisuals() {
        assertTrue(LineParticleRules.canStart(0));
        assertTrue(LineParticleRules.canStart(31));
        assertFalse(LineParticleRules.canStart(32));
        assertFalse(LineParticleRules.canStart(-1));
    }

    @Test void pointCountsAreBoundedAndRejectInvalidGeometry() {
        assertEquals(100, LineParticleRules.points(10, .1));
        assertEquals(50, LineParticleRules.points(10, .2));
        assertEquals(25, LineParticleRules.points(10, .4));
        assertEquals(500, LineParticleRules.points(1e9, .1));
        assertEquals(0, LineParticleRules.points(Double.NaN, .1));
        assertEquals(0, LineParticleRules.points(Double.POSITIVE_INFINITY, .1));
        assertEquals(0, LineParticleRules.points(-1, .1));
        assertEquals(0, LineParticleRules.points(10, Double.NaN));
        assertEquals(0, LineParticleRules.points(10, 0));
    }

    @Test void puffLessAndNoneUseSourceSize() {
        assertEquals(1.2f, LineParticleRules.dustSize(true, 1.2f));
        assertEquals(1f, LineParticleRules.dustSize(false, 1.2f));
        assertEquals(1f, LineParticleRules.dustSize(true, 1f));
    }
}
