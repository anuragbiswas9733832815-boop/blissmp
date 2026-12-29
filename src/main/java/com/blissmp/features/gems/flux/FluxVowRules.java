package com.blissmp.features.gems.flux;

final class FluxVowRules {
    static final int FLOW_TICKS = 60;
    private FluxVowRules() { }

    static boolean arrowProc(int roll) { return roll >= 0 && roll < 15; }

    static boolean active(String assignedVow, boolean disabled) {
        return !disabled && "flux".equalsIgnoreCase(assignedVow);
    }
}
