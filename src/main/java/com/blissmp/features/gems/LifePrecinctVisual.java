package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashSet;
import java.util.Set;

/** Bounded, cosmetic-only Life Precinct casts. Accessed on the server thread. */
final class LifePrecinctVisual {
    static final int MAX_CASTS = 32;
    private final BlissMP plugin;
    private final Set<BukkitTask> casts = new HashSet<>();

    LifePrecinctVisual(BlissMP plugin) { this.plugin = plugin; }

    void start(Player caster, Player target) {
        if (casts.size() >= MAX_CASTS) return;
        var world = target.getWorld();
        BukkitRunnable cast = new BukkitRunnable() {
            int frame = 1;
            Location finalCenter;
            @Override public void run() {
                try {
                    if (!caster.isOnline() || caster.isDead() || !caster.isValid()
                            || !target.isOnline() || target.isDead() || !target.isValid()
                            || !caster.getWorld().equals(world) || !target.getWorld().equals(world)) {
                        stop(this);
                        return;
                    }
                    if (LifePrecinctTimeline.expanding(frame)) {
                        LifeGemFeature.lifeCircleReal(LifePrecinctTimeline.radius(frame), target);
                    } else if (LifePrecinctTimeline.finalRing(frame)) {
                        if (finalCenter == null) finalCenter = target.getLocation().clone();
                        LifeGemFeature.lifeCircleRealLast(3, finalCenter);
                    }
                    frame++;
                    if (frame > LifePrecinctTimeline.EXPANDING_FRAMES + LifePrecinctTimeline.FINAL_FRAMES) stop(this);
                } catch (RuntimeException ex) {
                    stop(this);
                    plugin.getLogger().warning("Life Precinct visual stopped: " + ex);
                }
            }
        };
        try { casts.add(cast.runTaskTimer(plugin, 1L, 1L)); }
        catch (RuntimeException ex) { plugin.getLogger().warning("Life Precinct visual could not start: " + ex); }
    }

    private void stop(BukkitRunnable cast) {
        casts.removeIf(task -> task.getTaskId() == cast.getTaskId());
        cast.cancel();
    }

    void disable() {
        for (BukkitTask task : casts) task.cancel();
        casts.clear();
    }
}
