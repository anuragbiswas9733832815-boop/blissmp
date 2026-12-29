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
    private RaylerVisuals() { }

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
        }
        int k = Math.max(0, (int) Math.ceil((previous - 6) / 5));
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

    private static Location point(Location origin, Vector direction, Vector right, Vector up,
                                  double forward, double horizontal, double vertical) {
        return origin.clone().add(direction.clone().multiply(forward))
                .add(right.clone().multiply(horizontal)).add(up.clone().multiply(vertical));
    }

    private static void dust(Location at, Color color, float size, double spread) {
        at.getWorld().spawnParticle(Particle.DUST, at, 1, spread, spread, spread, 0,
                new Particle.DustOptions(color, size));
    }
}
