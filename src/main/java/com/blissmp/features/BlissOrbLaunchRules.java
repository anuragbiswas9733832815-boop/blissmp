package com.blissmp.features;

/** Protects other teleport handlers and avoids enabling flight on a failed launch. */
final class BlissOrbLaunchRules {
    private static final double MAX_DESTINATION_ERROR_SQUARED = 0.25;

    private BlissOrbLaunchRules() { }

    static boolean attemptedLift(double originY, double targetY) {
        return Double.isFinite(originY) && Double.isFinite(targetY) && targetY - originY >= 1.0;
    }

    static boolean accepted(boolean teleportSucceeded, boolean online, boolean alive,
                            boolean sameWorld, double distanceSquared) {
        return teleportSucceeded && online && alive && sameWorld
                && Double.isFinite(distanceSquared) && distanceSquared >= 0.0
                && distanceSquared <= MAX_DESTINATION_ERROR_SQUARED;
    }
}
