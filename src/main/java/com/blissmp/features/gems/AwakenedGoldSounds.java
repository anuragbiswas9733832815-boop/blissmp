package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import org.bukkit.Location;

import java.util.List;

/** Source-ordered opening and pulse sounds for the second Awakened Gold set. */
final class AwakenedGoldSounds {
    record Cue(String key, float volume, float pitch) { }
    static final List<Cue> SNAP_OPEN = List.of(
            new Cue("block.amethyst_block.break", 1.2f, 1.6f),
            new Cue("block.bell.use", 1f, 1.8f),
            new Cue("entity.zombie_villager.cure", .6f, 2f));
    static final List<Cue> BLACK_FLASH_OPEN = List.of(
            new Cue("entity.generic.explode", 1.3f, 1.5f),
            new Cue("entity.player.attack.crit", 1.5f, .6f),
            new Cue("block.beacon.power_select", 1.5f, 2f),
            new Cue("entity.lightning_bolt.thunder", .6f, 1.8f));
    static final List<Cue> BLACK_FLASH_DELAYED = List.of(
            new Cue("block.amethyst_block.resonate", 1.5f, 1.4f),
            new Cue("entity.firework_rocket.twinkle", 1.2f, 1.2f));
    static final List<Cue> BEAST_OPEN = List.of(
            new Cue("entity.wither.ambient", .8f, 1.6f),
            new Cue("block.respawn_anchor.charge", 1.2f, .6f));
    static final List<Cue> LADDER_OPEN = List.of(
            new Cue("block.bell.resonate", 1.5f, 1f),
            new Cue("block.beacon.power_select", 1.5f, 1f),
            new Cue("entity.lightning_bolt.thunder", 1f, 1.4f),
            new Cue("block.beacon.activate", 1.5f, .8f),
            new Cue("entity.generic.explode", 1f, 1.2f));
    static final List<Cue> LADDER_PULSE = List.of(
            new Cue("entity.item.break", 1f, .9f),
            new Cue("block.bell.use", 1f, .7f));

    private AwakenedGoldSounds() { }

    static void play(BlissMP plugin, Location at, List<Cue> cues) {
        AwakenedSnapBatch.each(cues, cue -> at.getWorld().playSound(at, cue.key(), cue.volume(), cue.pitch()),
                ex -> plugin.getLogger().warning("Awakened Gold sound failed: " + ex));
    }
}
