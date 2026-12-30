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
    static double ease(double value) {
        double x = Math.max(0, Math.min(1, value));
        return x * x * (3 - 2 * x);
    }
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
