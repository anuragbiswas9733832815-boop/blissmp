package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import org.bukkit.Bukkit;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.event.entity.EntityShootBowEvent;

import java.util.UUID;
import java.util.function.BooleanSupplier;

/** Defer Gold Fire arrow ignition until the bow event's cancellation has settled. */
final class GoldFireArrow {
    private final GoldArrowPending pending = new GoldArrowPending();

    static boolean mayIgnite(boolean enabled, boolean cancelled, boolean sameProjectile,
                             boolean valid, boolean dead, boolean inBlock, boolean sameWorld) {
        return enabled && !cancelled && sameProjectile && valid && !dead && !inBlock && sameWorld;
    }

    void schedule(BlissMP plugin, BooleanSupplier enabled, EntityShootBowEvent event, AbstractArrow arrow) {
        UUID id = arrow.getUniqueId();
        Object token = pending.begin(id);
        if (token == null) return;
        try {
            UUID world = arrow.getWorld().getUID();
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (!pending.finish(id, token)) return;
                try {
                    if (mayIgnite(enabled.getAsBoolean(), event.isCancelled(), event.getProjectile() == arrow,
                            arrow.isValid(), arrow.isDead(), arrow.isInBlock(), world.equals(arrow.getWorld().getUID()))) {
                        arrow.setFireTicks(Math.max(arrow.getFireTicks(), 80));
                    }
                } catch (RuntimeException ex) {
                    plugin.getLogger().warning("Gold Fire arrow ignition failed: " + ex);
                }
            });
        } catch (RuntimeException ex) {
            pending.finish(id, token);
            plugin.getLogger().warning("Gold Fire arrow ignition could not be scheduled: " + ex);
        }
    }

    void impact(UUID arrow) { pending.discard(arrow); }
    void clear() { pending.clear(); }
}
