package com.blissmp.features.gems;

final class PuffGemBashRules {
    private PuffGemBashRules() { }
    static boolean canStart(boolean cancelled, boolean participantsValid, boolean disabled,
                            boolean sameItem, boolean cooldownReady) {
        return !cancelled && participantsValid && !disabled && sameItem && cooldownReady;
    }
    static double groupRadius(int energy) {
        if (energy > 4) return 4.0;
        return switch (energy) {
            case 4 -> 3.5;
            case 3, 2 -> 2.5;
            case 1 -> 1.5;
            default -> 0.0;
        };
    }
    static boolean groupTarget(boolean sameEntity, boolean valid, boolean dead, boolean sameWorld,
                               double x, double y, double z, double radius) {
        return !sameEntity && valid && !dead && sameWorld && withinRadius(x, y, z, radius);
    }
    static boolean withinRadius(double x, double y, double z, double radius) {
        return radius > 0 && x * x + y * y + z * z <= radius * radius;
    }
    static long cooldownMillis(int energy) {
        if (energy > 4) return 75_000L;
        return switch (energy) {
            case 4 -> 80_000L;
            case 3 -> 85_000L;
            case 2 -> 90_000L;
            case 1 -> 95_000L;
            default -> 0L;
        };
    }
}
