package com.blissmp.features.events;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** One pending first hit per player, invalidated when a marked block is replaced. */
final class EnchantedObsidianBreakStages {
    private final Map<UUID, String> pending = new HashMap<>();

    boolean secondHit(UUID player, String block) {
        String previous = pending.put(player, block);
        if (block.equals(previous)) {
            pending.remove(player);
            return true;
        }
        return false;
    }

    void forgetPlayer(UUID player) { pending.remove(player); }
    void forgetBlock(String block) { pending.values().removeIf(block::equals); }
    void clear() { pending.clear(); }
}
