package com.blissmp.features.gems;

import java.util.function.Consumer;

/** Disable one failing Fire effect's cosmetics without stopping its gameplay lifecycle. */
final class FireVisualGuard {
    private final Consumer<RuntimeException> report;
    private boolean failed;

    FireVisualGuard(Consumer<RuntimeException> report) { this.report = report; }
    void run(Runnable draw) {
        if (failed) return;
        try { draw.run(); }
        catch (RuntimeException ex) { failed = true; report.accept(ex); }
    }
}
