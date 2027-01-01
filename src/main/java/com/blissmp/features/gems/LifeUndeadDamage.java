package com.blissmp.features.gems;

/** Updated Life gem undead-damage multipliers, with safe numeric bounds. */
final class LifeUndeadDamage {
    private LifeUndeadDamage() { }

    static double calculate(double damage, int tier, int gemTier) {
        double bonus = tier == 2 ? 1 : gemTier == 1 ? .5 : Double.NaN;
        return GoldFragmentCombatRules.lifeDamage(damage, bonus);
    }
}
