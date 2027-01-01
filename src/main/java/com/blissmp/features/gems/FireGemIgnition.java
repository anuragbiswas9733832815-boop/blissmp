package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.event.Cancellable;

import java.util.UUID;
import java.util.function.BooleanSupplier;

/** Applies the Fire gem proc after cancellation has settled, without reviving stale entities. */
final class FireGemIgnition {
    private FireGemIgnition() { }

    static boolean mayIgnite(boolean enabled, boolean cancelled, boolean valid, boolean dead, boolean sameWorld) {
        return enabled && !cancelled && valid && !dead && sameWorld;
    }

    static void schedule(BlissMP plugin, BooleanSupplier enabled, Cancellable event, Entity target) {
        try {
            UUID world = target.getWorld().getUID();
            Bukkit.getScheduler().runTask(plugin, () -> {
                try {
                    if (mayIgnite(enabled.getAsBoolean(), event.isCancelled(), target.isValid(), target.isDead(),
                            world.equals(target.getWorld().getUID()))) target.setFireTicks(160);
                } catch (RuntimeException ex) {
                    plugin.getLogger().warning("Fire gem ignition failed: " + ex.getMessage());
                }
            });
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("Fire gem ignition could not be scheduled: " + ex.getMessage());
        }
    }
}
