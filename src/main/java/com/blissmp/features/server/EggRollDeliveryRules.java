package com.blissmp.features.server;

import java.util.function.IntPredicate;

/** Inventory space after removing the winner's existing dragon eggs. */
final class EggRollDeliveryRules {
    static boolean fitsInStorage(int slots, IntPredicate freedByRemoval) {
        for (int slot = 0; slot < slots; slot++) {
            if (freedByRemoval.test(slot)) return true;
        }
        return false;
    }
}
