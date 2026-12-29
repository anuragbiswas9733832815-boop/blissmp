package com.blissmp.features.events;

/** Bounds server-supplied event settings and makes duration arithmetic explicit. */
final class EnergyGamesSettings {
    private EnergyGamesSettings() { }
    static int hours(int configured) { return Math.max(1, Math.min(720, configured)); }
    static long hoursMillis(int hours) { return (long) hours * 3_600_000L; }
    static int tokenCost(int configured) { return Math.max(1, Math.min(64, configured)); }
}
