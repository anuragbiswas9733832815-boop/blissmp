package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class LifeVortexLifecycleTest {
    @Test void cancellationFailureDoesNotPreventCleanupOrOtherCancellations() {
        var steps = new ArrayList<String>();
        var errors = new ArrayList<RuntimeException>();
        var lifecycle = new LifeVortexLifecycle(() -> steps.add("restore"), errors::add);
        assertTrue(lifecycle.active());
        lifecycle.track(() -> { steps.add("first"); throw new IllegalStateException("timer"); });
        lifecycle.track(() -> steps.add("second"));
        lifecycle.finish();
        assertFalse(lifecycle.active());
        lifecycle.finish();
        lifecycle.track(() -> steps.add("late cancellation"));
        assertEquals(List.of("first", "second", "restore", "late cancellation"), steps);
        assertEquals(1, errors.size());
    }

    @Test void cleanupRunsOnlyOnceEvenIfItThrows() {
        var steps = new ArrayList<String>();
        var errors = new ArrayList<RuntimeException>();
        var lifecycle = new LifeVortexLifecycle(() -> {
            steps.add("restore");
            throw new IllegalStateException("cleanup");
        }, errors::add);
        lifecycle.finish();
        lifecycle.finish();
        assertEquals(List.of("restore"), steps);
        assertEquals(1, errors.size());
        assertFalse(lifecycle.active());
    }
}
