package com.blissmp.features.gems;

final class NemAstralVoidRules {
    static final int MAX_SESSIONS = 64;
    static final int PULSES = 60;
    private NemAstralVoidRules() { }
    static boolean canStart(boolean ownerBusy, int active, boolean chunkLoaded) {
        return !ownerBusy && active >= 0 && active < MAX_SESSIONS && chunkLoaded;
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
