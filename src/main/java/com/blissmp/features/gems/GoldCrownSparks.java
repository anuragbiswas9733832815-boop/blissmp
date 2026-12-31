package com.blissmp.features.gems;

import java.util.ArrayList;
import java.util.List;

/** Bounded falling-spark approximation of the ritual crown's display particles. */
final class GoldCrownSparks {
    static final int LIMIT = 6;
    record Spark(double x, double y, double z, int age) { }
    private final List<Spark> sparks = new ArrayList<>();

    void add(double x, double y, double z) {
        if (sparks.size() < LIMIT) sparks.add(new Spark(x, y, z, 0));
    }

    List<Spark> advance(double playerX, double playerY, double playerZ, double eyeY) {
        List<Spark> next = new ArrayList<>(LIMIT);
        for (Spark spark : sparks) {
            int age = spark.age() + 2; // crown updates every two server ticks
            double y = spark.y() - .046 * 2;
            if (age >= 32 || y <= playerY + .015 || y - eyeY > 2
                    || Math.abs(spark.x() - playerX) > 3 || Math.abs(spark.z() - playerZ) > 3) continue;
            next.add(new Spark(spark.x(), y, spark.z(), age));
        }
        sparks.clear();
        sparks.addAll(next);
        return List.copyOf(next);
    }
}
