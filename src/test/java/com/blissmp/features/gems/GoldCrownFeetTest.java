package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GoldCrownFeetTest {
    @Test void stationaryCreatesOppositeArmsWithSourceMotion() {
        var effect = new GoldCrownFeet();
        assertTrue(effect.advance(0, 64, 0).isEmpty());
        var created = effect.advance(0, 64, 0);
        assertEquals(4, created.size());
        var first = created.get(0);
        var second = created.get(1);
        var opposite = created.get(2);
        assertEquals(.05, Math.hypot(first.vx(), first.vz()), 1e-9);
        assertEquals(-first.vx(), opposite.vx(), 1e-9);
        assertEquals(-first.vz(), opposite.vz(), 1e-9);
        assertEquals(64.08, first.y(), 1e-9);
        assertEquals(64.0803, second.y(), 1e-9);
        assertEquals(.049, Math.hypot(second.vx(), second.vz()), 1e-9);
        assertEquals(.0225, Math.hypot(second.x(), second.z()), 1e-9);
        assertEquals(-4.8, Math.toDegrees(Math.atan2(second.vz(), second.vx()))
                - Math.toDegrees(Math.atan2(first.vz(), first.vx())), 1e-9);
        var next = effect.advance(0, 64, 0);
        assertEquals(8, next.size());
        assertEquals(first.x() + first.vx() * 1.96, next.get(0).x(), 1e-9);
        assertEquals(first.vx() * .9216, next.get(0).vx(), 1e-9);
        assertEquals(2, next.get(0).age());
    }

    @Test void movementOrInvalidCoordinatesClearAndRestart() {
        var effect = new GoldCrownFeet();
        effect.advance(0, 64, 0);
        assertEquals(4, effect.advance(0, 64, 0).size());
        assertTrue(effect.advance(.021, 64, 0).isEmpty());
        assertEquals(4, effect.advance(.021, 64, 0).size());
        assertTrue(effect.advance(.021, 64.051, 0).isEmpty());
        assertTrue(effect.advance(Double.NaN, 0, 0).isEmpty());
        assertTrue(effect.advance(0, 64, 0).isEmpty());
        assertEquals(4, effect.advance(0, 64, 0).size());
    }

    @Test void fullPoolReplacesOldestAndContinuesEmitting() {
        var effect = new GoldCrownFeet();
        effect.advance(0, 64, 0);
        for (int i = 0; i < 80; i++) {
            var snapshot = effect.advance(0, 64, 0);
            assertEquals(4, snapshot.stream().filter(s -> s.age() == 0).count());
            assertTrue(snapshot.size() <= GoldCrownFeet.LIMIT);
            if (snapshot.size() == GoldCrownFeet.LIMIT)
                assertEquals(22, snapshot.get(0).age());
        }
    }

    @Test void longRunningEffectIsBoundedAndSnapshotsAreImmutable() {
        var effect = new GoldCrownFeet();
        effect.advance(0, 64, 0);
        for (int i = 0; i < 300; i++) {
            var snapshot = effect.advance(0, 64, 0);
            assertTrue(snapshot.size() <= GoldCrownFeet.LIMIT);
            assertTrue(snapshot.stream().allMatch(s -> s.age() < 106));
            assertThrows(UnsupportedOperationException.class, snapshot::clear);
        }
    }
}
