package com.blissmp.features.gems;

/** Source timing and easing for the ritual's temporary gem display. */
final class AwakeningRitualMotion {
    private AwakeningRitualMotion() { }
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
