package com.blissmp.features.events;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class EnchantedObsidianBreakStagesTest {
    @Test void onlyConsecutiveHitsOnSameBlockAdvance() {
        var stages = new EnchantedObsidianBreakStages();
        var player = UUID.randomUUID();
        assertFalse(stages.secondHit(player, "world:1:2:3"));
        assertFalse(stages.secondHit(player, "world:4:5:6"));
        assertFalse(stages.secondHit(player, "world:1:2:3"));
        assertTrue(stages.secondHit(player, "world:1:2:3"));
        assertFalse(stages.secondHit(player, "world:1:2:3"));
    }
    @Test void removingOrReplacingBlockInvalidatesAllPlayers() {
        var stages = new EnchantedObsidianBreakStages();
        var a = UUID.randomUUID();
        var b = UUID.randomUUID();
        assertFalse(stages.secondHit(a, "x"));
        assertFalse(stages.secondHit(b, "x"));
        stages.forgetBlock("x");
        assertFalse(stages.secondHit(a, "x"));
        assertFalse(stages.secondHit(b, "x"));
    }
    @Test void playerAndShutdownCleanupDoNotAffectOtherStages() {
        var stages = new EnchantedObsidianBreakStages();
        var a = UUID.randomUUID();
        var b = UUID.randomUUID();
        stages.secondHit(a, "x");
        stages.secondHit(b, "y");
        stages.forgetPlayer(a);
        assertFalse(stages.secondHit(a, "x"));
        assertTrue(stages.secondHit(b, "y"));
        stages.clear();
        assertFalse(stages.secondHit(a, "x"));
    }
}
