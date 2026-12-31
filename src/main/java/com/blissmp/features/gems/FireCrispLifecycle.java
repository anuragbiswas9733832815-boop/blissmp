package com.blissmp.features.gems;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** A single main-thread Crisp session: cancel its timers and run cleanup once. */
final class FireCrispLifecycle {
    private final List<Runnable> cancellations = new ArrayList<>();
    private final Runnable cleanup;
    private final Consumer<RuntimeException> report;
    private boolean finished;

    FireCrispLifecycle(Runnable cleanup, Consumer<RuntimeException> report) {
        this.cleanup = cleanup;
        this.report = report;
    }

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
