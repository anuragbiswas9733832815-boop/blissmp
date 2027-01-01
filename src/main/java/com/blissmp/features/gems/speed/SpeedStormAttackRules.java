package com.blissmp.features.gems.speed;

/** Source-like attack-speed deltas without overwriting another system's base attribute. */
final class SpeedStormAttackRules {
    private SpeedStormAttackRules() { }
    static double delta(double base, int level, boolean friendly) {
        if (!Double.isFinite(base) || base < 0 || level < 1 || level > 3) return Double.NaN;
        return friendly ? level : Math.max(.1, base - level) - base;
    }
    static boolean expired(long now, long expires) { return now >= expires; }
}
