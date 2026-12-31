package com.blissmp.features.gems;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;

/** Particle-only Wrath effects; never modifies terrain or combat state. */
final class WrathVisual {
    private static final int[] GOLD = {0x8e7f4a, 0xa89850, 0x6e6030, 0xbeaa60, 0x7e703c};
    private static final int[] ASH = {0xb0b0b4, 0x96969a, 0x808084, 0x68686c, 0x545458, 0x3e3e42};
    private WrathVisual() { }

    static void windup(Location center, int tick) {
        World world = center.getWorld();
        if (WrathVisualGeometry.chime(tick))
            world.playSound(center, "block.amethyst_block.chime", 1f, (float) (.8 + tick * .06));
        if (tick == 13) world.playSound(center, "entity.illusioner.prepare_mirror", 1.2f, .8f);
        if (tick <= 12 && tick % 2 == 0) {
            world.spawnParticle(Particle.END_ROD, center.clone().add(0, .4, 0), 12, 3, .2, 3, 0);
            world.spawnParticle(Particle.DUST, center.clone().add(0, .4, 0), 12, 3, .2, 3, 0,
                    dust(GOLD[tick % GOLD.length], 1.2f));
        }
        if (!WrathVisualGeometry.spiral(tick)) return;
        int phase = tick - 12;
        for (int arm = 1; arm <= 4; arm++) for (int step = 1; step <= 10; step++) {
            var point = WrathVisualGeometry.spiralPoint(phase, arm, step);
            if (point != null) point(center, point.x(), .25, point.z(), dust(GOLD[(arm + step) % GOLD.length], 1.3f));
        }
        world.spawnParticle(Particle.DUST, center.clone().add(0, .7, 0), 12, 1.4, .5, 1.4, 0,
                dust(0xffffff, 1f));
    }

    static void burst(Location center) {
        World world = center.getWorld();
        world.playSound(center, "entity.firework_rocket.large_blast", 1.2f, .8f);
        world.spawnParticle(Particle.DUST, center.clone().add(0, 1, 0), 60, 1.2, .8, 1.2, 0,
                dust(0xd8b868, 2.8f));
    }

    static void aftermath(Location center, int tick) {
        if (WrathVisualGeometry.aftermathPulse(tick)) {
            for (int ray = 1; ray <= 10; ray++) for (int step = 1; step <= 13; step += 2) {
                var p = WrathVisualGeometry.aftermathPoint(ray, step);
                point(center, p.x(), .1, p.z(), dust(ASH[(ray + step) % ASH.length], 3f));
            }
        }
        if (tick <= 20 && tick % 2 == 0) {
            center.getWorld().spawnParticle(Particle.DUST, center.clone().add(0, 1, 0), 3, 1.5, .8, 1.5, 0,
                    dust(GOLD[tick % GOLD.length], 1f));
        }
    }

    private static Particle.DustOptions dust(int rgb, float size) {
        return new Particle.DustOptions(Color.fromRGB(rgb), size);
    }
    private static void point(Location center, double x, double y, double z, Particle.DustOptions dust) {
        Location at = center.clone().add(x, y, z);
        World world = center.getWorld();
        if (world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4))
            world.spawnParticle(Particle.DUST, at, 1, 0, 0, 0, 0, dust, true);
    }
}
