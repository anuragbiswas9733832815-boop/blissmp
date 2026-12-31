package com.blissmp.features.gems;

/** Conservative revalidation for an observed dropped-fragment trigger. */
final class GoldRitualDropCheckRules {
    private GoldRitualDropCheckRules() { }
    static boolean continueWaiting(boolean cancelled, boolean online, boolean valid, boolean unchanged, int age) {
        return !cancelled && online && valid && unchanged && age >= 0 && age <= 82;
    }
}
