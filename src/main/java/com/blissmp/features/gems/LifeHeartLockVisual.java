package com.blissmp.features.gems;

import java.util.function.Consumer;

/** Bounds and isolates the Life Heart Lock's first two seconds of line particles. */
final class LifeHeartLockVisual {
    static final int MAX_POINTS = 512;
    private LifeHeartLockVisual() { }

    static int points(double distance) {
        if (!Double.isFinite(distance) || distance <= .1) return 0;
        return (int) Math.min(Math.floor(distance / .1), MAX_POINTS);
    }

    static <T> void forViewers(Iterable<T> viewers, Consumer<T> draw, Consumer<RuntimeException> report) {
        for (T viewer : viewers) {
            try { draw.accept(viewer); }
            catch (RuntimeException ex) { report.accept(ex); }
        }
    }
}
