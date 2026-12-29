package com.blissmp.features.gems.flux;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Server-thread-only enemy links and counters owned by one Overdrive cast. */
final class VowOverdriveLink {
    private final Set<UUID> linked = new HashSet<>();
    private int attackPoints;
    private int miningPoints;
    private int reserved;

    void link(UUID id) { linked.add(id); }
    void unlink(UUID id) { linked.remove(id); }
    boolean contains(UUID id) { return linked.contains(id); }
    int addAttackPoint() { return ++attackPoints; }

    /** Returns the newly reached haste level, or zero when no threshold was crossed. */
    int addMiningPoint() {
        miningPoints++;
        return miningPoints <= 25 && miningPoints % 5 == 0 ? miningPoints / 5 : 0;
    }

    double reserveMultiplier() {
        if (reserved != 0 || attackPoints < 3) return 1.0;
        reserved = attackPoints;
        return 1.0 + Math.min(5, attackPoints / 3) * 0.1;
    }

    void settle(boolean applied) {
        if (applied) attackPoints = Math.max(0, attackPoints - reserved);
        reserved = 0;
    }
}
