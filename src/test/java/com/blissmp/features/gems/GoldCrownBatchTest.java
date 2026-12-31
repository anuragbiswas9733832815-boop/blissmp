package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class GoldCrownBatchTest {
    @Test void onePlayersFailureDoesNotStopOtherUpdates() {
        var updated = new ArrayList<Integer>();
        var failed = new ArrayList<Integer>();
        GoldCrownBatch.each(List.of(1, 2, 3), id -> {
            if (id == 2) throw new IllegalStateException();
            updated.add(id);
        }, (id, ex) -> failed.add(id));
        assertEquals(List.of(1, 3), updated);
        assertEquals(List.of(2), failed);
    }
    @Test void failedRemovalDoesNotPreventOtherRemovals() {
        var removed = new ArrayList<Integer>();
        var errors = new ArrayList<RuntimeException>();
        GoldCrownBatch.cleanup(List.of(1, 2, 3), id -> {
            if (id == 2) throw new IllegalStateException();
            removed.add(id);
        }, errors::add);
        assertEquals(List.of(1, 3), removed);
        assertEquals(1, errors.size());
    }
}
