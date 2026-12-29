package com.blissmp.features.mythical.prismatic;

import java.util.ArrayList;
import java.util.List;

/** Horizontal sample positions from the updated script; this class never mutates a world. */
final class PrismaticCarveGeometry {
    private PrismaticCarveGeometry() { }

    record Column(int x, int z) { }
    record Step(Column primary, Column secondary) { }

    private static Column project(double x, double z, double yaw, double forward, double side) {
        double angle = Math.toRadians(yaw);
        return new Column((int) Math.floor(x - Math.sin(angle) * forward - Math.cos(angle) * side),
                (int) Math.floor(z + Math.cos(angle) * forward - Math.sin(angle) * side));
    }

    static List<Step> longSlash(double x, double z, double yaw, int length, double slope) {
        validate(x, z, yaw, length);
        if (!Double.isFinite(slope) || slope < -50 || slope > 50) throw new IllegalArgumentException("invalid slope");
        double radians = Math.toRadians(slope), cosine = Math.cos(radians), sine = Math.sin(radians);
        List<Step> result = new ArrayList<>();
        for (int i = 0; i <= length * 2; i++) {
            double s = i / 2.0 - length / 2.0;
            double bow = .07 * s * s;
            double side = s * cosine - bow * sine;
            double forward = 4.5 + s * sine + bow * cosine;
            result.add(new Step(project(x, z, yaw, forward, side),
                    project(x, z, yaw, forward + cosine, side - sine)));
        }
        return List.copyOf(result);
    }

    static List<Step> worldSlash(double x, double z, double yaw, int length) {
        validate(x, z, yaw, length);
        List<Step> result = new ArrayList<>();
        for (int i = 0; i <= length * 2; i++) {
            result.add(new Step(project(x, z, yaw, 1.5 + i / 2.0, 0), null));
        }
        return List.copyOf(result);
    }

    private static void validate(double x, double z, double yaw, int length) {
        if (!Double.isFinite(x) || !Double.isFinite(z) || !Double.isFinite(yaw) || length < 0 || length > 32
                || Math.abs(x) > 30_000_000 || Math.abs(z) > 30_000_000) {
            throw new IllegalArgumentException("invalid carve geometry");
        }
    }
}
