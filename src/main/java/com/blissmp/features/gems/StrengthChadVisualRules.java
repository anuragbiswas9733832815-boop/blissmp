package com.blissmp.features.gems;

/** Source Chad Strength particle positions and counter-dependent colors. */
final class StrengthChadVisualRules {
    private StrengthChadVisualRules() { }

    static double[] offset(double yawDegrees, double forward, double right) {
        if (!Double.isFinite(yawDegrees) || !Double.isFinite(forward) || !Double.isFinite(right)) return null;
        double yaw = Math.toRadians(yawDegrees);
        double fx = -Math.sin(yaw), fz = Math.cos(yaw);
        return new double[] {fx * forward - fz * right, fz * forward + fx * right};
    }

    /** Index order: front, right, left. Null indicates an unsupported counter/index. */
    static Boolean dust(int counter, int index) {
        if (counter < 0 || counter > 3 || index < 0 || index > 2) return null;
        return switch (counter) {
            case 0 -> false;
            case 1 -> index == 2;
            case 2 -> index != 1;
            default -> true;
        };
    }
}
