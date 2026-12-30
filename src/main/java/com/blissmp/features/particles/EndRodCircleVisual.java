package com.blissmp.features.particles;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;

/** Per-viewer particle rendering; caller owns scheduling and session limits. */
final class EndRodCircleVisual {
    private static final double R = EndRodCircleGeometry.RADIUS;
    private static final double H = EndRodCircleGeometry.HEIGHT;
    private static final double SIZE = 2.4;
    private EndRodCircleVisual() { }

    static void draw(Location base, int tick) {
        List<Player> viewers = base.getWorld().getPlayers().stream()
                .filter(p -> p.getLocation().distanceSquared(base) <= 120 * 120).toList();
        if (viewers.isEmpty()) return;
        if (EndRodCircleGeometry.outlineTick(tick)) {
            outline(viewers, base.clone().add(0, .1, 0));
            outline(viewers, base.clone().add(0, H, 0));
        }
        for (int strand = 1; strand <= 2; strand++) {
            double y = EndRodCircleGeometry.strandHeight(strand);
            double up = y > H / 2 ? H : H / 2;
            double down = y > H / 2 ? H / 2 : .1;
            double upSpread = (up - y) * .85, downSpread = (y - down) * .85;
            for (int side = 0; side < 6; side++) {
                Location point = ringPoint(base, R, EndRodCircleGeometry.yaw(tick, strand, side), y);
                directed(viewers, point, Particle.END_ROD, 0, 1, 0, upSpread * .09);
                directed(viewers, point, Particle.END_ROD, 0, -1, 0, downSpread * .09);
                if (EndRodCircleGeometry.trailTick(tick)) {
                    double top = y + upSpread * EndRodCircleGeometry.OPENED;
                    double bottom = y - downSpread * EndRodCircleGeometry.OPENED;
                    double yaw = EndRodCircleGeometry.yaw(tick - 15, strand, side);
                    directed(viewers, ringPoint(base, R, yaw, top), Particle.END_ROD, 0, 1, 0, (up - top) * .09);
                    directed(viewers, ringPoint(base, R, yaw, bottom), Particle.END_ROD, 0, -1, 0, (bottom - down) * .09);
                }
            }
        }
        var random = ThreadLocalRandom.current();
        if (random.nextDouble() < .5) {
            boolean roof = random.nextBoolean();
            double yaw = random.nextDouble(360), pitch = roof ? random.nextDouble(-30, 0) : random.nextDouble(0, 30);
            direction(viewers, ringPoint(base, R, yaw, roof ? H : .1), Particle.FIREWORK,
                    yaw, pitch, random.nextDouble(.1, .2));
        }
        Location chest = base.clone().add(0, 1, 0);
        for (int i = 0; i < 2; i++) if (random.nextDouble() < .6)
            direction(viewers, chest, Particle.FIREWORK, random.nextDouble(360), random.nextDouble(-30, 60), random.nextDouble(.08, .15));
        if (random.nextDouble() < .4)
            direction(viewers, chest, Particle.GLOW, random.nextDouble(360), random.nextDouble(-30, 60), random.nextDouble(.2, .4));
    }

    private static void outline(List<Player> viewers, Location center) {
        ring(viewers, center, R);
        ring(viewers, center, SIZE);
        line(viewers, center, -.71, -.7, -.71, .7);
        line(viewers, center, .71, -.7, .71, .7);
        line(viewers, center, -.71, -.7, .71, .7);
        line(viewers, center, -.71, .7, .71, -.7);
    }
    private static void ring(List<Player> viewers, Location center, double radius) {
        int n = EndRodCircleGeometry.ringPoints(radius);
        for (int i = 1; i <= n; i++) still(viewers, ringPoint(center, radius, 360.0 * i / n, 0));
    }
    private static void line(List<Player> viewers, Location c, double ax, double az, double bx, double bz) {
        ax *= SIZE; az *= SIZE; bx *= SIZE; bz *= SIZE;
        int n = EndRodCircleGeometry.lineSegments(ax, az, bx, bz);
        for (int i = 0; i <= n; i++) {
            double f = (double) i / n;
            still(viewers, c.clone().add(ax + (bx - ax) * f, 0, az + (bz - az) * f));
        }
    }
    private static Location ringPoint(Location c, double radius, double yaw, double y) {
        double a = Math.toRadians(yaw);
        return c.clone().add(-radius * Math.sin(a), y, radius * Math.cos(a));
    }
    private static void still(List<Player> viewers, Location at) {
        for (Player p : viewers) p.spawnParticle(Particle.END_ROD, at, 1, 0, 0, 0, 0, null, true);
    }
    private static void directed(List<Player> viewers, Location at, Particle particle,
                                 double x, double y, double z, double speed) {
        for (Player p : viewers) p.spawnParticle(particle, at, 0, x, y, z, speed, null, true);
    }
    private static void direction(List<Player> viewers, Location at, Particle particle,
                                  double yaw, double pitch, double speed) {
        double a = Math.toRadians(yaw), b = Math.toRadians(pitch);
        directed(viewers, at, particle, -Math.sin(a) * Math.cos(b), -Math.sin(b),
                Math.cos(a) * Math.cos(b), speed);
    }
}
