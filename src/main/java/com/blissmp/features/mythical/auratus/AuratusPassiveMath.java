package com.blissmp.features.mythical.auratus;

final class AuratusPassiveMath {
    private AuratusPassiveMath() { }

    static boolean sneakBurst(boolean allowed, boolean online, boolean alive, boolean sameWorld,
                              boolean sneaking, boolean holding, boolean passiveEnabled, boolean burstEnabled) {
        return allowed && online && alive && sameWorld && sneaking && holding && passiveEnabled && burstEnabled;
    }

    static int mendedDamage(int damage, int amount) {
        return (int) Math.max(0L, (long) damage - Math.max(0, amount));
    }

    static int graspDamage(int damage, double percent, double randomUnit) {
        double keep = Math.max(0, damage * (1.0 - percent / 100.0));
        int whole = (int) Math.floor(keep);
        // Skript's chance without a percent sign expects a probability from 0 to 1.
        return randomUnit < keep - whole ? whole + 1 : whole;
    }
}
