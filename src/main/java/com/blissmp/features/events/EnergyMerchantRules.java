package com.blissmp.features.events;

/** Deferred merchant opening must not cross player or world lifecycle changes. */
final class EnergyMerchantRules {
    private EnergyMerchantRules() { }
    static boolean mayOpen(boolean merchantValid, boolean online, boolean alive, boolean sameWorld) {
        return merchantValid && online && alive && sameWorld;
    }
}
