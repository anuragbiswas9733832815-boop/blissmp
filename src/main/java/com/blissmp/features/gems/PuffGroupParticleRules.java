package com.blissmp.features.gems;

/** Source particle-density settings for the gem Group Breezy Bash rings. */
final class PuffGroupParticleRules {
    private PuffGroupParticleRules() { }

    static double spacing(String level) {
        return switch (level) {
            case "default" -> 0.1;
            case "less" -> 0.15;
            case "none" -> 0.5;
            default -> 0;
        };
    }

    static int count(double radius, String level) {
        double spacing = spacing(level);
        return spacing == 0 || radius <= 0 ? 0 : (int) Math.floor(2 * Math.PI * radius / spacing);
    }

    static boolean smoke(String level) { return "default".equals(level); }
}
