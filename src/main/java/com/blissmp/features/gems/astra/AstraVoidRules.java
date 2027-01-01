package com.blissmp.features.gems.astra;

/** Conservative eligibility and cooldown rules for ordinary Astra Void. */
final class AstraVoidRules {
    private AstraVoidRules() { }
    static long cooldownMillis(Integer energy, boolean gold) {
        if (gold) return 150_000;
        if (energy == null || energy <= 0) return 0;
        return switch (energy) {
            case 1 -> 180_000;
            case 2 -> 170_000;
            case 3 -> 160_000;
            case 4 -> 155_000;
            default -> 150_000;
        };
    }
    static boolean mayRefresh(Object existing) {
        if (existing == null) return true;
        if (!(existing instanceof Number number)) return false;
        double value = number.doubleValue();
        return Double.isFinite(value) && value <= 2;
    }
    static boolean target(boolean sameOwner, boolean sameWorld, boolean online, boolean valid,
                          boolean dead, boolean trusted, double distanceSquared) {
        return !sameOwner && sameWorld && online && valid && !dead && !trusted
                && Double.isFinite(distanceSquared) && distanceSquared >= 0 && distanceSquared <= 64;
    }
}
