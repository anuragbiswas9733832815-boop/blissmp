package com.blissmp.features.gems;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.util.Vector;

import java.util.concurrent.ThreadLocalRandom;

/** Bounded rendering of each new section of the awakened Gold Rayler beam. */
final class RaylerVisuals {
    private static final Color[] CORE = {
            Color.fromRGB(215, 20, 30), Color.fromRGB(205, 30, 170), Color.fromRGB(225, 110, 25),
            Color.fromRGB(30, 185, 40), Color.fromRGB(40, 180, 215), Color.fromRGB(225, 210, 35),
            Color.fromRGB(130, 40, 210), Color.fromRGB(60, 70, 225), Color.fromRGB(235, 120, 170),
            Color.fromRGB(220, 220, 228), Color.fromRGB(200, 40, 200)
    };
    private static final Color[] HELIX = {
            Color.fromRGB(200, 186, 112), Color.fromRGB(210, 190, 120), Color.fromRGB(176, 160, 100),
            Color.fromRGB(190, 172, 104), Color.fromRGB(222, 204, 140)
    };
    private static final Color[] CAST = {
            Color.fromRGB(184,168,208), Color.fromRGB(200,190,222), Color.fromRGB(154,154,168),
            Color.fromRGB(136,144,168), Color.fromRGB(200,160,112), Color.fromRGB(216,192,160),
            Color.fromRGB(168,184,144), Color.fromRGB(224,220,232), Color.fromRGB(176,136,104), Color.fromRGB(150,170,180)
    };
    private static final Color[] GOLD = {
            Color.fromRGB(200,152,56), Color.fromRGB(184,136,44), Color.fromRGB(216,168,72),
            Color.fromRGB(224,184,88), Color.fromRGB(168,120,40), Color.fromRGB(240,200,104), Color.fromRGB(208,160,64)
    };
    private RaylerVisuals() { }

