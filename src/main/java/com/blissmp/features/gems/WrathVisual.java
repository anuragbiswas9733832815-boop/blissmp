package com.blissmp.features.gems;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import java.util.concurrent.ThreadLocalRandom;

/** Particle-only Wrath effects; never modifies terrain or combat state. */
final class WrathVisual {
    private static final int[] GOLD = {0x8e7f4a, 0xa89850, 0x6e6030, 0xbeaa60, 0x7e703c};
    private static final int[] BURST = {0xf6f4ec, 0xe6dab6, 0xcbb98a, 0x7a7874, 0x3c3a38, 0xd8b868, 0x0f0c0a};
    private static final int[] ASH = {0xb0b0b4, 0x96969a, 0x808084, 0x68686c, 0x545458, 0x3e3e42};
    private WrathVisual() { }

    static void windup(Location center, int tick) {
        World world = center.getWorld();
        if (WrathVisualGeometry.chime(tick))
            world.playSound(center, "block.amethyst_block.chime", 1f, (float) (.8 + tick * .06));
        if (tick == 13) world.playSound(center, "entity.illusioner.prepare_mirror", 1.2f, .8f);
        ThreadLocalRandom random = ThreadLocalRandom.current();
        if (WrathVisualGeometry.scatter(tick)) {
            for (int i = 0; i < 30; i++) {
                var p = WrathVisualGeometry.disk(random.nextDouble(Math.PI * 2), random.nextDouble(), 10);
                particle(center, p.x(), random.nextDouble(.1, .7), p.z(), Particle.END_ROD);
            }
            for (int i = 0; i < 16; i++) {
                var p = WrathVisualGeometry.disk(random.nextDouble(Math.PI * 2), random.nextDouble(), 9);
                point(center, p.x(), random.nextDouble(.1, .5), p.z(),
                        dust(GOLD[random.nextInt(GOLD.length)], (float) random.nextDouble(.9, 1.4)));
            }
            if (random.nextDouble() < .6) {
                double angle = random.nextDouble(Math.PI * 2), radius = random.nextDouble(2, 8);
                point(center, Math.cos(angle) * radius, random.nextDouble(.3, 1.5), Math.sin(angle) * radius,
                        dust(0xd8b868, (float) random.nextDouble(2.6, 3.4)));
            }
            world.spawnParticle(Particle.END_ROD, center.clone().add(0, .4, 0), 3, 4, .2, 4, 0, null, true);
        }
        if (!WrathVisualGeometry.spiral(tick)) return;
        int phase = tick - 12;
        for (int arm = 1; arm <= 4; arm++) for (int step = 1; step <= 10; step++) {
            var point = WrathVisualGeometry.spiralPoint(phase, arm, step);
            if (point == null) continue;
            point(center, point.x(), .25, point.z(), dust(GOLD[random.nextInt(GOLD.length)], 1.3f), .08);
            if (random.nextDouble() < .25) point(center, point.x(), .4, point.z(), dust(0xd8b868, 1.6f), .1);
        }
        for (int i = 0; i < 22; i++) {
            double a = random.nextDouble(Math.PI * 2), r = random.nextDouble(2.6);
            point(center, Math.cos(a) * r, random.nextDouble(.1, 1.4), Math.sin(a) * r,
                    dust(0xffffff, (float) random.nextDouble(.8, 1.4)));
        }
    }

    static void burst(Location center) {
        World world = center.getWorld();
        world.playSound(center, "entity.firework_rocket.large_blast", 1.2f, .8f);
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int i = 0; i < 110; i++) {
            var p = WrathVisualGeometry.burstPoint(random.nextDouble(-1, 1), random.nextDouble(-.2, 1),
                    random.nextDouble(-1, 1), random.nextDouble(.3, 3));
            point(center, p.x(), 1 + p.y(), p.z(),
                    dust(BURST[random.nextInt(BURST.length)], (float) random.nextDouble(2.8, 4)));
        }
    }

    static void aftermath(Location center, int tick) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        if (WrathVisualGeometry.aftermathPulse(tick)) {
            for (int ray = 1; ray <= 10; ray++) for (int step = 1; step <= 13; step++) {
                double jitter = random.nextDouble(-12, 12);
                int color = ASH[random.nextInt(ASH.length)];
                var p = WrathVisualGeometry.aftermathPoint(ray, step, jitter, 0);
                point(center, p.x(), .1, p.z(), dust(color, (float) random.nextDouble(3, 4)), .12);
                if (random.nextDouble() < .4) {
                    var extra = WrathVisualGeometry.aftermathPoint(ray, step, jitter, .3);
                    point(center, extra.x(), .1, extra.z(), dust(color, (float) random.nextDouble(2.4, 3.4)), .12);
                }
            }
        }
        if (tick >= 1 && tick <= 20) {
            for (int i = 0; i < 3; i++) {
                point(center, random.nextDouble(-1.5, 1.5), random.nextDouble(.5, tick * .25 + 1),
                        random.nextDouble(-1.5, 1.5),
                        dust(GOLD[random.nextInt(GOLD.length)], (float) random.nextDouble(.8, 1.4)));
            }
        }
    }

    private static Particle.DustOptions dust(int rgb, float size) {
        return new Particle.DustOptions(Color.fromRGB(rgb), size);
    }
    private static void point(Location center, double x, double y, double z, Particle.DustOptions dust) {
        point(center, x, y, z, dust, 0);
    }
    private static void point(Location center, double x, double y, double z, Particle.DustOptions dust, double offset) {
        Location at = center.clone().add(x, y, z);
        World world = center.getWorld();
        if (world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4))
            world.spawnParticle(Particle.DUST, at, 1, offset, offset, offset, 0, dust, true);
    }
    private static void particle(Location center, double x, double y, double z, Particle particle) {
        Location at = center.clone().add(x, y, z);
        World world = center.getWorld();
        if (world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4))
            world.spawnParticle(particle, at, 1, 0, 0, 0, 0, null, true);
    }
}
