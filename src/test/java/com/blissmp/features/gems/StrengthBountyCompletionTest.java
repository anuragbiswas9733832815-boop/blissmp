package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class StrengthBountyCompletionTest {
    @Test void onlyReachesWithinSameWorldAndSixteenBlocks() {
        assertTrue(StrengthBountyCompletion.reached(true, 0));
        assertTrue(StrengthBountyCompletion.reached(true, 16));
        assertFalse(StrengthBountyCompletion.reached(true, 16.001));
        assertFalse(StrengthBountyCompletion.reached(false, 1));
        assertFalse(StrengthBountyCompletion.reached(true, -1));
        assertFalse(StrengthBountyCompletion.reached(true, Double.NaN));
        assertFalse(StrengthBountyCompletion.reached(true, Double.POSITIVE_INFINITY));
        assertEquals(390_000L, StrengthBountyCompletion.COOLDOWN_MILLIS);
    }

    @Test void failuresDoNotPreventLaterCompletionSteps() {
        var calls = new ArrayList<String>();
        var errors = new ArrayList<RuntimeException>();
        StrengthBountyCompletion.complete(
                () -> { calls.add("message"); throw new IllegalStateException("message"); },
                () -> { calls.add("cleanup"); throw new IllegalStateException("cleanup"); },
                () -> calls.add("cooldown"), errors::add);
        assertEquals(List.of("message", "cleanup", "cooldown"), calls);
        assertEquals(2, errors.size());
    }
}
