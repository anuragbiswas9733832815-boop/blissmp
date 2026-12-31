package com.blissmp.features.gems;

import java.util.ArrayList;
import java.util.List;

/** Reduced-density, two-tick-sampled approximation of the source's stationary foot sparks. */
final class GoldCrownFeet {
    static final int LIMIT = 48;
    record Spark(double x, double y, double z, double vx, double vz, int age) { }
    private final List<Spark> sparks = new ArrayList<>();
    private boolean hasPrevious;
    private double lastX, lastY, lastZ;
    private double angle;

    List<Spark> advance(double x, double y, double z) {
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
            sparks.clear();
            hasPrevious = false;
            return List.of();
        }
        boolean moved = hasPrevious && (Math.abs(y - lastY) > .05
                || Math.hypot(x - lastX, z - lastZ) > .02);
        boolean first = !hasPrevious;
        lastX = x; lastY = y; lastZ = z; hasPrevious = true;
        if (moved || first) {
            sparks.clear();
            return List.of();
        }
        List<Spark> next = new ArrayList<>(LIMIT);
        for (Spark spark : sparks) {
            int age = spark.age() + 2;
            double nx = spark.x() + spark.vx() * 1.96;
            double nz = spark.z() + spark.vz() * 1.96;
            if (age >= 106 || Math.abs(nx - x) > 4 || Math.abs(nz - z) > 4) continue;
            next.add(new Spark(nx, spark.y(), nz, spark.vx() * .9216, spark.vz() * .9216, age));
        }
        angle = (angle + 19.2) % 360;
        for (int arm = 0; arm < 2; arm++) for (int sub = 0; sub < 2; sub++) {
            // The source reuses its oldest active slot when its pool is full.
            if (next.size() >= LIMIT) next.remove(0);
            double radians = Math.toRadians(angle - sub * 4.8 + arm * 180);
            double vx = Math.cos(radians) * .05, vz = Math.sin(radians) * .05;
            double offset = sub == 0 ? 0 : .45;
            double speed = sub == 0 ? 1 : .98;
            next.add(new Spark(x + vx * offset, y + .08 + arm * .001 + sub * .0003,
                    z + vz * offset, vx * speed, vz * speed, 0));
        }
        sparks.clear();
        sparks.addAll(next);
        return List.copyOf(next);
    }
}
