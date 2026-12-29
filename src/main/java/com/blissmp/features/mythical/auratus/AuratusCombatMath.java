package com.blissmp.features.mythical.auratus;

final class AuratusCombatMath {
    private AuratusCombatMath() { }

    static boolean withinGrace(long now, long started, double durationMillis) {
        return started > 0 && durationMillis > 0 && now >= started && now - started < durationMillis;
    }

    static int extendShieldCooldown(int ticks) {
        return ticks > 0 && ticks < 90 ? ticks + 10 : ticks;
    }
}
