package com.blissmp.features.gems;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PuffDashEffectsTest {
    @Test void soundFailureDoesNotSuppressRemainingSoundsOrNotice() {
        List<String> calls = new ArrayList<>();
        PuffDashEffects.run(List.of(
                () -> { throw new IllegalStateException("sound"); },
                () -> calls.add("sound"), () -> calls.add("notice")),
                ex -> calls.add("failed"));
        assertEquals(List.of("failed", "sound", "notice"), calls);
    }
}
