package com.blissmp.features.server;

/** Distance checks for the delayed spawn command and teleport feedback. */
final class SpawnTeleportRules {
    private SpawnTeleportRules() {}

    static boolean moved(boolean sameWorld, double distanceSquared) {
        return !sameWorld || !Double.isFinite(distanceSquared) || distanceSquared > 0.01;
    }

    static boolean reachedDestination(boolean sameWorld, double distanceSquared) {
        return sameWorld && Double.isFinite(distanceSquared) && distanceSquared <= 0.25;
    }
}
