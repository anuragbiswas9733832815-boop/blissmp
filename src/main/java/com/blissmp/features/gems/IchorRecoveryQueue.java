package com.blissmp.features.gems;

import java.util.Map;
import java.util.UUID;

/** Bounded admission for failed projectile recoveries, including already tracked IDs. */
final class IchorRecoveryQueue {
    private IchorRecoveryQueue() { }

    static <T> boolean put(Map<UUID, T> tracked, UUID id, T recovery, int limit) {
        if (!tracked.containsKey(id) && tracked.size() >= limit) return false;
        tracked.put(id, recovery);
        return true;
    }
}
