package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class BlackFlashViewersTest {
    @Test void spawnMustReturnTheTrackedLiveDisplay() {
        assertTrue(BlackFlashViewers.spawnReady(true, true, false));
        assertFalse(BlackFlashViewers.spawnReady(false, true, false));
        assertFalse(BlackFlashViewers.spawnReady(true, false, false));
        assertFalse(BlackFlashViewers.spawnReady(true, true, true));
    }
    @Test void shaderDisplaysEachOfThirteenFramesForOneTick() {
        for (int age = 0; age < 13; age++) assertEquals(age, BlackFlashViewers.frameIndex(age, 13));
        assertEquals(-1, BlackFlashViewers.frameIndex(-1, 13));
        assertEquals(-1, BlackFlashViewers.frameIndex(13, 13));
        assertEquals(-1, BlackFlashViewers.frameIndex(0, 0));
    }
    @Test void failuresAndExpiryDoNotPreventOtherViewersUpdating() {
        var viewers = new ArrayList<>(List.of(1, 2, 3, 4));
        var updated = new ArrayList<Integer>();
        var cleaned = new ArrayList<Integer>();
        var errors = new ArrayList<Integer>();
        BlackFlashViewers.update(viewers, id -> {
            updated.add(id);
            if (id == 2) throw new IllegalStateException("teleport");
            return id != 3;
        }, id -> {
            cleaned.add(id);
            if (id == 2) throw new IllegalStateException("cleanup");
        }, (id, error) -> errors.add(id));
        assertEquals(List.of(1, 2, 3, 4), updated);
        assertEquals(List.of(2, 3), cleaned);
        assertEquals(List.of(2, 2), errors);
        assertEquals(List.of(1, 4), viewers);
    }
}
