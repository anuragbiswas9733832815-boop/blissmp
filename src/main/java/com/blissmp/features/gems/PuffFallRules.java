package com.blissmp.features.gems;

/** Integer advancement credit for a fall prevented by Puff. */
final class PuffFallRules {
    private PuffFallRules() { }

    static int progress(double damage) {
        if (!Double.isFinite(damage) || damage <= 0) return 0;
        return (int) Math.min(Integer.MAX_VALUE, Math.round(damage));
    }
}
