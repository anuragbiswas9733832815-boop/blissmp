package com.blissmp.features.gems.flux;

final class FluxVowRules {
    static final int FLOW_TICKS = 60;
    static final long OVERDRIVE_COOLDOWN_MS = 120_000L;
    static final double OVERDRIVE_RADIUS = 4.0;
    private FluxVowRules() { }

    static boolean allyOverdrive(boolean hasTarget, boolean selfTarget) {
        return !hasTarget || selfTarget;
    }

    static boolean arrowProc(int roll) { return roll >= 0 && roll < 15; }

    static boolean active(String assignedVow, boolean disabled) {
        return !disabled && "flux".equalsIgnoreCase(assignedVow);
    }
}
