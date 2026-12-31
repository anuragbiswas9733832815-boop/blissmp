package com.blissmp.features.gems.speed;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.util.Vector;

/** Bounded updated-Skript Speed Storm projectile trail. */
final class SpeedStormTrail {
    private static final int MAX_SAMPLES = 64;
    private SpeedStormTrail() { }

    static int samples(double distance) {
        if (!Double.isFinite(distance) || distance <= 1e-6) return 0;
        return (int) Math.min(MAX_SAMPLES, Math.floor(distance) + 2);
    }

    static void draw(Location from, Location to) {
        World world = from.getWorld();
        if (world == null || !world.equals(to.getWorld())) return;
        double distance = from.distance(to);
        int samples = samples(distance);
        if (samples == 0) return;
        Vector step = to.toVector().subtract(from.toVector()).multiply(1.0 / samples);
        Location point = from.clone();
        // Both source dust calls use this same palette because dust() ignores its data argument when forced.
        Particle.DustTransition dust = new Particle.DustTransition(Color.fromRGB(237, 230, 230),
                Color.fromRGB(115, 108, 108), 1.5f);
        for (int i = 0; i < samples; i++) {
            if (world.isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4)) {
                world.spawnParticle(Particle.DUST_COLOR_TRANSITION, point, 2, .1, .1, .1, 0, dust, true);
                world.spawnParticle(Particle.WAX_OFF, point, 1, .3, .3, .3, 0, null, true);
            }
            point.add(step);
        }
    }
}
