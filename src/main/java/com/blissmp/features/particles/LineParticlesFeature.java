package com.blissmp.features.particles;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.managers.Vars;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;

/**
 * Conversion of {@code Particles/line_particles.sk} — the beam/trail line
 * effects ({@code puffLine}, {@code WealthLine}, {@code LifeLine},
 * {@code fluxLine}, {@code strengthline}), the {@code particlering} helper
 * and the death/join cleanup of the per-entity {@code -…Line} temp flags.
 *
 * <p>Each line is drawn for every online viewer according to their
 * {@code {particlelvl::uuid}} (default also draws smoke; spacing steps are
 * 0.1/0.2/0.4. Unlike the script, the point count uses the selected step
 * to avoid overshooting, and each pass is bounded. Lines repeat every 3 ticks
 * — {@code puffLine} 20 times, {@code fluxLine} 10 — with the per-viewer
 * sequence kept sequential like the nested Skript loops.
 * {@code particlering} is a no-op: it computes its circumference from the
 * never-set {@code {_s}}, which yields zero particles under Skript's
 * unset-arithmetic rule.</p>
 *
 * <p>Public statics are the API for the gem features
 * ({@code puffLine(attacker, victim)} etc.).</p>
 */
public final class LineParticlesFeature implements Feature {

    private static final String[] LINE_KEYS = {
            "puffline", "wealthLine", "lifeLine", "fluxLine", "strengthLine"};

    private static final java.util.Set<BukkitTask> ACTIVE_TASKS =
            java.util.concurrent.ConcurrentHashMap.newKeySet();

    private Listener listener;

    @Override
    public String name() {
        return "Particles/line_particles.sk";
    }

    @Override
    public void enable(BlissMP plugin) {
        LineParticlesFeature.plugin = plugin;
        listener = new LineListener();
        plugin.getServer().getPluginManager().registerEvents(listener, plugin);
    }

    @Override
    public void disable() {
        for (BukkitTask t : ACTIVE_TASKS) {
            if (!t.isCancelled()) {
                t.cancel();
            }
        }
        ACTIVE_TASKS.clear();
        plugin = null;
        if (listener != null) {
            HandlerList.unregisterAll(listener);
            listener = null;
        }
    }

    // ------------------------------------------------------------------
    // level + drawing
    // ------------------------------------------------------------------

    private enum Level {
        DEFAULT(0.1, true), LESS(0.2, false), NONE(0.4, false);

        final double step;
        final boolean smoke;

        Level(double step, boolean smoke) {
            this.step = step;
            this.smoke = smoke;
        }
    }

    private static Level levelOf(Player viewer) {
        Object v = Vars.get("particlelvl::" + viewer.getUniqueId());
        if (v == null) {
            return null;
        }
        return switch (String.valueOf(v)) {
            case "default" -> Level.DEFAULT;
            case "less" -> Level.LESS;
            case "none" -> Level.NONE;
            default -> null;
        };
    }

    /**
     * The shared body of the five line functions.
     *
     * @param reps      outer repeat count (20, or 10 for flux)
     * @param dustColor rgb line colour
     * @param dustSize  default-level dust size (1.2 for puff,1 otherwise)
     */
    private static void runLine(Plugin plugin, Player p, Entity e, int reps,
                                Color dustColor, float dustSize) {
        if (plugin == null || p == null || e == null || !LineParticleRules.canStart(ACTIVE_TASKS.size())) return;
        try {
            List<Player> viewers = new ArrayList<>(p.getServer().getOnlinePlayers());
            BukkitTask[] task = new BukkitTask[1];
            final int[] viewerIndex = {0};
            final int[] rep = {0};
            task[0] = p.getServer().getScheduler().runTaskTimer(plugin, () -> {
                try {
                    if (!p.isOnline() || p.isDead() || !p.isValid() || !e.isValid() || e.isDead()
                            || !p.getWorld().equals(e.getWorld())) {
                        cancelTask(task[0]);
                        return;
                    }
                    while (viewerIndex[0] < viewers.size()) {
                        Player viewer = viewers.get(viewerIndex[0]);
                        try {
                            Level level = viewer.isOnline() ? levelOf(viewer) : null;
                            if (level == null) {
                                rep[0] = 0;
                                viewerIndex[0]++;
                                continue;
                            }
                            drawOnce(viewer, p, e, level, dustColor, dustSize);
                            rep[0]++;
                            if (rep[0] >= reps) {
                                rep[0] = 0;
                                viewerIndex[0]++;
                            }
                            return;
                        } catch (RuntimeException ex) {
                            plugin.getLogger().warning("Gem line viewer failed: " + ex);
                            rep[0] = 0;
                            viewerIndex[0]++;
                        }
                    }
                    cancelTask(task[0]);
                } catch (RuntimeException ex) {
                    cancelTask(task[0]);
                    plugin.getLogger().warning("Gem line visual stopped: " + ex);
                }
            }, 0L, 3L);
            ACTIVE_TASKS.add(task[0]);
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("Gem line visual could not start: " + ex);
        }
    }

