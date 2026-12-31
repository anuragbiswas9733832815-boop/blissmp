package com.blissmp.features.gems;

import java.util.List;

/** Source timing and easing for the ritual's temporary gem display. */
final class AwakeningRitualMotion {
    static final List<String> GEMS = List.of("strength", "speed", "life", "wealth", "fire", "flux", "astra", "puff");
    private static final int[] COLORS = {0xe8202a, 0xffde3c, 0xff46be, 0x3cdc5a,
            0xff8018, 0x3cdcff, 0xa05aff, 0xf0f0ff};
    record Point(double x, double y, double z) { }
    private AwakeningRitualMotion() { }
    static int color(int index) { return COLORS[index]; }
    static int beamStart(int index) { return 206 + index * 4; }
    static int beamEnd(int index) { return 256 + index * 5; }
    static boolean beamActive(int tick, int index) {
        return tick >= beamStart(index) && tick < beamEnd(index) && tick <= 300;
    }
    static double beamProgress(int tick, int index) { return Math.max(0, Math.min(1, (tick - beamStart(index)) / 10.0)); }
    /** Number of line segments, bounded below the source density for busy servers. */
    static int beamSegments(double length, double progress) {
        if (!Double.isFinite(length) || length < .1 || length > 132 || !Double.isFinite(progress)
                || progress < 0 || progress > 1) return 0;
        return Math.min(96, Math.max(2, (int) (length * 2.6 * progress)));
    }
    static double beamFraction(int point, int segments, double progress) {
        if (segments <= 0 || point < 0 || point > segments || !Double.isFinite(progress)
                || progress < 0 || progress > 1) return Double.NaN;
        return (double) point / segments * progress;
    }
    static boolean beamTipVisible(double progress) {
        return Double.isFinite(progress) && progress >= 0 && progress < 1;
    }
    static boolean beamSpark(int roll) { return roll >= 0 && roll < 40; }
    static boolean swirlActive(int tick, int index) { return tick >= beamEnd(index) && tick <= beamEnd(index) + 18 && tick <= 300; }
    static boolean orbitActive(int tick) { return tick >= 130 && tick < 312; }
    static boolean crosses(int previous, int current, int eventTick) { return previous < eventTick && current >= eventTick; }

    static Point orbit(int tick, int index) {
        double angle = Math.toRadians(index * 45 + tick * 3.0);
        double x = 1.7 * Math.cos(angle);
        double z = 1.7 * Math.sin(angle);
        double y = z * Math.sin(Math.toRadians(18));
        z *= Math.cos(Math.toRadians(18));
        double spin = Math.toRadians(tick * 3.0);
        return new Point(x * Math.cos(spin) - z * Math.sin(spin), y,
                x * Math.sin(spin) + z * Math.cos(spin));
    }
    static boolean shellPhase(int tick) { return tick >= 64 && tick <= 300; }
    static boolean ringPhase(int tick) { return (tick >= 100 && tick <= 316) || (tick >= 570 && tick < 630); }
    static boolean trailsPhase(int tick) { return tick >= 316 && tick <= 392; }
    static boolean vortexPhase(int tick) { return tick >= 396 && tick <= 480; }
    static boolean rainPhase(int tick) { return tick >= 482 && tick <= 570; }
    static double shellRadius(int tick) {
        return (tick > 200 ? 2.2 : 2.8) + .12 * Math.sin(Math.toRadians(tick * 9.0));
    }
    // The source uses two colored trails for each gem. trail is 1 or 2, segment 0..7.
    static Point trail(int tick, int gem, int trail, int segment) {
        double angle = Math.toRadians(gem * 45.0 + tick * (9 + trail) + trail * 160 - segment * 5.0);
        double radius = 2.2 + 1.3 * Math.sin(Math.toRadians(tick * 7.0 + gem * 40.0 + trail * 90.0));
        double y = 1.6 * Math.sin(Math.toRadians(tick * 5.0 + gem * 45.0)) + segment * .03;
        return new Point(radius * Math.cos(angle), y, radius * Math.sin(angle));
    }
    static double ease(double value) {
        double x = Math.max(0, Math.min(1, value));
        return x * x * (3 - 2 * x);
    }
    static boolean arrivalTrail(int tick) { return tick >= 0 && tick <= 54; }
    static boolean departureTrail(int tick) { return tick >= 630 && tick < 646; }
    static boolean arrivalWax(int tick) { return arrivalTrail(tick) && tick % 4 == 0; }
    static boolean rainWax(int tick) { return rainPhase(tick) && tick % 3 == 0; }
    static boolean finalRingRod(int tick) { return tick >= 570 && tick < 630 && tick % 4 == 0; }
    static double arrival(int tick) { return ease(tick / 54.0); }
    static double arrivalArc(int tick) { return 1.5 * Math.sin(Math.PI * arrival(tick)); }
    static double bob(int tick) { return .12 * Math.sin(Math.toRadians(tick * 6.0)); }
    static double departure(int tick) { return ease((tick - 630) / 16.0); }
    static double scale(int tick) {
        if (tick <= 54) return .7 + .5 * arrival(tick);
        if (tick >= 630) return 1.2 + .4 * departure(tick);
        return 1.2;
    }
}
