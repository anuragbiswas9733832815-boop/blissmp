package com.blissmp.features.gems;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PuffDashCycleTest {
    @Test void oneTargetFailureDoesNotStopOtherTargetsAndReportsOnce() {
        List<String> steps = new ArrayList<>();
        PuffDashCycle cycle = new PuffDashCycle((stage, ex) -> steps.add("failed " + stage));
        cycle.attempt("scan", () -> {
            for (int i = 0; i < 2; i++) cycle.attempt("target", () -> { throw new IllegalStateException(); });
            cycle.attempt("target", () -> steps.add("other target"));
        });
        assertEquals(List.of("failed target", "other target"), steps);
    }
    @Test void scanFailureDoesNotSuppressFollowingLifecycleSteps() {
        List<String> steps = new ArrayList<>();
        PuffDashCycle cycle = new PuffDashCycle((stage, ex) -> steps.add(stage));
        cycle.attempt("scan", () -> { throw new IllegalStateException(); });
        steps.add("impact");
        assertEquals(List.of("scan", "impact"), steps);
    }
}
