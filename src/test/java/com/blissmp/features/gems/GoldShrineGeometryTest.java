package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class GoldShrineGeometryTest {
    private static final double EPSILON = 1e-9;

    @Test void outlineInterpolatesSourceEdgesAndFacesTheSavedYaw() {
        var top = GoldShrineGeometry.outline(0, 0, 0);
        assertEquals(0, top.x(), EPSILON);
        assertEquals(4, top.y(), EPSILON);
        assertEquals(0, top.z(), EPSILON);
        var north = GoldShrineGeometry.outline(0, 0, 7);
        assertEquals(0, north.x(), EPSILON);
        assertEquals(3.45, north.y(), EPSILON);
        assertEquals(.55, north.z(), EPSILON);
        var east = GoldShrineGeometry.outline(90, 0, 7);
        assertEquals(.55, east.x(), EPSILON);
        assertEquals(0, east.z(), EPSILON);
    }

    @Test void ringsIncrementBeforeEachSampleAndMakeAFullCircle() {
        var first = GoldShrineGeometry.ring(0, 1, 9, -4.85);
        assertEquals(3 * Math.cos(Math.toRadians(9)), first.x(), EPSILON);
        assertEquals(-4.85, first.y(), EPSILON);
        assertEquals(3 * Math.sin(Math.toRadians(9)), first.z(), EPSILON);
        var last = GoldShrineGeometry.ring(0, 40, 9, -4.85);
        assertEquals(3, last.x(), EPSILON);
        assertEquals(0, last.z(), EPSILON);
        var cloudLast = GoldShrineGeometry.ring(10, 45, 8, 0);
        assertEquals(3 * Math.cos(Math.toRadians(20)), cloudLast.x(), EPSILON);
        assertEquals(3 * Math.sin(Math.toRadians(20)), cloudLast.z(), EPSILON);
    }

    @Test void chunkCoordinatesUseFloorAtNegativeBoundaries() {
        assertEquals(0, GoldShrineGeometry.chunk(15.9, 0));
        assertEquals(1, GoldShrineGeometry.chunk(15.9, .2));
        assertEquals(-1, GoldShrineGeometry.chunk(0, -.01));
        assertEquals(-2, GoldShrineGeometry.chunk(-16, -.01));
    }
}
