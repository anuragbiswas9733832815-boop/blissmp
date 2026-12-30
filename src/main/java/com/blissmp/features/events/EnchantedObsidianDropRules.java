package com.blissmp.features.events;

/** Decisions that keep the special drop separate from vanilla drops. */
final class EnchantedObsidianDropRules {
    private EnchantedObsidianDropRules() {}
    static boolean usable(boolean present, boolean air, int amount) {
        return present && !air && amount > 0;
    }
    static boolean customDrop(boolean staged, boolean cancelled, boolean vanillaDrops) {
        return staged && !cancelled && !vanillaDrops;
    }
}
