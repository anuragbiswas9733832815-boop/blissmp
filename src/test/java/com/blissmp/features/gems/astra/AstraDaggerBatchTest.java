package com.blissmp.features.gems.astra;

import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class AstraDaggerBatchTest {
    @Test void oneFailedEntryDoesNotStopLaterEntries() {
        List<Integer> visited = new ArrayList<>();
        List<String> failures = new ArrayList<>();
        AstraDaggerBatch.forEach(List.of(1, 2, 3), value -> {
            visited.add(value);
            if (value == 2) throw new IllegalStateException("bad projectile");
        }, ex -> failures.add(ex.getMessage()));
        assertEquals(List.of(1, 2, 3), visited);
        assertEquals(List.of("bad projectile"), failures);
    }

    @Test void emptyBatchDoesNothing() {
        AstraDaggerBatch.forEach(List.<Integer>of(), value -> fail(), ex -> fail());
    }
}
