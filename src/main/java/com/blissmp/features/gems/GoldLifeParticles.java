package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.event.entity.EntityDamageByEntityEvent;

import java.util.UUID;
import java.util.function.BooleanSupplier;

/** Ordinary Gold Life hit particles after damage cancellation has settled. */
final class GoldLifeParticles {
    private static final Particle.DustOptions DUST = new Particle.DustOptions(Color.fromRGB(254, 4, 180), 1);
    private GoldLifeParticles() { }

    static boolean eligible(boolean enabled, boolean cancelled, boolean valid, boolean dead,
                            boolean sameWorld, boolean loaded) {
        return enabled && !cancelled && valid && !dead && sameWorld && loaded;
    }

    static void schedule(BlissMP plugin, BooleanSupplier enabled, EntityDamageByEntityEvent event, Entity target) {
        try {
            Location above = target.getLocation().clone().add(0, 1, 0);
            World world = above.getWorld();
            if (world == null) return;
            UUID worldId = world.getUID();
            Bukkit.getScheduler().runTask(plugin, () -> {
                try {
                    boolean sameWorld = worldId.equals(target.getWorld().getUID());
                    boolean loaded = world.isChunkLoaded(above.getBlockX() >> 4, above.getBlockZ() >> 4);
                    if (eligible(enabled.getAsBoolean(), event.isCancelled(), target.isValid(), target.isDead(),
                            sameWorld, loaded)) {
                        world.spawnParticle(Particle.DUST, above, 10, .3, .4, .3, 0, DUST, true);
                    }
                } catch (RuntimeException ex) {
                    plugin.getLogger().warning("Gold Life hit particles failed: " + ex);
                }
            });
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("Gold Life hit particles could not be scheduled: " + ex);
        }
    }
}
