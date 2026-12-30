package com.blissmp.features.server;

/** Validates configured destinations before constructing a join teleport. */
final class JoinTeleportRules {
    private JoinTeleportRules() {}

    static boolean validCoordinates(double x, double y, double z, int minHeight, int maxHeight) {
        return Double.isFinite(x) && Double.isFinite(y) && Double.isFinite(z)
                && Math.abs(x) <= 29_999_984 && Math.abs(z) <= 29_999_984
                && y >= minHeight && y < maxHeight;
    }
}
