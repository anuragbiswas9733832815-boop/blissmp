package com.blissmp.features.server;

final class RitualCreatorRules {
    private RitualCreatorRules() { }
    static int durationSeconds(int configured) { return Math.max(1, Math.min(3600, configured)); }
    static boolean storageSlot(int slot) { return slot >= 0 && slot < 36; }
    static int remainingSeconds(int totalSeconds, int elapsedTicks) {
        int remainingTicks = Math.max(0, totalSeconds * 20 - Math.max(0, elapsedTicks));
        return (remainingTicks + 19) / 20;
    }
    static String time(int seconds) {
        int value = Math.max(0, seconds);
        return (value / 60) + ":" + String.format(java.util.Locale.ROOT, "%02d", value % 60);
    }
}
