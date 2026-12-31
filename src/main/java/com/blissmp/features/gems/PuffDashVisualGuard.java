package com.blissmp.features.gems;

import java.util.function.Consumer;

/** Stops cosmetic rendering for one dash after its first failure. */
final class PuffDashVisualGuard {
    private final Consumer<RuntimeException> report;
    private boolean failed;

    PuffDashVisualGuard(Consumer<RuntimeException> report) { this.report = report; }

    void run(Runnable visual) {
        if (failed) return;
        try { visual.run(); }
        catch (RuntimeException ex) {
            failed = true;
            report.accept(ex);
        }
    }
}
