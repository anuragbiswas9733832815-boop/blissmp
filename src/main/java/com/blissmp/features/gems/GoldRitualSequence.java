package com.blissmp.features.gems;

/** Timings for the seven fragment impacts, relative to the source's sphere phase. */
final class GoldRitualSequence {
    private static final int FIRST_SHOT = 110;
    private static final int SHOT_INTERVAL = 20;
    private static final int FLIGHT = 14;
    enum Visual { FRAME, RECEPTACLE, REWARD }
    static Visual visual(long age) {
        if (age < 420) return Visual.FRAME;
        if (age < 500) return Visual.RECEPTACLE;
        return Visual.REWARD;
    }
    record Point(double x, double y, double z) { }
    private GoldRitualSequence() { }
    static double extractionProgress(long age) {
        double t = Math.max(0, Math.min(1, (age - 420) / 40.0));
        return t * t * (3 - 2 * t);
    }
    static Point shard(long age, int index) {
        double t = Math.max(0, Math.min(1, (age - 460) / 90.0));
        double angle = index * Math.PI / 2 + t * 5;
        double radius = 2.5 * t;
        return new Point(radius * Math.cos(angle), 1.5 * t - 3 * t * t, radius * Math.sin(angle));
    }
    static int stage(long age) {
        int completed = 0;
        for (int i = 0; i < 7; i++) if (age >= impact(i)) completed++;
        return completed;
    }
    static int impact(int index) { return FIRST_SHOT + SHOT_INTERVAL * index + FLIGHT; }
    static Point fragment(long age, int index) {
        double start = FIRST_SHOT + SHOT_INTERVAL * index;
        double progress = Math.max(0, Math.min(1, (age - start) / FLIGHT));
        double ease = progress * progress * (3 - 2 * progress);
        double angle = age * (.045 + index * .006) + index * Math.PI * 2 / 7;
        double radius = 4.5 * (1 - ease);
        double tilt = .24 * Math.sin(index * 1.37);
        return new Point(radius * Math.cos(angle), radius * Math.sin(angle) * Math.sin(tilt),
                radius * Math.sin(angle) * Math.cos(tilt));
    }
}
