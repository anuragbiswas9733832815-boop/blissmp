package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.event.entity.EntityDamageByEntityEvent;

import java.util.UUID;

/** Defers Gold's melee ignition until other damage listeners have run. */
final class GoldFireIgnition {
    private GoldFireIgnition() { }

    static boolean mayIgnite(boolean cancelled, boolean valid, boolean dead, boolean sameWorld) {
        return !cancelled && valid && !dead && sameWorld;
    }

    static void schedule(BlissMP plugin, EntityDamageByEntityEvent event, Entity target) {
        try {
            UUID world = target.getWorld().getUID();
            Bukkit.getScheduler().runTask(plugin, () -> {
                try {
                    if (mayIgnite(event.isCancelled(), target.isValid(), target.isDead(),
                            world.equals(target.getWorld().getUID()))) target.setFireTicks(80);
                } catch (RuntimeException ex) {
                    plugin.getLogger().warning("Gold Fire ignition failed: " + ex.getMessage());
                }
            });
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("Gold Fire ignition could not be scheduled: " + ex.getMessage());
        }
    }
}
