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

    @Test void beastSoundsMatchTheSource() {
        assertEquals(List.of(
                new AwakenedGoldSounds.Cue("entity.wither.ambient", .8f, 1.6f),
                new AwakenedGoldSounds.Cue("block.respawn_anchor.charge", 1.2f, .6f)), AwakenedGoldSounds.BEAST_OPEN);
        assertEquals(List.of(new AwakenedGoldSounds.Cue("block.beacon.ambient", .8f, 1.8f)),
                AwakenedGoldSounds.BEAST_PULSE);
    }

    @Test void raylerCuesAndDynamicPitchMatchTheSource() {
        assertEquals(List.of(
                new AwakenedGoldSounds.Cue("block.beacon.power_select", 1.5f, 1.4f),
                new AwakenedGoldSounds.Cue("entity.illusioner.cast_spell", 1.2f, .8f),
                new AwakenedGoldSounds.Cue("block.amethyst_block.resonate", 1.5f, .6f)), AwakenedGoldSounds.RAYLER_OPEN);
        assertEquals(List.of(
                new AwakenedGoldSounds.Cue("block.amethyst_block.chime", 1f, .72f),
                new AwakenedGoldSounds.Cue("entity.firework_rocket.twinkle_far", .6f, 1.4f)), AwakenedGoldSounds.raylerPulse(3));
        assertEquals(List.of(
                new AwakenedGoldSounds.Cue("entity.generic.explode", 1.2f, 1.3f),
                new AwakenedGoldSounds.Cue("entity.firework_rocket.large_blast", 1.5f, .9f),
                new AwakenedGoldSounds.Cue("block.amethyst_block.resonate", 1.5f, 1.6f)), AwakenedGoldSounds.RAYLER_END);
    }

    @Test void snapOpeningMatchesSourceCues() {
        assertEquals(List.of(
                new AwakenedGoldSounds.Cue("block.amethyst_block.break", 1.2f, 1.6f),
                new AwakenedGoldSounds.Cue("block.bell.use", 1f, 1.8f),
                new AwakenedGoldSounds.Cue("entity.zombie_villager.cure", .6f, 2f)), AwakenedGoldSounds.SNAP_OPEN);
    }

    @Test void blackFlashCuesMatchBothSourceStages() {
        assertEquals(List.of(
                new AwakenedGoldSounds.Cue("entity.generic.explode", 1.3f, 1.5f),
                new AwakenedGoldSounds.Cue("entity.player.attack.crit", 1.5f, .6f),
                new AwakenedGoldSounds.Cue("block.beacon.power_select", 1.5f, 2f),
                new AwakenedGoldSounds.Cue("entity.lightning_bolt.thunder", .6f, 1.8f)), AwakenedGoldSounds.BLACK_FLASH_OPEN);
        assertEquals(List.of(
                new AwakenedGoldSounds.Cue("block.amethyst_block.resonate", 1.5f, 1.4f),
                new AwakenedGoldSounds.Cue("entity.firework_rocket.twinkle", 1.2f, 1.2f)), AwakenedGoldSounds.BLACK_FLASH_DELAYED);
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
