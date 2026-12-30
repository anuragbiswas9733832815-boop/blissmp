package com.blissmp.features.particles;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class HourglassGeometryTest {
    @Test void dimensionsAreFiniteAndBounded() {
        assertTrue(HourglassGeometry.validSize(.25));
        assertTrue(HourglassGeometry.validSize(8));
        assertFalse(HourglassGeometry.validSize(0));
        assertFalse(HourglassGeometry.validSize(8.01));
        assertFalse(HourglassGeometry.validSize(Double.NaN));
        assertFalse(HourglassGeometry.validSize(Double.POSITIVE_INFINITY));
    }
    @Test void rotationAndSamplingMatchTheHorizontalShape() {
        assertArrayEquals(new double[] {0, 2}, HourglassGeometry.rotate(2, 0, 90), 1e-10);
        assertEquals(1, HourglassGeometry.lineSegments(0, 0, 0, 0, .15));
        assertEquals(10, HourglassGeometry.lineSegments(0, 0, 1.5, 0, .15));
        assertEquals((int) Math.floor(Math.PI * Math.hypot(4, 4.4) / .15),
                HourglassGeometry.ringPoints(4, 4.4, .15));
    }
}
