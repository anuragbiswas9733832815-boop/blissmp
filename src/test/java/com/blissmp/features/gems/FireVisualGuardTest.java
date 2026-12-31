package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class FireVisualGuardTest {
    @Test void failedCampfireParticlesDoNotPreventFollowingBuffStep() {
        var effects = new ArrayList<String>();
        var guard = new FireVisualGuard(ex -> effects.add("reported"));
        guard.run(() -> { throw new IllegalStateException("particle"); });
        effects.add("buff");
        guard.run(() -> effects.add("particle"));
        assertEquals(List.of("reported", "buff"), effects);
    }
    @Test void failingPulseDisablesOnlyThatCastAndDoesNotPreventLifecycleSteps() {
        var errors = new ArrayList<RuntimeException>();
        var steps = new ArrayList<String>();
        var cast = new FireVisualGuard(errors::add);
        var other = new FireVisualGuard(ex -> fail("unexpected"));
        cast.run(() -> { throw new IllegalStateException("particle"); });
        steps.add("conversion");
        cast.run(() -> fail("failed cast should not render again"));
        other.run(() -> steps.add("other visual"));
        steps.add("restore");
        assertEquals(List.of("conversion", "other visual", "restore"), steps);
        assertEquals(1, errors.size());
    }
}
