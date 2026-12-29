package com.blissmp.features.mythical.auratus;

/** Debounces animation fallback against interaction and drop events. */
final class AuratusInputTiming {
    private AuratusInputTiming() { }

    static boolean allowSwing(long now, Long lastLeft, Long lastRightOrDrop) {
        return !recent(now, lastRightOrDrop, 250) && !recent(now, lastLeft, 150);
    }

    private static boolean recent(long now, Long previous, long windowMillis) {
        return previous != null && now - previous < windowMillis;
    }
}
