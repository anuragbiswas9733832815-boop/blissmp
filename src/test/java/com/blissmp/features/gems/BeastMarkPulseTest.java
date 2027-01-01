package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.jupiter.api.Assertions.assertEquals;

class BeastMarkPulseTest {
    @Test void failedParticlesAreDisabledButPeriodicSoundsContinue() {
        var steps = new ArrayList<String>();
        var pulse = new BeastMarkPulse(ex -> steps.add("reported"));
        pulse.run(19, () -> { throw new IllegalStateException("particle"); }, () -> steps.add("sound"));
        pulse.run(20, () -> steps.add("particle"), () -> steps.add("sound"));
        pulse.run(21, () -> steps.add("particle"), () -> steps.add("sound"));
        pulse.run(40, () -> steps.add("particle"), () -> steps.add("sound"));
        assertEquals(List.of("reported", "sound", "sound"), steps);
    }

    @Test void failureOnSoundTickDoesNotSuppressThatCueOrOtherCasts() {
        var steps = new ArrayList<String>();
        var first = new BeastMarkPulse(ex -> steps.add("reported"));
        var other = new BeastMarkPulse(ex -> steps.add("unexpected"));
        first.run(20, () -> { throw new IllegalStateException("particle"); }, () -> steps.add("sound"));
        other.run(20, () -> steps.add("other particle"), () -> steps.add("other sound"));
        assertEquals(List.of("reported", "sound", "other particle", "other sound"), steps);
    }
}
