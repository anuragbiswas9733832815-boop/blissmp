package com.blissmp.features.gems;

/** Conservative validation for a deferred gem Dash interaction. */
final class PuffDashClickRules {
    private PuffDashClickRules() { }

    static boolean clickAllowed(boolean block, boolean initiallyItemDenied, boolean itemDenied, boolean blockDenied) {
        return block ? !itemDenied && !blockDenied : initiallyItemDenied || !itemDenied;
    }

    static boolean playerReady(boolean active, boolean online, boolean alive, boolean sameSession,
                               boolean sameWorld, boolean sameSlot, boolean sameItem, boolean disabled) {
        return active && online && alive && sameSession && sameWorld && sameSlot && sameItem && !disabled;
    }
}
