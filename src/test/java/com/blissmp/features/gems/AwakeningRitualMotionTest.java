package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AwakeningRitualMotionTest {
    @Test void arrivalEasesAndArcsIntoCenter() {
        assertEquals(0, AwakeningRitualMotion.arrival(0), 1e-9);
        assertEquals(.5, AwakeningRitualMotion.arrival(27), 1e-9);
        assertEquals(1, AwakeningRitualMotion.arrival(54), 1e-9);
        assertEquals(1.5, AwakeningRitualMotion.arrivalArc(27), 1e-9);
        assertEquals(0, AwakeningRitualMotion.arrivalArc(54), 1e-9);
        assertEquals(.7, AwakeningRitualMotion.scale(0), 1e-9);
        assertEquals(1.2, AwakeningRitualMotion.scale(54), 1e-9);
    }
    @Test void returnEasesToPlayerAndRemainsBounded() {
        assertEquals(0, AwakeningRitualMotion.departure(630), 1e-9);
        assertEquals(.5, AwakeningRitualMotion.departure(638), 1e-9);
        assertEquals(1, AwakeningRitualMotion.departure(646), 1e-9);
        assertEquals(1.6, AwakeningRitualMotion.scale(646), 1e-9);
        assertEquals(1, AwakeningRitualMotion.ease(5), 1e-9);
        assertEquals(0, AwakeningRitualMotion.ease(-1), 1e-9);
        assertEquals(.12, AwakeningRitualMotion.bob(15), 1e-9);
    }
}
