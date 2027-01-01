package com.blissmp.features.gems;

/** Deferred ordinary Life-gem consumption decisions. */
final class LifeConsumeRules {
    private LifeConsumeRules() { }

    static boolean commit(boolean active, boolean cancelled, boolean sameSession, boolean sameWorld,
                          boolean eligible, boolean exactGem, boolean exactEventItem) {
        return active && !cancelled && sameSession && sameWorld && eligible && exactGem && exactEventItem;
    }

    static float saturation(float current, boolean tierOne, boolean tierTwo) {
        if (!Float.isFinite(current)) return Float.NaN;
        float result = current;
        if (tierOne) result = Math.min(20f, Math.max(0f, result + result / 2f));
        if (tierTwo) result = Math.min(20f, Math.max(0f, result + result));
        return result;
    }
}
