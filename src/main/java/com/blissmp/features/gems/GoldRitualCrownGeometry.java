package com.blissmp.features.gems;

/** Source orbit and rotation parameters for the seven-fragment ritual crown. */
final class GoldRitualCrownGeometry {
    private static final double[] SPEED = {.068, .092, .054, .083, .061, .098, .075};
    private static final double[] PHASE = {0, 1.4, 2.9, 4.3, .8, 2.2, 3.7};
    private static final float[][] AXIS = {
            {.85f, .35f, .38f}, {-.70f, .50f, .51f}, {.92f, -.20f, .34f},
            {-.65f, -.60f, .46f}, {.78f, .45f, -.43f}, {-.88f, .30f, -.36f}, {.60f, -.65f, .46f}
    };
    record Point(double x, double y, double z) { }
    private GoldRitualCrownGeometry() { }
    static Point point(long tick, int index) {
        double angle = tick * .038 + index * Math.PI * 2 / 7;
        double bob = Math.sin((tick + index * 7) * .1) * .025;
        return new Point(.48 * Math.cos(angle), .42 + bob, .48 * Math.sin(angle));
    }
    static double rotation(long tick, int index) { return PHASE[index] + tick * SPEED[index]; }
    static float axis(int index, int coordinate) { return AXIS[index][coordinate]; }
}
