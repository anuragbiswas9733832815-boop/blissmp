package com.blissmp.features.particles;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.managers.Vars;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;


/**
 * Conversion of {@code Particles/domeparticles.sk} — the dust dome/ring
 * particle helpers used by the astra and NemAstra abilities.
 *
 * <p>Public statics mirror the Skript functions so the gem features can call
 * them directly:
 * {@link #domeparticles(Location, double, double)},
 * {@link #sphereparticles(Location, double, int, int, int)} and
 * {@link #dustparticlering2(Location, double, double, double, double, double)}.</p>
 *
 * <p>Faithful quirks: {@code domeparticles} ignores its {@code h}/{@code r}
 * arguments and always draws {@code sphereparticles(origin, 8, 160, 31, 255)};
 * particles are drawn per viewer through {@code player.spawnParticle}
 * (Skript's {@code draw … for player}); only players whose
 * {@code {particlelvl::uuid}} is {@code default/less/none} see anything (unset
 * draws nothing); and the {@code loop-value-2/3} indices are the loop values
 * counted from the outermost loop, i.e. the particle/step/point indices of
 * the {@code loop N times} loops (1-based, as in Skript).</p>
 */
public final class DomeParticlesFeature implements Feature {
    private static long nextWarning;
    private static void warn(RuntimeException ex) {
        long now = System.currentTimeMillis();
        if (now < nextWarning) return;
        nextWarning = now + 10_000;
        BlissMP plugin = BlissMP.getInstance();
        if (plugin != null) plugin.getLogger().warning("Astra dome viewer failed: " + ex);
    }
    private static boolean finite(Location at) {
        return at != null && at.getWorld() != null && Double.isFinite(at.getX())
                && Double.isFinite(at.getY()) && Double.isFinite(at.getZ());
    }

    @Override
    public String name() {
        return "Particles/domeparticles.sk";
    }

    @Override
    public void enable(BlissMP plugin) {
        // helper functions only — called by the gem features
    }

    @Override
    public void disable() {
        // nothing to unregister
    }

    // ------------------------------------------------------------------
    // particle level (per player)
    // ------------------------------------------------------------------

    private record Level(double spacing, double layerStep, double size) {
    }

    private static Level levelOf(Player p) {
        Object v = Vars.get("particlelvl::" + p.getUniqueId());
        if (v == null) {
            return null; // unset → no particles (Skript: spacing stays 0)
        }
        return switch (String.valueOf(v)) {
            case "default" -> new Level(0.3, 1.0, 1.3);
            case "less" -> new Level(0.5, 1.5, 1.0);
            case "none" -> new Level(0.7, 2.0, 1.0);
            default -> null;
        };
    }

    private static Color color(double r, double g, double b) {
        int ri = (int) Math.max(0, Math.min(255, Math.round(r)));
        int gi = (int) Math.max(0, Math.min(255, Math.round(g)));
        int bi = (int) Math.max(0, Math.min(255, Math.round(b)));
        return Color.fromRGB(ri, gi, bi);
    }

    private static void drawDust(Player viewer, Location at, Color c, double size) {
        viewer.spawnParticle(Particle.DUST, at, 1,
                new Particle.DustOptions(c, (float) size));
    }

    /** Skript: {@code spherical vector with radius, yaw, pitch} (pitch 0 here). */
    private static Location spherical(Location center, double radius, double yawDeg) {
        double yaw = Math.toRadians(yawDeg);
        // Full rings are orientation-independent; Skript's yaw convention is
        // mirrored here (x = -r·sin, z = r·cos).
        return center.clone().add(-radius * Math.sin(yaw), 0, radius * Math.cos(yaw));
    }

    // ------------------------------------------------------------------
    // domeparticles(origin, h, r) — h and r are ignored in the source
    // ------------------------------------------------------------------

    public static void domeparticles(Location origin, double h, double r) {
        sphereparticles(origin, 8, 160, 31, 255);
    }

    // ------------------------------------------------------------------
    // sphereparticles(origin, radius, r, g, b)
    // ------------------------------------------------------------------

    public static void sphereparticles(Location origin, double radius,
                                       int r, int g, int b) {
        if (!finite(origin) || !DomeGeometry.validRadius(radius)) return;
        double view = radius + 48;
        Color c = color(r, g, b);
        for (Player p : origin.getWorld().getPlayers()) {
            try {
                if (!p.isOnline() || !p.getWorld().equals(origin.getWorld())
                        || p.getLocation().distanceSquared(origin) > view * view) continue;
                Level level = levelOf(p);
                if (level == null) continue;
                int layers = DomeGeometry.layers(radius, level.layerStep());
                for (int layer = 0; layer <= layers; layer++) {
                    double y = DomeGeometry.layerY(radius, layers, layer);
                    double ring = DomeGeometry.ringRadius(radius, y);
                    Location center = origin.clone().add(0, y, 0);
                    if (ring < 0.05) {
                        drawDust(p, center, c, level.size());
                    } else {
                        int points = DomeGeometry.points(ring, level.spacing());
                        for (int point = 1; point <= points; point++) {
                            double angle = point * 360.0 / points;
                            drawDust(p, spherical(center, ring, angle), c, level.size());
                        }
                    }
                }
            } catch (RuntimeException ex) { warn(ex); }
        }
    }

    // ------------------------------------------------------------------
    // dustparticlering2(pl, r, g, b, h, radius)
    // ------------------------------------------------------------------

    public static void dustparticlering2(Location pl, double r, double g, double b,
                                         double h, double radius) {
        if (!finite(pl) || !DomeGeometry.validRadius(radius) || !Double.isFinite(h)
                || Math.abs(h) > 256 || !Double.isFinite(r) || !Double.isFinite(g) || !Double.isFinite(b)) return;
        double viewSq = (radius + 48) * (radius + 48);
        Color c = color(r, g, b);
        for (Player p : pl.getWorld().getPlayers()) {
            try {
                if (!p.isOnline() || !p.getWorld().equals(pl.getWorld())
                        || p.getLocation().distanceSquared(pl) > viewSq) continue;
                Level level = levelOf(p);
                if (level == null) continue;
                int points = (int) Math.floor((2 * Math.PI * radius) / level.spacing());
                Location center = pl.clone().add(0, h, 0);
                for (int i = 1; i <= points; i++)
                    drawDust(p, spherical(center, radius, i * 360.0 / points), c, level.size());
            } catch (RuntimeException ex) { warn(ex); }
        }
    }

}
