package com.blissmp.features.gems.speed;

/** Conservative post-event validation shared by normal and entity-targeted storm clicks. */
final class SpeedStormClickRules {
    private SpeedStormClickRules() { }
    static boolean playerReady(boolean active, boolean online, boolean alive, boolean sameSession,
                               boolean sameWorld, boolean sameSlot, boolean sameItem, boolean disabled) {
        return active && online && alive && sameSession && sameWorld && sameSlot && sameItem && !disabled;
    }
    static boolean targetReady(boolean cancelled, boolean valid, boolean sameWorld) {
        return !cancelled && valid && sameWorld;
    }
}
