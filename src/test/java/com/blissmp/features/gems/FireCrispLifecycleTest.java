package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class FireCrispLifecycleTest {
    @Test void cleanupRunsOnceEvenWhenCancellationFails() {
        var events = new ArrayList<String>();
        var errors = new ArrayList<RuntimeException>();
        var session = new FireCrispLifecycle(() -> events.add("restore"), errors::add);
        session.track(() -> { events.add("first"); throw new IllegalStateException(); });
        session.track(() -> events.add("second"));
        session.finish();
        session.finish();
        session.track(() -> events.add("late"));
        assertEquals(List.of("first", "second", "restore", "late"), events);
        assertEquals(1, errors.size());
    }
}
