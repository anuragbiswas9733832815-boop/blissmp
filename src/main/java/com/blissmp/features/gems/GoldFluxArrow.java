package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import com.blissmp.features.gems.flux.FluxArrowCharges;
import org.bukkit.Bukkit;
import org.bukkit.entity.Arrow;
import org.bukkit.event.entity.EntityShootBowEvent;

import java.util.UUID;
import java.util.function.BooleanSupplier;

/** Delay Gold's charge until the original bow event has settled. */
final class GoldFluxArrow {
    private GoldFluxArrow() { }

    static boolean mayCharge(boolean enabled, boolean cancelled, boolean sameProjectile,
                             boolean valid, boolean dead, boolean embedded, boolean sameWorld) {
        return enabled && !cancelled && sameProjectile && valid && !dead && !embedded && sameWorld;
    }

    static void schedule(BlissMP plugin, BooleanSupplier enabled, EntityShootBowEvent event, Arrow arrow) {
        try {
            UUID world = arrow.getWorld().getUID();
            Bukkit.getScheduler().runTask(plugin, () -> {
                try {
                    if (mayCharge(enabled.getAsBoolean(), event.isCancelled(), event.getProjectile() == arrow,
                            arrow.isValid(), arrow.isDead(), arrow.isInBlock(), world.equals(arrow.getWorld().getUID()))) {
                        FluxArrowCharges.mark(arrow.getUniqueId());
                    }
                } catch (RuntimeException ex) {
                    plugin.getLogger().warning("Gold Flux arrow charge failed: " + ex);
                }
            });
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("Gold Flux arrow charge could not be scheduled: " + ex);
        }
    }
}
