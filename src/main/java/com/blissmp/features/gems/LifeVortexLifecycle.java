package com.blissmp.features.gems;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Main-thread Vortex timers and one best-effort cleanup for a single cast. */
final class LifeVortexLifecycle {
    private final List<Runnable> cancellations = new ArrayList<>();
    private final Runnable cleanup;
    private final Consumer<RuntimeException> report;
    private boolean finished;

    LifeVortexLifecycle(Runnable cleanup, Consumer<RuntimeException> report) {
        this.cleanup = cleanup;
        this.report = report;
    }

    boolean active() { return !finished; }

    void track(Runnable cancel) {
        if (finished) attempt(cancel);
        else cancellations.add(cancel);
    }

    void finish() {
        if (finished) return;
        finished = true;
        for (Runnable cancel : cancellations) attempt(cancel);
        cancellations.clear();
        attempt(cleanup);
    }

    private void attempt(Runnable action) {
        try { action.run(); }
        catch (RuntimeException ex) { report.accept(ex); }
    }
}
