package com.blissmp.features.gems;

import java.util.HashSet;
import java.util.Set;
import java.util.function.BiConsumer;

/** Isolates campfire pulse steps and reports each recurring failure category once per session. */
final class FireCampfirePulse {
    private final Set<String> reported = new HashSet<>();
    private final BiConsumer<String, RuntimeException> report;

    FireCampfirePulse(BiConsumer<String, RuntimeException> report) { this.report = report; }

    void attempt(String stage, Runnable action) {
        try { action.run(); }
        catch (RuntimeException ex) {
            if (reported.add(stage)) report.accept(stage, ex);
        }
    }
}
