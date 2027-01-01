package com.blissmp.features.gems;

/** Source particle densities with a finite radius/work limit for Strength rings. */
final class StrengthCircleRules {
    private static final double MAX_RADIUS = 16.0;
    private StrengthCircleRules() { }

    static int samples(double radius, String level) {
        if (!Double.isFinite(radius) || radius <= 0 || radius > MAX_RADIUS || level == null) return 0;
        double spacing = switch (level) {
            case "default", "exp" -> 0.1;
            case "less" -> 0.15;
            case "none" -> 0.5;
            default -> 0;
        };
        return spacing == 0 ? 0 : (int) Math.floor(2 * Math.PI * radius / spacing);
    }
}
