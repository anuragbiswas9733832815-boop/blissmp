package com.blissmp.features.events;

/** Tracker expiry takes precedence over target availability, as in the script. */
final class EnergyTrackerRules {
    enum State { EXPIRED, TARGET_OFFLINE, TRACKING }

    private EnergyTrackerRules() { }

    static boolean selectable(boolean alreadyCancelled, boolean clickedTop,
                              boolean normalClick, boolean hasTarget) {
        return !alreadyCancelled && clickedTop && normalClick && hasTarget;
    }

    static boolean canStart(boolean ownerOnline, boolean sameView, boolean holdingTracker) {
        return ownerOnline && sameView && holdingTracker;
    }

    static State state(long now, long end, boolean targetOnline) {
        if (now >= end) return State.EXPIRED;
        return targetOnline ? State.TRACKING : State.TARGET_OFFLINE;
    }
}
