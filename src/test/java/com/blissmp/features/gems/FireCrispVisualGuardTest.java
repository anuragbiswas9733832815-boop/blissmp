package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class FireCrispVisualGuardTest {
    @Test void failingPulseDisablesOnlyThatCastAndDoesNotPreventLifecycleSteps() {
        var errors = new ArrayList<RuntimeException>();
        var steps = new ArrayList<String>();
        var cast = new FireCrispVisualGuard(errors::add);
        var other = new FireCrispVisualGuard(ex -> fail("unexpected"));
        cast.run(() -> { throw new IllegalStateException("particle"); });
        steps.add("conversion");
        cast.run(() -> fail("failed cast should not render again"));
        other.run(() -> steps.add("other visual"));
        steps.add("restore");
        assertEquals(List.of("conversion", "other visual", "restore"), steps);
        assertEquals(1, errors.size());
    }
}
