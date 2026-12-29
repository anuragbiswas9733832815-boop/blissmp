package com.blissmp.features.mythical.auratus;

final class AuratusCombatMath {
    private AuratusCombatMath() { }

    static boolean withinOneTick(int now, int previous) {
        return previous >= 0 && now >= previous && now - previous <= 1;
    }

    static double cooldownSeconds(Object value, double fallback) {
        double seconds;
        if (value instanceof Number number) seconds = number.doubleValue();
        else if (value instanceof String text) {
            try { seconds = Double.parseDouble(text); }
            catch (NumberFormatException ignored) { return fallback; }
        } else return fallback;
        return Double.isFinite(seconds) && seconds >= 1 ? seconds : fallback;
    }

    static boolean withinGrace(long now, long started, double durationMillis) {
        return started > 0 && durationMillis > 0 && now >= started && now - started < durationMillis;
    }

    static double boundedNumber(Object value, double fallback, double min, double max) {
        if (!(value instanceof Number number)) return fallback;
        double result = number.doubleValue();
        return Double.isFinite(result) && result >= min && result <= max ? result : fallback;
    }

    static double nextChainSpeed(double speed, double maximum, double ramp) {
        return speed < maximum ? Math.min(maximum, speed + ramp) : speed;
    }

    static final class ReelProgress {
        private double best = Double.POSITIVE_INFINITY;
        private int stalledTicks;

        boolean stalled(double distance) {
            if (distance < best - 0.1) {
                best = distance;
                stalledTicks = 0;
            } else {
                stalledTicks++;
            }
            return stalledTicks >= 6;
        }
    }

    static double returnSpeed(double initial, double ramp, int tick) {
        return Math.min(7.5, initial + Math.max(0, tick - 1) * ramp);
    }

    static boolean inLeashBody(double x, double y, double z, double height) {
        return x * x + z * z <= 1.4 * 1.4 && y >= -0.3 && y <= height + 0.3;
    }

    static boolean refundChains(boolean projectile, Object configured) {
        return !projectile && !Boolean.FALSE.equals(configured);
    }

    static boolean liftEligible(boolean sameOwner, boolean trusted, double distanceSquared,
                                long now, long hitAt) {
        return sameOwner && !trusted && distanceSquared <= 16
                && withinGrace(now, hitAt, 5000);
    }

    static int extendShieldCooldown(int ticks) {
        return ticks > 0 && ticks < 90 ? ticks + 10 : ticks;
    }
}
