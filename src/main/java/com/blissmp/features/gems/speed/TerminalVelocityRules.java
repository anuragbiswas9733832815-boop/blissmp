package com.blissmp.features.gems.speed;

/** Cooldowns for the two gem input paths in the updated Speed script. */
final class TerminalVelocityRules {
    private TerminalVelocityRules() { }

    static long cooldownMillis(boolean directionalKeys) {
        return directionalKeys ? 33_000L : 31_000L;
    }
}
