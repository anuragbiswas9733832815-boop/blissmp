package com.blissmp.features.prophet;

/** Per-viewer source range for the Prophet manifestation. */
final class WispViewRules {
    private WispViewRules() { }

    static boolean visible(boolean online, boolean sameWorld, double distanceSquared) {
        return online && sameWorld && Double.isFinite(distanceSquared)
                && distanceSquared >= 0 && distanceSquared <= 20 * 20;
    }
}
