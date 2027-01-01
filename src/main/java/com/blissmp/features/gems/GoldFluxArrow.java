package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import com.blissmp.features.gems.flux.FluxArrowCharges;
import org.bukkit.Bukkit;
import org.bukkit.entity.Arrow;
import org.bukkit.event.entity.EntityShootBowEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/** Delay Gold's charge until the original bow event has settled. */
final class GoldFluxArrow {
    static final int MAX_PENDING = 512;
    private final Pending pending = new Pending();

    static boolean mayCharge(boolean enabled, boolean cancelled, boolean sameProjectile,
                             boolean valid, boolean dead, boolean embedded, boolean sameWorld) {
        return enabled && !cancelled && sameProjectile && valid && !dead && !embedded && sameWorld;
    }

    void schedule(BlissMP plugin, BooleanSupplier enabled, EntityShootBowEvent event, Arrow arrow) {
        UUID id = arrow.getUniqueId();
        Object token = pending.begin(id);
        if (token == null) return;
        try {
            UUID world = arrow.getWorld().getUID();
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (!pending.finish(id, token)) return;
                try {
                    if (mayCharge(enabled.getAsBoolean(), event.isCancelled(), event.getProjectile() == arrow,
                            arrow.isValid(), arrow.isDead(), arrow.isInBlock(), world.equals(arrow.getWorld().getUID()))) {
                        FluxArrowCharges.mark(id);
                    }
                } catch (RuntimeException ex) {
                    plugin.getLogger().warning("Gold Flux arrow charge failed: " + ex);
                }
            });
        } catch (RuntimeException ex) {
            pending.finish(id, token);
            plugin.getLogger().warning("Gold Flux arrow charge could not be scheduled: " + ex);
        }
    }

    void impact(UUID arrow) { pending.discard(arrow); }
    void clear() { pending.clear(); }

    /** One-tick, identity-checked claims; all access is on the server thread. */
    static final class Pending {
        private final Map<UUID, Object> entries = new HashMap<>();
        Object begin(UUID id) {
            if (id == null || entries.size() >= MAX_PENDING || entries.containsKey(id)) return null;
            Object token = new Object();
            entries.put(id, token);
            return token;
        }
        boolean finish(UUID id, Object token) {
            return token != null && entries.remove(id, token);
        }
        void discard(UUID id) { entries.remove(id); }
        void clear() { entries.clear(); }
    }
}
