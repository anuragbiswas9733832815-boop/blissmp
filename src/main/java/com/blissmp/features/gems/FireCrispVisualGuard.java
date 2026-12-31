package com.blissmp.features.gems;

import java.util.function.Consumer;

/** Disable a failing Crisp's cosmetics without aborting its terrain lifecycle. */
final class FireCrispVisualGuard {
    private final Consumer<RuntimeException> report;
    private boolean failed;

    FireCrispVisualGuard(Consumer<RuntimeException> report) { this.report = report; }
    void run(Runnable draw) {
        if (failed) return;
        try { draw.run(); }
        catch (RuntimeException ex) { failed = true; report.accept(ex); }
    }
}
