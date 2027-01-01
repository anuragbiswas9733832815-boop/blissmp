package com.blissmp.features.gems;

import java.util.function.Consumer;

/** Keep a failed particle renderer from suppressing later mark sounds. */
final class BeastMarkPulse {
    private final Consumer<RuntimeException> report;
    private boolean particlesFailed;

    BeastMarkPulse(Consumer<RuntimeException> report) { this.report = report; }

    void run(int tick, Runnable particles, Runnable sound) {
        if (!particlesFailed) {
            try { particles.run(); }
            catch (RuntimeException ex) {
                particlesFailed = true;
                report.accept(ex);
            }
        }
        if (tick % 20 == 0) sound.run();
    }
}
