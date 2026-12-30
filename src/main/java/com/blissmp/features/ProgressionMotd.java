package com.blissmp.features;

import java.util.function.IntPredicate;

/** Progression ping display: highest enabled phase wins, as in updated prog.sk. */
final class ProgressionMotd {
    private static final String[] COLORS = {
            "#F9F4D3", "#CAFCA4", "#FF5555", "#EB2ED8", "#7CDAA0", "#E040E0"
    };
    private static final String[] DETAILS = {
            "The gems are waiting", "The creation of everything", "Into the fire",
            "The next journey", "Village and pillage", "The balance will be tested"
    };

    private ProgressionMotd() { }

    static int phase(IntPredicate active) {
        for (int phase = 5; phase >= 1; phase--) {
            if (active.test(phase)) return phase;
        }
        return 0;
    }

    static String defaultLabel(int phase) {
        int safe = safePhase(phase);
        return "<" + COLORS[safe] + ">" + (safe == 0 ? "Starting soon" : "Progression " + safe) + "</" + COLORS[safe] + ">";
    }

    static String defaultDetail(int phase) {
        return "<gray>" + DETAILS[safePhase(phase)] + "</gray>";
    }

    private static int safePhase(int phase) {
        return phase >= 1 && phase <= 5 ? phase : 0;
    }
}
