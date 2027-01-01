package com.blissmp.features.gems;

/** Shutdown snapshots require one unambiguous, no-longer-viewed inventory. */
final class StrengthBountyShutdownRules {
    private StrengthBountyShutdownRules() { }

    static boolean canArchive(boolean hasInventory, boolean conflictingInventories, boolean hasViewers) {
        return hasInventory && !conflictingInventories && !hasViewers;
    }
}
