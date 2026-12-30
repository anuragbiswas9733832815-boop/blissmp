package com.blissmp.features.events;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import static com.blissmp.features.events.ProgressionGlowOwnership.Change.*;
import static com.blissmp.features.events.ProgressionGlowOwnership.Reason.*;
import static org.junit.jupiter.api.Assertions.*;

class ProgressionGlowOwnershipTest {
    @Test void inactivePlayersAndPreexistingGlowAreNotCleared() {
        var state = new ProgressionGlowOwnership();
        var player = UUID.randomUUID();
        assertEquals(NONE, state.update(player, OBSIDIAN, false, true, false));
        assertEquals(NONE, state.update(player, OBSIDIAN, true, true, false));
        assertEquals(NONE, state.update(player, OBSIDIAN, false, true, false));
    }
    @Test void overlappingReasonsKeepOurGlowUntilTheLastEnds() {
        var state = new ProgressionGlowOwnership();
        var player = UUID.randomUUID();
        assertEquals(ENABLE, state.update(player, OBSIDIAN, true, false, false));
        assertEquals(NONE, state.update(player, TIER_TWO_GEM, true, true, false));
        assertEquals(NONE, state.update(player, OBSIDIAN, false, true, false));
        assertEquals(DISABLE, state.update(player, TIER_TWO_GEM, false, true, false));
        assertEquals(NONE, state.release(player, true, false));
    }
    @Test void eventOrPotionGlowIsNotClearedAndCanBeReasserted() {
        var state = new ProgressionGlowOwnership();
        var player = UUID.randomUUID();
        assertEquals(ENABLE, state.update(player, OBSIDIAN, true, false, false));
        assertEquals(NONE, state.update(player, OBSIDIAN, false, true, true));
        assertEquals(NONE, state.release(player, true, false));
        assertEquals(ENABLE, state.update(player, TIER_TWO_GEM, true, false, false));
        assertEquals(ENABLE, state.update(player, TIER_TWO_GEM, true, false, false));
        assertEquals(DISABLE, state.release(player, true, false));
    }
}
