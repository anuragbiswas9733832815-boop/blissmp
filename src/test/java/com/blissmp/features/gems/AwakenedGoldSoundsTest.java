package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class AwakenedGoldSoundsTest {
    @Test void ladderOpeningFollowsSourceOrderVolumeAndPitch() {
        assertEquals(List.of(
                new AwakenedGoldSounds.Cue("block.bell.resonate", 1.5f, 1f),
                new AwakenedGoldSounds.Cue("block.beacon.power_select", 1.5f, 1f),
                new AwakenedGoldSounds.Cue("entity.lightning_bolt.thunder", 1f, 1.4f),
                new AwakenedGoldSounds.Cue("block.beacon.activate", 1.5f, .8f),
                new AwakenedGoldSounds.Cue("entity.generic.explode", 1f, 1.2f)), AwakenedGoldSounds.LADDER_OPEN);
        assertEquals(2, AwakenedGoldSounds.BEAST_OPEN.size());
        assertEquals(2, AwakenedGoldSounds.LADDER_PULSE.size());
    }

    @Test void failedCueDoesNotPreventFollowingSourceCues() {
        List<String> played = new ArrayList<>();
        List<RuntimeException> failures = new ArrayList<>();
        AwakenedSnapBatch.each(AwakenedGoldSounds.LADDER_OPEN, cue -> {
            if (cue.key().equals("block.beacon.power_select")) throw new IllegalStateException("sound");
            played.add(cue.key());
        }, failures::add);
        assertEquals(List.of("block.bell.resonate", "entity.lightning_bolt.thunder",
                "block.beacon.activate", "entity.generic.explode"), played);
        assertEquals(1, failures.size());
    }
}
