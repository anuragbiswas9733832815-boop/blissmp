package com.blissmp.features.server;

import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.jupiter.api.Assertions.assertEquals;

class GemSkyBatchTest {
    @Test void oneFailureDoesNotStopOtherOwnersAndIsNotCountedAsSuccess() {
        var updated = new ArrayList<String>();
        var errors = new ArrayList<RuntimeException>();
        int success = GemSkyBatch.run(List.of("first", "bad", "last"), owner -> {
            if (owner.equals("bad")) throw new IllegalStateException("display");
            updated.add(owner);
        }, errors::add);
        assertEquals(List.of("first", "last"), updated);
        assertEquals(2, success);
        assertEquals(1, errors.size());
    }

    @Test void emptyBatchSucceedsForNoOwners() {
        assertEquals(0, GemSkyBatch.run(List.of(), ignored -> { }, ignored -> { }));
    }
}
