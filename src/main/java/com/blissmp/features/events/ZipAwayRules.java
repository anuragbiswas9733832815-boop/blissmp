package com.blissmp.features.events;

/** Updated Flux-only copper teleport eligibility and progress safeguards. */
final class ZipAwayRules {
    private ZipAwayRules() {}

    static boolean eligible(String offhandGem, Integer energy, boolean itemDenied, boolean blockDenied) {
        return !itemDenied && !blockDenied && "flux".equals(offhandGem) && energy != null && energy > 3;
    }

    static boolean reached(boolean teleported, boolean online, boolean alive, boolean sameWorld, double distanceSquared) {
        return teleported && online && alive && sameWorld && Double.isFinite(distanceSquared)
                && distanceSquared >= 0 && distanceSquared <= 0.25;
    }
}
