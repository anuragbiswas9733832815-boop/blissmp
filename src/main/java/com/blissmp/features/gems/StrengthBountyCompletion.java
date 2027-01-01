package com.blissmp.features.gems;

import java.util.function.Consumer;

/** Updated Bounty completion threshold and independent completion steps. */
final class StrengthBountyCompletion {
    static final long COOLDOWN_MILLIS = 390_000L;
    private StrengthBountyCompletion() { }

    static boolean reached(boolean sameWorld, double distance) {
        return sameWorld && Double.isFinite(distance) && distance >= 0 && distance <= 16;
    }

    static void complete(Runnable announce, Runnable cleanup, Runnable cooldown, Consumer<RuntimeException> report) {
        attempt(announce, report);
        attempt(cleanup, report);
        attempt(cooldown, report);
    }

    private static void attempt(Runnable action, Consumer<RuntimeException> report) {
        try { action.run(); }
        catch (RuntimeException ex) { report.accept(ex); }
    }
}
