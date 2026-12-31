package com.blissmp.features.gems;

/** Reject missing, cancelled or reentrant damage observations before additional armor wear. */
final class LadderDamageGate<T> {
    private T single;
    private int count;

    void observe(T event) {
        if (count == 0) single = event;
        else single = null;
        count++;
    }

    T single() { return count == 1 ? single : null; }

    static boolean unchanged(Object before, Object after) {
        return before != null && before.equals(after);
    }

    boolean allows(T lastDamage, boolean cancelled, double finalDamage, boolean targetAlive) {
        return count == 1 && single != null && single == lastDamage && !cancelled
                && Double.isFinite(finalDamage) && finalDamage > 0 && targetAlive;
    }
}
