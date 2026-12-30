package com.blissmp.features;

/** Change detection with a periodic refresh so a Minecraft action bar stays visible. */
final class ActionBarRefreshRules {
    static final long REFRESH_NANOS = 1_000_000_000L;

    static boolean shouldSend(String previous, String current, Long lastSent, long now) {
        if (previous == null || current == null || !previous.equalsIgnoreCase(current)
                || lastSent == null) return true;
        long elapsed = now - lastSent;
        return elapsed < 0 || elapsed >= REFRESH_NANOS;
    }
}
