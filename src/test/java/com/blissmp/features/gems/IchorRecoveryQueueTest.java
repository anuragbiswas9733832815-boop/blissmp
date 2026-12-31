package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class IchorRecoveryQueueTest {
    @Test void admitsAndReplacesRecoveriesWithoutExceedingLimit() {
        Map<UUID, String> queue = new HashMap<>();
        UUID first = UUID.randomUUID(), second = UUID.randomUUID();
        assertTrue(IchorRecoveryQueue.put(queue, first, "pending", 1));
        assertFalse(IchorRecoveryQueue.put(queue, second, "pending", 1));
        assertTrue(IchorRecoveryQueue.put(queue, first, "replacement", 1));
        assertEquals(Map.of(first, "replacement"), queue);
        queue.remove(first);
        assertTrue(IchorRecoveryQueue.put(queue, second, "pending", 1));
    }
}