    private static void cancelTask(BukkitTask t) {
        if (t != null) {
            try { t.cancel(); }
            finally { ACTIVE_TASKS.remove(t); }
        }
    }

    /** One bounded pass of the source's inner particle loop. */
    private static void drawOnce(Player viewer, Player p, Entity e, Level level,
                                 Color color, float size) {
        Location head = p.getEyeLocation();          // {_p}'s head
        Location target = e.getLocation();
        if (!com.blissmp.utils.Bliss.sameWorld(head, target)
                || !viewer.getWorld().equals(head.getWorld())) {
            return;
        }
        Location eHead = e instanceof org.bukkit.entity.LivingEntity living
                ? living.getEyeLocation()
                : e.getLocation().add(0, e.getHeight(), 0);
        Vector v = com.blissmp.utils.Bliss.safeNormalize(
                eHead.toVector().subtract(head.toVector())).multiply(level.step);
        if (v.lengthSquared() <= 1.0e-12) {
            return;
        }
        Location loc = head.clone().subtract(0, 0.7, 0); // 0.7 m under the head
        double distance = loc.distance(target);
        int points = LineParticleRules.points(distance, level.step);
        Particle.DustOptions dust = new Particle.DustOptions(color, LineParticleRules.dustSize(level == Level.DEFAULT, size));
        for (int i = 0; i < points; i++) {
            if (loc.getWorld().isChunkLoaded(loc.getBlockX() >> 4, loc.getBlockZ() >> 4)) {
                viewer.spawnParticle(Particle.DUST, loc, 1, 0, 0, 0, 0, dust, true);
                if (level.smoke) {
                    viewer.spawnParticle(Particle.SMOKE, loc, 1, 0, 0, 0, 0, null, true);
                }
            }
            loc.add(v); // {_loc} ~ {_v}
        }
    }

    // ------------------------------------------------------------------
    // the five public line effects
    // ------------------------------------------------------------------

    public static void puffLine(Player p, Entity e) {
        runLine(plugin, p, e, 20, Color.fromRGB(239, 239, 239), 1.2f);
    }

    public static void wealthLine(Player p, Entity e) {
        runLine(plugin, p, e, 20, Color.fromRGB(0, 166, 44), 1f);
    }

    public static void lifeLine(Player p, Entity e) {
        runLine(plugin, p, e, 20, Color.fromRGB(254, 4, 180), 1f);
    }

    public static void fluxLine(Player p, Entity e) {
        runLine(plugin, p, e, 10, Color.fromRGB(94, 215, 255), 1f);
    }

    public static void strengthLine(Player p, Entity e) {
        runLine(plugin, p, e, 20, Color.fromRGB(241, 3, 3), 1f);
    }

    /**
     * Skript {@code particlering(pl, h, radius, particletype)} — draws
     * nothing: its circumference uses the never-assigned {@code {_s}}
     * (unset arithmetic →0 → zero particles), exactly as the script runs.
     */
    public static void particlering(Location pl, double h, double radius,
                                    Particle type) {
        // intentionally empty (faithful no-op)
    }

    // ------------------------------------------------------------------
    // cleanup on death / join
    // ------------------------------------------------------------------

    private static void clearLines(java.util.UUID uuid) {
        for (String key : LINE_KEYS) {
            Vars.deleteTemp("-" + key + "::" + uuid);
        }
    }

    private final class LineListener implements Listener {

        @EventHandler
        public void onDeath(PlayerDeathEvent event) {
            clearLines(event.getEntity().getUniqueId());
        }

        @EventHandler
        public void onJoin(PlayerJoinEvent event) {
            clearLines(event.getPlayer().getUniqueId());
        }
    }

    /** Set by {@link #enable} so the static effects can schedule tasks. */
    private static Plugin plugin;
}
