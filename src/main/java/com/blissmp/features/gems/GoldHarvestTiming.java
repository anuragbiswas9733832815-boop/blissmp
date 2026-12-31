package com.blissmp.features.gems;

/** Script tick boundaries for the harvest display; never controls combat outcomes. */
final class GoldHarvestTiming {
    static final int DURATION = 334;
    static final float LEFT_ROTATION_RADIANS = (float) Math.toRadians(-45);
    record Point(double x, double z) { }
    private GoldHarvestTiming() { }
    static Point ringPoint(int index, double radius) {
        if (index < 0 || index >= 48 || !Double.isFinite(radius) || radius < 0) throw new IllegalArgumentException();
        double angle = Math.toRadians((index + 1) * 7.5);
        return new Point(Math.cos(angle) * radius, Math.sin(angle) * radius);
    }
    static double rise(int tick) { return 3.0 * Math.max(0, Math.min(79, tick)) / 80; }
    static double descent(int tick) { return Math.max(0, Math.min(1, (tick - 320) / 14.0)); }
    static double wobble(int tick, double phase) {
        double intensity = tick < 140 ? .3 + Math.pow(tick / 140.0, 2) * 2.5
                : .5 + Math.pow((tick - 140) / 180.0, 2) * 3.5;
        double angle = (Math.sin(tick * .15 + phase) * .3
                + Math.sin(tick * .25 + phase) * .15
                + Math.cos(tick * .1 + phase) * .1) * intensity;
        return Math.max(-1.2, Math.min(1.2, angle));
    }
    static double shardProgress(int tick, int trailIndex) {
        return (tick - 299) / 20.0 - trailIndex * .04;
    }
    static double smoothstep(double progress) { return progress * progress * (3 - 2 * progress); }
    static boolean ringDue(int tick, int ringCount) {
        return tick >= 0 && tick < 80 && ringCount >= 0 && ringCount < 4
                && (rise(tick) >= (ringCount + 1) * .75 || tick == 79 && ringCount == 3);
    }
}
