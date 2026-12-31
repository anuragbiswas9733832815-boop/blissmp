package com.blissmp.features.particles;

import static org.junit.jupiter.api.Assertions.*;

import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class PreviewRenderGuardTest {
    @Test void successfulRenderDoesNotReportFailure() {
        AtomicReference<RuntimeException> reported = new AtomicReference<>();
        assertTrue(PreviewRenderGuard.render(() -> {}, reported::set));
        assertNull(reported.get());
    }

    @Test void failedRenderIsTerminalAndReportsOriginalException() {
        RuntimeException failure = new IllegalStateException("particle failed");
        AtomicReference<RuntimeException> reported = new AtomicReference<>();
        assertFalse(PreviewRenderGuard.render(() -> { throw failure; }, reported::set));
        assertSame(failure, reported.get());
    }
}
