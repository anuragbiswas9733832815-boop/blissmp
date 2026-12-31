package com.blissmp.features.dev;

/** Decisions for the operator-only direct Control Room teleport. */
final class ControlRoomTeleportRules {
    static final double CENTER_X = 0.5, CENTER_Y = 73, CENTER_Z = 0.5;
    enum Request { DENIED, PLAYER_REQUIRED, USAGE, TELEPORT }
    private ControlRoomTeleportRules() { }

    static Request request(boolean operator, boolean player, String[] args) {
        if (!operator) return Request.DENIED;
        if (!player) return Request.PLAYER_REQUIRED;
        if (args == null || args.length != 1 || !"tp".equalsIgnoreCase(args[0])) return Request.USAGE;
        return Request.TELEPORT;
    }

    static boolean mayBindFallback(String savedWorldName) {
        return savedWorldName == null || savedWorldName.isBlank();
    }

    static boolean validCoordinates(double x, double y, double z, float yaw, float pitch) {
        return Double.isFinite(x) && Double.isFinite(y) && Double.isFinite(z)
                && Math.abs(x) <= 30_000_000 && Math.abs(z) <= 30_000_000
                && Float.isFinite(yaw) && Float.isFinite(pitch);
    }

    static boolean arrived(boolean accepted, boolean sameWorld, double distanceSquared) {
        return accepted && sameWorld && Double.isFinite(distanceSquared)
                && distanceSquared >= 0 && distanceSquared <= .25;
    }
}
