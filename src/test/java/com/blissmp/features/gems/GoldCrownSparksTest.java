package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GoldCrownSparksTest {
    @Test void sparkFallsAtSourceSpeedAndExpiresAfter32Ticks() {
        var sparks = new GoldCrownSparks();
        sparks.add(.5, 10, .5);
        var first = sparks.advance(0, 0, 0, 9);
        assertEquals(1, first.size());
        assertEquals(2, first.get(0).age());
        long id = first.get(0).id();
        assertEquals(id, sparks.advance(0, 0, 0, 9).get(0).id());
        assertEquals(9.908, first.get(0).y(), 1e-9);
        for (int i = 0; i < 13; i++) assertEquals(1, sparks.advance(0, 0, 0, 9).size());
        assertTrue(sparks.advance(0, 0, 0, 9).isEmpty());
    }

    @Test void sparkCountIsBoundedAndTracksPlayerMovementAndHeight() {
        var sparks = new GoldCrownSparks();
        for (int i = 0; i < 12; i++) sparks.add(0, 10, 0);
        assertEquals(GoldCrownSparks.LIMIT, sparks.advance(0, 0, 0, 9).size());
        assertTrue(sparks.advance(3.01, 0, 0, 9).isEmpty());
        sparks.add(0, 1, 0);
        assertTrue(sparks.advance(0, 1, 0, 2).isEmpty());
        sparks.add(0, 10, 0);
        assertTrue(sparks.advance(0, 0, 0, 7).isEmpty());
    }

    @Test void returnedSnapshotsCannotModifyInternalState() {
        var sparks = new GoldCrownSparks();
        sparks.add(0, 5, 0);
        var snapshot = sparks.advance(0, 0, 0, 4);
        assertThrows(UnsupportedOperationException.class, snapshot::clear);
        assertEquals(1, sparks.advance(0, 0, 0, 4).size());
    }
}
