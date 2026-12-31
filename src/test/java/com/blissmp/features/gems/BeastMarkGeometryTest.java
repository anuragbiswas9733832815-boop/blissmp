package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BeastMarkGeometryTest {
    @Test void arcsUseSourceRadiusAndHeight() {
        for (int arc = 1; arc <= 3; arc++) {
            var point = BeastMarkGeometry.arc(10, arc, 1);
            double radius = 2.2 + arc * 1.1 + Math.sin(Math.toRadians(90 + arc * 60)) * .35;
            assertEquals(radius, Math.hypot(point.x(), point.z()), 1e-9);
            assertEquals(.15 + arc * .12, point.y(), 1e-9);
        }
    }

    @Test void arcAngleAdvancesWithTickArcAndParticle() {
        int tick = 10, arc = 2, particle = 7;
        var p = BeastMarkGeometry.arc(tick, arc, particle);
        double radius = 2.2 + arc * 1.1 + Math.sin(Math.toRadians(tick * 9 + arc * 60)) * .35;
        double angle = Math.toRadians(tick * (9 - arc * 2) + particle * 6 + arc * 120);
        assertEquals(radius * Math.cos(angle), p.x(), 1e-9);
        assertEquals(radius * Math.sin(angle), p.z(), 1e-9);
    }

    @Test void innerRingsUseSourceAnglesAndRadii() {
        var white = BeastMarkGeometry.whiteRing(15, 4); // 60 - 60 degrees
        assertEquals(1.7, white.x(), 1e-9);
        assertEquals(0, white.z(), 1e-9);
        assertEquals(.2, white.y(), 1e-9);
        var gold = BeastMarkGeometry.goldRing(4, 1); // 26 + 24 degrees
        assertEquals(.9 * Math.cos(Math.toRadians(50)), gold.x(), 1e-9);
        assertEquals(.9 * Math.sin(Math.toRadians(50)), gold.z(), 1e-9);
        assertEquals(.12, gold.y(), 1e-9);
    }
}
