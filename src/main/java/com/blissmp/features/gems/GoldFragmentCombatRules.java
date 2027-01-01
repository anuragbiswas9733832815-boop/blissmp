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

    /** Prefer an existing legacy value; invalid values do not fall through to config. */
    static double setting(Object legacy, Object configured) {
        Object value = legacy != null ? legacy : configured;
        if (value == null) return Double.NaN;
        if (!(value instanceof Number number) || !Double.isFinite(number.doubleValue()))
            return Double.NEGATIVE_INFINITY;
        return number.doubleValue();
    }

    /** Seconds to ticks, with explicit upper bound and no implicit default. */
    static int dolphinTicks(Object legacySeconds, Object configuredSeconds) {
        double seconds = setting(legacySeconds, configuredSeconds);
        if (!Double.isFinite(seconds) || seconds < .05 || seconds > 60) return 0;
        return (int) (seconds * 20);
    }

    static double lifeDamage(double damage, double bonus) {
        if (!Double.isFinite(damage) || damage < 0 || !Double.isFinite(bonus) || bonus < 0)
            return Double.NaN;
        double result = damage + damage * bonus;
        return Double.isFinite(result) ? result : Double.NaN;
    }

    /** Source increments while below max (and can overshoot by one step). NaN max means unset. */
    static double conduction(double previous, boolean sameTarget, double step, double maximum) {
        if (!Double.isFinite(step) || step < 0 || (!Double.isNaN(maximum) && (!Double.isFinite(maximum) || maximum < 0)))
            return Double.NaN;
        if (!sameTarget || !Double.isFinite(previous) || previous < 0) return step;
        double next = Double.isNaN(maximum) || previous < maximum ? previous + step : previous;
        return Double.isFinite(next) ? next : Double.NaN;
    }

    static boolean conductionSnapshot(boolean sameRevision, Object oldTarget, Object currentTarget,
                                      Object oldStack, Object currentStack) {
        return sameRevision && java.util.Objects.equals(oldTarget, currentTarget)
                && java.util.Objects.equals(oldStack, currentStack);
    }

    static boolean arrowProc(boolean arrow, boolean disabled, boolean fragment, int roll, int chance) {
        return arrow && !disabled && fragment && chance > 0 && roll >= 0 && roll < chance;
    }
}
