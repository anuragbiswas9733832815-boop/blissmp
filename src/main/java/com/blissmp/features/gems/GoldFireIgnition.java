package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.event.entity.EntityDamageByEntityEvent;

import java.util.UUID;
import java.util.function.BooleanSupplier;

/** Defers Gold's melee ignition until other damage listeners have run. */
final class GoldFireIgnition {
    private GoldFireIgnition() { }

    static boolean mayIgnite(boolean enabled, boolean cancelled, boolean valid, boolean dead, boolean sameWorld) {
        return enabled && !cancelled && valid && !dead && sameWorld;
    }

    static int fireTicks(int existing) { return Math.max(existing, 80); }

    static void schedule(BlissMP plugin, BooleanSupplier enabled, EntityDamageByEntityEvent event, Entity target) {
        try {
            UUID world = target.getWorld().getUID();
            Bukkit.getScheduler().runTask(plugin, () -> {
                try {
                    if (mayIgnite(enabled.getAsBoolean(), event.isCancelled(), target.isValid(), target.isDead(),
                            world.equals(target.getWorld().getUID()))) target.setFireTicks(fireTicks(target.getFireTicks()));
                } catch (RuntimeException ex) {
                    plugin.getLogger().warning("Gold Fire ignition failed: " + ex.getMessage());
                }
            });
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("Gold Fire ignition could not be scheduled: " + ex.getMessage());
        }
    }
}
