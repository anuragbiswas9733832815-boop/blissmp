package com.blissmp.features.events;

import org.junit.jupiter.api.Test;
import java.util.Set;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class EnergySetRefreshBatchTest {
    @Test void coalescesEventsAndDrainsOnce() {
        var batch = new EnergySetRefreshBatch();
        UUID one = UUID.randomUUID(), two = UUID.randomUUID();
        batch.mark(one);
        batch.mark(one);
        batch.mark(two);
        assertEquals(Set.of(one, two), batch.drain());
        assertTrue(batch.drain().isEmpty());
    }
    @Test void quitAndDisableRemovePendingWork() {
        var batch = new EnergySetRefreshBatch();
        UUID one = UUID.randomUUID(), two = UUID.randomUUID();
        batch.mark(one);
        batch.mark(two);
        batch.remove(one);
        assertEquals(Set.of(two), batch.drain());
        batch.mark(one);
        batch.clear();
        assertTrue(batch.drain().isEmpty());
    }
}