    static void cast(Location origin, Vector direction, Vector right, Vector up, int tick, double head) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        if (tick <= 3) {
            for (int i = 0; i < 22; i++)
                dust(point(origin, direction, right, up, 2.6 + random.nextDouble(-.8, .8),
                        random.nextDouble(-2, 2), random.nextDouble(-1.8, 1.8)),
                        CAST[random.nextInt(CAST.length)], (float) random.nextDouble(3.2, 4), 0);
            double angle = random.nextDouble(10);
            for (int i = 0; i < 40; i++) {
                angle += 9;
                double radians = Math.toRadians(angle);
                dust(point(origin, direction, right, up, 2.6, Math.cos(radians) * 2.7, Math.sin(radians) * 2.7),
                        Color.fromRGB(164, 144, 60), 1.5f, .04);
            }
        }
        if (tick >= 2 && tick <= 9) {
            double spread = 1.2 + tick * .6;
            for (int i = 0; i < 14; i++)
                dust(point(origin, direction, right, up, 2.6 + tick * .35, random.nextDouble(-spread, spread),
                        random.nextDouble(-.5, .5)), CAST[random.nextInt(CAST.length)], (float) (4 - tick * .3), 0);
        }
        if (tick <= 14) for (int strand = 1; strand <= 7; strand++) {
            var arc = RaylerGeometry.castArc(tick, strand);
            Location at = point(origin, direction, right, up, arc.forward(), arc.horizontal(), arc.vertical());
            dust(at, Color.fromRGB(172, 150, 58), 1.3f, .06, 2);
            dust(at.clone().add(direction.clone().multiply(-.35)), Color.fromRGB(128, 108, 40), 1.1f, .06);
        }
        if (tick <= 24 && head > 3) for (int i = 0; i < 5; i++)
            dust(point(origin, direction, right, up, random.nextDouble(3, head), 0, random.nextDouble(-.6, .3)),
                    CAST[random.nextInt(CAST.length)], (float) random.nextDouble(1.6, 2.6), .25);
    }

    static void front(Location head) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int i = 0; i < 18; i++) {
            Location at = head.clone().add(random.nextDouble(-1.3, 1.3), random.nextDouble(-1.3, 1.3), random.nextDouble(-1.3, 1.3));
            dust(at, GOLD[random.nextInt(GOLD.length)], (float) random.nextDouble(1.3, 1.9), 0);
        }
        if (loaded(head)) head.getWorld().spawnParticle(Particle.END_ROD, head, 1, .6, .6, .6, .02, null, true);
    }

    static void segment(Location origin, Vector direction, Vector right, Vector up, double previous, double head) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (double x = Math.max(.8, previous); x < head; x += .15) {
            for (int i = 0; i < 2; i++) {
                Location at = point(origin, direction, right, up, x + random.nextDouble(.15),
                        random.nextDouble(-.3, .3), random.nextDouble(-.3, .3));
                dust(at, CORE[random.nextInt(CORE.length)], 1.4f, 0);
            }
        }
        for (double x = Math.max(1.2, previous); x < head; x += .45) {
            for (int strand = 1; strand <= 2; strand++) {
                RaylerGeometry.Point p = RaylerGeometry.helix(x, strand);
                Location at = point(origin, direction, right, up, x, p.x(), p.y());
                Color color = HELIX[random.nextInt(HELIX.length)];
                dust(at, color, 1.8f, .05);
                dust(at.clone().add(.12, .12, 0), color, 1.4f, .03);
            }
            if (random.nextDouble() < .6)
                dust(point(origin, direction, right, up, x, random.nextDouble(-3.2, 3.2), random.nextDouble(-2.5, 3.2)),
                        HELIX[random.nextInt(HELIX.length)], (float) random.nextDouble(.8, 1.3), 0);
            if (random.nextDouble() < .2)
                dust(point(origin, direction, right, up, x, random.nextDouble(-3, 3), random.nextDouble(-2, 3)),
                        Color.WHITE, .7f, 0);
        }
        int k = RaylerGeometry.firstRing(previous);
        for (double x = 6 + k * 5; x < head; x += 5, k++) {
            Color color = CORE[k % 8];
            for (int layer = 1; layer <= 3; layer++) {
                for (int edge = 0; edge < 6; edge++) {
                    for (int step = 0; step < 6; step++) {
                        RaylerGeometry.Point p = RaylerGeometry.ring(layer, edge, step);
                        dust(point(origin, direction, right, up, x, p.x(), p.y()), color, 1.8f, .06);
                    }
                }
            }
        }
    }

    static void ending(Location center, Vector direction) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int i = 0; i < RaylerAftermathGeometry.GOLD_POINTS; i++) {
            var p = RaylerAftermathGeometry.burst(random.nextDouble(-1, 1), random.nextDouble(-1, 1),
                    random.nextDouble(-1, 1), random.nextDouble());
            if (p != null) dust(center.clone().add(p.x(), p.y(), p.z()), GOLD[random.nextInt(GOLD.length)],
                    (float) random.nextDouble(1.3, 2), 0);
        }
        for (int i = 0; i < 12; i++) {
            int gray = random.nextInt(195, 231);
            dust(center.clone().add(random.nextDouble(-2.4, 2.4), random.nextDouble(-2.6, 1.8),
                    random.nextDouble(-2.4, 2.4)), Color.fromRGB(gray, gray, gray + 8),
                    (float) random.nextDouble(2.2, 3), .15);
        }
        for (int i = 0; i < 25; i++)
            dust(center.clone().add(random.nextDouble(-3, 3), random.nextDouble(-3, 3), random.nextDouble(-3, 3)),
                    Color.WHITE, .7f, 0);
        if (loaded(center)) center.getWorld().spawnParticle(Particle.END_ROD, center, 8, 1.8, 1.8, 1.8, .01, null, true);
        for (int ray = 0; ray < 8; ray++) {
            Vector outward = new Vector(random.nextDouble(-1, 1), random.nextDouble(.4, 1.6), random.nextDouble(-1, 1))
                    .add(direction.clone().multiply(.6));
            if (outward.lengthSquared() < 1e-12) continue;
            outward.normalize();
            for (int step = 1; step <= 9; step++) {
                Location at = center.clone().add(outward.clone().multiply(3 + step * .6));
                Color color = step % 3 == 0 ? Color.fromRGB(220, 220, 228) : GOLD[random.nextInt(GOLD.length)];
                dust(at, color, 1.6f, .05);
            }
            Location tip = center.clone().add(outward.clone().multiply(8.6));
            if (random.nextDouble() < .5 && loaded(tip))
                tip.getWorld().spawnParticle(Particle.END_ROD, tip, 1, 0, 0, 0, 0, null, true);
        }
        int[] castPalette = {0, 1, 2, 3, 5};
        for (int i = 0; i < 14; i++)
            dust(center.clone().add(random.nextDouble(-3, 3), random.nextDouble(-2.5, 2), random.nextDouble(-3, 3)),
                    CAST[castPalette[random.nextInt(castPalette.length)]], (float) random.nextDouble(2.4, 3.4), 0);
        Location wake = center.clone().add(direction.clone().multiply(5.5));
        for (int i = 0; i < 14; i++) {
            int gray = random.nextInt(200, 236);
            dust(wake, Color.fromRGB(gray, gray, gray + 6), (float) random.nextDouble(1.6, 2.4), .45);
        }
    }

    private static boolean loaded(Location at) {
        return at.getWorld() != null && at.getWorld().isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4);
    }

    private static Location point(Location origin, Vector direction, Vector right, Vector up,
                                  double forward, double horizontal, double vertical) {
        return origin.clone().add(direction.clone().multiply(forward))
                .add(right.clone().multiply(horizontal)).add(up.clone().multiply(vertical));
    }

    private static void dust(Location at, Color color, float size, double spread) {
        dust(at, color, size, spread, 1);
    }

    private static void dust(Location at, Color color, float size, double spread, int count) {
        if (loaded(at)) at.getWorld().spawnParticle(Particle.DUST, at, count, spread, spread, spread, 0,
                new Particle.DustOptions(color, size), true);
    }
}
