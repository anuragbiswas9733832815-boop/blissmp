package com.blissmp.features.gems;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FireCampfirePulseTest {
    @Test void failedLabelAndEffectDoNotBlockOtherStepsOrTargets() {
        List<String> events = new ArrayList<>();
        FireCampfirePulse pulse = new FireCampfirePulse((stage, ex) -> events.add("failed " + stage));
        pulse.attempt("label", () -> { throw new IllegalStateException(); });
        pulse.attempt("scan", () -> {
            pulse.attempt("first target", () -> {
                pulse.attempt("regen", () -> { throw new IllegalStateException(); });
                pulse.attempt("saturation", () -> events.add("saturation 1"));
            });
            pulse.attempt("second target", () -> events.add("target 2"));
        });
        assertEquals(List.of("failed label", "failed regen", "saturation 1", "target 2"), events);
    }
    @Test void recurringFailureIsLoggedOnceButRetried() {
        List<String> events = new ArrayList<>();
        FireCampfirePulse pulse = new FireCampfirePulse((stage, ex) -> events.add("reported " + stage));
        for (int i = 0; i < 2; i++) pulse.attempt("regeneration", () -> {
            events.add("attempt"); throw new IllegalStateException();
        });
        pulse.attempt("saturation", () -> { throw new IllegalStateException(); });
        assertEquals(List.of("attempt", "reported regeneration", "attempt", "reported saturation"), events);
    }
}
