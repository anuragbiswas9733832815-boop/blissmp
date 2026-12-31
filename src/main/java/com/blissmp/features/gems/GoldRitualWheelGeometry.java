package com.blissmp.features.gems;

/** Vertical wheel oriented toward the observing player, as in Ritual.sk. */
final class GoldRitualWheelGeometry {
    record Point(double x, double y, double z) { }
    private GoldRitualWheelGeometry() { }
    static boolean canLodgeDisplay(boolean mainHand, boolean core, boolean ownDisplay, boolean waiting,
                                   boolean sameWorld, double distanceSquared) {
        return mainHand && core && ownDisplay && waiting && sameWorld && Double.isFinite(distanceSquared)
                && distanceSquared >= 0 && distanceSquared <= 5.5 * 5.5;
    }
    static boolean interruptHeldChange(boolean active, boolean cancelled, boolean newSlotHasCore) {
        return active && !cancelled && !newSlotHasCore;
    }
    static double lodgeProgress(long elapsed) {
        double t = Math.max(0, Math.min(1, elapsed / 7.0));
        return t * t * (3 - 2 * t);
    }
    static Point point(long tick, int index, double playerDx, double playerDz) {
        double length = Math.hypot(playerDx, playerDz);
        double tx = length < .0316227766 ? 0 : playerDx / length;
        double tz = length < .0316227766 ? 1 : playerDz / length;
        double angle = tick * .045 + index * Math.PI * 2 / 7;
        double horizontal = 1.35 * Math.cos(angle);
        return new Point(-tz * horizontal, 1.35 * Math.sin(angle), tx * horizontal);
    }
}
