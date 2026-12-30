package com.blissmp.features;

import java.util.function.IntPredicate;

/** Updated Trader selection: offhand, then main inventory and hotbar. */
final class GemSlotRules {
    private GemSlotRules() {}
    static int firstGem(IntPredicate matches) {
        if (matches.test(40)) return 40;
        for (int slot = 0; slot < 36; slot++) if (matches.test(slot)) return slot;
        return -1;
    }
}
