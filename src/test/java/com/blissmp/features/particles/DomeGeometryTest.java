package com.blissmp.features.particles;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DomeGeometryTest {
    @Test void radiusBoundsPreventUnboundedParticleLoops() {
        assertTrue(DomeGeometry.validRadius(0));
        assertTrue(DomeGeometry.validRadius(8));
        assertTrue(DomeGeometry.validRadius(16));
        assertFalse(DomeGeometry.validRadius(-1));
        assertFalse(DomeGeometry.validRadius(16.01));
        assertFalse(DomeGeometry.validRadius(Double.NaN));
        assertFalse(DomeGeometry.validRadius(Double.POSITIVE_INFINITY));
    }
    @Test void standardSphereUsesSourceLayersPolesAndRingDensity() {
        int layers = DomeGeometry.layers(8, 1);
        assertEquals(16, layers);
        assertEquals(-8, DomeGeometry.layerY(8, layers, 0));
        assertEquals(0, DomeGeometry.layerY(8, layers, 8));
        assertEquals(8, DomeGeometry.layerY(8, layers, 16));
        assertEquals(0, DomeGeometry.ringRadius(8, 8));
        assertEquals(8, DomeGeometry.ringRadius(8, 0));
        assertEquals(167, DomeGeometry.points(8, .3));
        assertEquals(10, DomeGeometry.layers(8, 1.5));
        assertEquals(8, DomeGeometry.layers(8, 2));
    }
}
