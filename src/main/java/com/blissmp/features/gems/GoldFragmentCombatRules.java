package com.blissmp.features.gems;

/** Pure decisions for ordinary Gold's harvested fragment events. */
final class GoldFragmentCombatRules {
    private GoldFragmentCombatRules() { }

    static boolean protectsFarmland(boolean physical, boolean farmland, boolean disabled, boolean puff) {
        return physical && farmland && !disabled && puff;
    }

    static boolean fireMelee(boolean self, boolean disabled, boolean fire, int roll) {
        return !self && !disabled && fire && roll >= 0 && roll < 15;
    }

    static boolean arrowProc(boolean arrow, boolean disabled, boolean fragment, int roll, int chance) {
        return arrow && !disabled && fragment && chance > 0 && roll >= 0 && roll < chance;
    }
}
