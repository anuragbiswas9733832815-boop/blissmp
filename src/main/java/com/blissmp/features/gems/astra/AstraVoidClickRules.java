package com.blissmp.features.gems.astra;

/** Next-tick safety checks for ordinary Astra Void's entity interaction. */
final class AstraVoidClickRules {
    private AstraVoidClickRules() { }
    static boolean ready(boolean active, boolean ambiguous, boolean cancelled, boolean online,
                         boolean alive, boolean sameSession, boolean sameWorld, boolean sameSlot,
                         boolean sameItem, boolean targetValid, boolean targetSameWorld, boolean disabled) {
        return active && !ambiguous && !cancelled && online && alive && sameSession && sameWorld
                && sameSlot && sameItem && targetValid && targetSameWorld && !disabled;
    }
}
