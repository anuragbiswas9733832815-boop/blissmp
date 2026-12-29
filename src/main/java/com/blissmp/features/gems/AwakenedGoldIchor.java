package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.event.world.EntitiesUnloadEvent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/** Suspends nearby hostile pearls and wind charges, with gravity recovery on unload/restart. */
final class AwakenedGoldIchor implements Listener {
    private static final int MAX_TRACKED = 256;
    private final BlissMP plugin;
    private final NamespacedKey previousGravity;
    private final Map<UUID, Held> held = new HashMap<>();
    private BukkitTask task;
    private record Held(Projectile projectile, UUID owner) { }

    AwakenedGoldIchor(BlissMP plugin) {
        this.plugin = plugin;
        previousGravity = new NamespacedKey(plugin, "awakened_gold_ichor_gravity");
    }

    void enable() {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        // A restart can leave persisted no-gravity projectiles in already-loaded chunks.
        for (World world : Bukkit.getWorlds()) for (Entity entity : world.getEntities()) restore(entity);
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 2L, 2L);
    }

    private void tick() {
        for (Iterator<Held> iterator = held.values().iterator(); iterator.hasNext();) {
            Held entry = iterator.next();
            Projectile projectile = entry.projectile();
            Player owner = Bukkit.getPlayer(entry.owner());
            boolean sameWorld = owner != null && projectile.getWorld().equals(owner.getWorld());
            double distance = sameWorld ? projectile.getLocation().distanceSquared(owner.getLocation()) : Double.NaN;
            if (!projectile.isValid() || !AwakenedGoldRules.ichorKeep(owner != null && owner.isOnline()
                    && AwakenedGoldPassive.carries(owner), sameWorld, distance)) {
                restore(projectile);
                iterator.remove();
            }
        }
        for (Player owner : Bukkit.getOnlinePlayers()) {
            if (held.size() >= MAX_TRACKED) break;
            if (!AwakenedGoldPassive.carries(owner)) continue;
            for (Entity entity : owner.getNearbyEntities(4, 4, 4)) {
                if (held.size() >= MAX_TRACKED) break;
                if (!(entity instanceof Projectile projectile) || held.containsKey(projectile.getUniqueId())) continue;
                double distance = projectile.getLocation().distanceSquared(owner.getLocation());
                if (!AwakenedGoldRules.ichorAcquire(projectile.getType().name(), owner.equals(projectile.getShooter()), distance)) continue;
                PersistentDataContainer data = projectile.getPersistentDataContainer();
                data.set(previousGravity, PersistentDataType.BYTE, (byte) (projectile.hasGravity() ? 1 : 0));
                projectile.setGravity(false);
                projectile.setVelocity(projectile.getVelocity().multiply(.08));
                held.put(projectile.getUniqueId(), new Held(projectile, owner.getUniqueId()));
                Location location = projectile.getLocation();
                location.getWorld().playSound(location, "block.amethyst_block.resonate", .6f, 2f);
                location.getWorld().spawnParticle(Particle.DUST, location, 2, .15, .15, .15, 0,
                        new Particle.DustOptions(Color.fromRGB(255, 215, 120), .8f));
            }
        }
    }

    private void restore(Entity entity) {
        PersistentDataContainer data = entity.getPersistentDataContainer();
        Byte gravity = data.get(previousGravity, PersistentDataType.BYTE);
        if (gravity == null) return;
        entity.setGravity(gravity != 0);
        data.remove(previousGravity);
    }

    @EventHandler public void onEntitiesUnload(EntitiesUnloadEvent event) {
        for (Entity entity : event.getEntities()) {
            if (held.remove(entity.getUniqueId()) != null) restore(entity);
        }
    }
    @EventHandler public void onEntitiesLoad(EntitiesLoadEvent event) {
        for (Entity entity : event.getEntities()) restore(entity);
    }
    @EventHandler public void onQuit(PlayerQuitEvent event) {
        UUID owner = event.getPlayer().getUniqueId();
        for (Iterator<Held> iterator = held.values().iterator(); iterator.hasNext();) {
            Held entry = iterator.next();
            if (entry.owner().equals(owner)) { restore(entry.projectile()); iterator.remove(); }
        }
    }
    void disable() {
        if (task != null) task.cancel();
        HandlerList.unregisterAll(this);
        for (Held entry : held.values()) restore(entry.projectile());
        held.clear();
    }
}
