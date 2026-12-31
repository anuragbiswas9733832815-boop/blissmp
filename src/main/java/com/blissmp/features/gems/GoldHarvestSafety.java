package com.blissmp.features.gems;

/** Conservative guards for optional Gold harvest item mutations. */
final class GoldHarvestSafety {
    private GoldHarvestSafety() { }

    static boolean canDrain(int amount, Integer energy, boolean canonicalInput, boolean validOutput) {
        return amount == 1 && energy != null && energy > 0 && energy <= 10
                && canonicalInput && validOutput;
    }

    static boolean backupOccupied(boolean itemExists, boolean indexContainsEntry) {
        return itemExists || indexContainsEntry;
    }
}
