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

    /** Source increments while below max (and can overshoot by one step). NaN max means unset. */
    static double conduction(double previous, boolean sameTarget, double step, double maximum) {
        if (!Double.isFinite(step) || step < 0 || (!Double.isNaN(maximum) && (!Double.isFinite(maximum) || maximum < 0)))
            return Double.NaN;
        if (!sameTarget || !Double.isFinite(previous) || previous < 0) return step;
        double next = Double.isNaN(maximum) || previous < maximum ? previous + step : previous;
        return Double.isFinite(next) ? next : Double.NaN;
    }

    static boolean arrowProc(boolean arrow, boolean disabled, boolean fragment, int roll, int chance) {
        return arrow && !disabled && fragment && chance > 0 && roll >= 0 && roll < chance;
    }
}
