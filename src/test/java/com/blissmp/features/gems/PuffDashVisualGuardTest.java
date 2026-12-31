package com.blissmp.features.gems;

import static org.junit.jupiter.api.Assertions.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class PuffDashVisualGuardTest {
    @Test void disablesOnlyFailingSessionAndReportsOnce() {
        AtomicInteger calls = new AtomicInteger();
        AtomicReference<RuntimeException> report = new AtomicReference<>();
        PuffDashVisualGuard first = new PuffDashVisualGuard(report::set);
        PuffDashVisualGuard second = new PuffDashVisualGuard(ex -> fail("unexpected failure"));
        RuntimeException failure = new IllegalStateException("visual failure");
        first.run(() -> { calls.incrementAndGet(); throw failure; });
        first.run(calls::incrementAndGet);
        second.run(calls::incrementAndGet);
        assertSame(failure, report.get());
        assertEquals(2, calls.get());
    }
}
