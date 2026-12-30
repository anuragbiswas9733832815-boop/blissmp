package com.blissmp.features;

/** Bounded retry schedule for a missing or cancelled Bliss Point display. */
final class BlissOrbRecovery {
    static final int RETRY_INTERVAL_TICKS = 100;
    private int remaining;

    boolean shouldAttempt() {
        if (remaining > 0) {
            remaining--;
            return false;
        }
        remaining = RETRY_INTERVAL_TICKS - 1;
        return true;
    }

    void reset() { remaining = 0; }
}
