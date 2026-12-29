package com.blissmp.features.mythical.prismatic;

final class PrismaticEdgeMath {
    private PrismaticEdgeMath() { }

    static int nextCombo(int previous, int elapsed, int window) {
        return elapsed >= 0 && elapsed <= window ? Math.min(previous + 1, 1000) : 1;
    }

    static double reachBonus(int combo, double base, double step, double max) {
        return Math.max(0, Math.min(max, base + combo * step) - base);
    }

    static double charge(double current, double added) {
        return Math.max(0, Math.min(9, current + added));
    }

    enum ParryResult { NONE, PERFECT, WEAK }

    static ParryResult parryResult(int elapsed, int perfect, int window) {
        if (elapsed < 0 || elapsed > window) return ParryResult.NONE;
        return elapsed <= perfect ? ParryResult.PERFECT : ParryResult.WEAK;
    }

    static long cooldownTicks(double seconds, double multiplier) {
        return (long) Math.ceil(seconds * multiplier * 20);
    }

    static boolean riposteAvailable(int elapsed, int window) {
        return elapsed >= 0 && elapsed <= window;
    }

    static boolean inRiposteCone(double forwardX, double forwardZ, double x, double z) {
        double length = Math.hypot(x, z);
        if (length < .001) length = 1;
        return (x * forwardX + z * forwardZ) / length > .3;
    }

    static boolean doubleTap(int previousTick, int now, int window) {
        return previousTick >= 0 && now >= previousTick && now - previousTick <= window;
    }

    static int nextDashCount(int previousCount, int previousTick, int now, int window) {
        return doubleTap(previousTick, now, window) ? Math.min(1000, previousCount + 1) : 1;
    }

    static double dashVertical(double directionY, double speed, double hop) {
        return directionY * speed + hop * (1 - Math.abs(directionY));
    }

    static boolean longDoubleClick(int previous, int now, int window) {
        return previous >= 0 && now - previous >= 1 && now - previous <= window;
    }

    static boolean inLongCone(double fx, double fz, double x, double y, double z) {
        if (Math.abs(y) > 3) return false;
        double distance = Math.hypot(x, z);
        return distance <= .1 || (x * fx + z * fz) / distance >= .45;
    }

    static boolean miniReady(int previous, int now, double cooldownTicks) {
        return previous < 0 || (now >= previous && now - previous >= cooldownTicks);
    }

    static int displayBarColor(int index, double charge, int tick) {
        return index + 1 <= charge ? -1 : Math.floorMod(tick / 6 + index, 8);
    }

    static double starCoordinate(double value) {
        return signedPower(value, 8.0 / 3.0);
    }

    static double signedPower(double value, double exponent) {
        return Math.copySign(Math.pow(Math.abs(value), exponent), value);
    }

    static boolean fragile(String name) {
        return name.contains("LEAVES") || name.contains("GLASS") || name.contains("VINE")
                || name.contains("FERN") || name.contains("DEAD_BUSH") || name.contains("COBWEB")
                || name.contains("HANGING_ROOTS") || name.contains("GLOW_LICHEN")
                || name.contains("SAPLING") || name.contains("SEAGRASS") || name.contains("KELP")
                || name.contains("LICHEN") || name.equals("SHORT_GRASS") || name.equals("TALL_GRASS")
                || name.equals("SNOW") || name.equals("MANGROVE_ROOTS")
                || name.equals("SPORE_BLOSSOM") || name.equals("MOSS_CARPET");
    }

    static double config(Object value, double fallback, double min, double max) {
        if (!(value instanceof Number n)) return fallback;
        double number = n.doubleValue();
        return Double.isFinite(number) && number >= min && number <= max ? number : fallback;
    }
}
