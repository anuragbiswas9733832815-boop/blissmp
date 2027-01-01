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
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.event.world.EntitiesUnloadEvent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.Iterator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Suspends nearby hostile pearls and wind charges, with gravity recovery on unload/restart. */
final class AwakenedGoldIchor implements Listener {
    private static final int MAX_TRACKED = 256;
    private final BlissMP plugin;
    private final NamespacedKey previousGravity;
    private final Map<UUID, Held> held = new HashMap<>();
    private final Set<UUID> warned = new HashSet<>();
    private final Map<UUID, Long> retryAfter = new LinkedHashMap<>();
    private long cycle;
    private BukkitTask task;
    private record Held(Projectile projectile, UUID owner, boolean recovering) { }

    AwakenedGoldIchor(BlissMP plugin) {
        this.plugin = plugin;
        previousGravity = new NamespacedKey(plugin, "awakened_gold_ichor_gravity");
    }

    void enable() {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        // A restart can leave persisted no-gravity projectiles in already-loaded chunks.
        for (World world : Bukkit.getWorlds()) for (Entity entity : world.getEntities()) recoverOrTrack(entity);
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 2L, 2L);
    }

    private void tick() {
        cycle++;
        retryAfter.entrySet().removeIf(entry -> {
            if (entry.getValue() > cycle) return false;
            warned.remove(entry.getKey());
            return true;
        });
        for (Iterator<Map.Entry<UUID, Held>> iterator = held.entrySet().iterator(); iterator.hasNext();) {
            Map.Entry<UUID, Held> tracked = iterator.next();
            Held entry = tracked.getValue();
            Projectile projectile = entry.projectile();
            try {
                boolean release = entry.recovering()
                        || !AwakenedGoldRules.ichorProjectile(projectile.isValid(), projectile.isDead());
                if (!release) {
                    Player owner = Bukkit.getPlayer(entry.owner());
                    boolean sameWorld = owner != null && projectile.getWorld().equals(owner.getWorld());
                    double distance = sameWorld ? projectile.getLocation().distanceSquared(owner.getLocation()) : Double.NaN;
                    boolean available = owner != null && AwakenedGoldRules.ichorOwner(owner.isOnline(), owner.isValid(),
                            owner.isDead(), AwakenedGoldPassive.carries(owner));
                    release = !AwakenedGoldRules.ichorKeep(available, sameWorld, distance);
                }
                if (release) {
                    if (recover(projectile)) { iterator.remove(); warned.remove(tracked.getKey()); }
                    else tracked.setValue(new Held(projectile, entry.owner(), true));
                }
            } catch (RuntimeException ex) {
                tracked.setValue(new Held(projectile, entry.owner(), true));
                warn(projectile.getUniqueId(), ex);
            }
        }
        for (Player owner : Bukkit.getOnlinePlayers()) {
            if (held.size() >= MAX_TRACKED) break;
            try {
                if (!AwakenedGoldRules.ichorOwner(owner.isOnline(), owner.isValid(), owner.isDead(),
                        AwakenedGoldPassive.carries(owner))) continue;
                for (Entity entity : owner.getNearbyEntities(4, 4, 4)) {
                    if (held.size() >= MAX_TRACKED) break;
                    if (!(entity instanceof Projectile projectile)
                            || !AwakenedGoldRules.ichorProjectile(projectile.isValid(), projectile.isDead())
                            || held.containsKey(projectile.getUniqueId())
                            || retryAfter.containsKey(projectile.getUniqueId())) continue;
                    try { acquire(owner, projectile); }
                    catch (RuntimeException ex) { plugin.getLogger().warning("Ichor projectile check failed: " + ex); }
                }
            } catch (RuntimeException ex) { plugin.getLogger().warning("Ichor player scan failed: " + ex); }
        }
    }

    private void acquire(Player owner, Projectile projectile) {
        double distance = projectile.getLocation().distanceSquared(owner.getLocation());
        if (!AwakenedGoldRules.ichorAcquire(projectile.getType().name(), owner.equals(projectile.getShooter()), distance)) return;
        UUID id = projectile.getUniqueId();
        PersistentDataContainer data = projectile.getPersistentDataContainer();
        // Register first so failed recovery can be retried without losing the reference.
        held.put(id, new Held(projectile, owner.getUniqueId(), true));
        IchorAcquisition.Result result = IchorAcquisition.acquire(new IchorAcquisition.Access() {
            public Byte marker() {
                Byte value = data.get(previousGravity, PersistentDataType.BYTE);
                if (value == null && data.has(previousGravity)) throw new IllegalStateException("Invalid gravity marker type");
                return value;
            }
            public boolean gravity() { return projectile.hasGravity(); }
            public void marker(byte prior) { data.set(previousGravity, PersistentDataType.BYTE, prior); }
            public void freeze() {
                projectile.setGravity(false);
                if (projectile.hasGravity()) throw new IllegalStateException("Projectile gravity could not be disabled");
            }
            public void slow() { projectile.setVelocity(projectile.getVelocity().multiply(.08)); }
            public void restore() { AwakenedGoldIchor.this.restore(projectile); }
        });
        if (result.status() == IchorAcquisition.Status.ACQUIRED) {
            held.put(id, new Held(projectile, owner.getUniqueId(), false));
            // Sound and dust are independent; neither failure should undo acquisition or suppress the other.
            AwakenedSnapBatch.each(List.<Runnable>of(() -> {
                Location location = projectile.getLocation();
                location.getWorld().playSound(location, "block.amethyst_block.resonate", .6f, 2f);
            }, () -> {
                Location location = projectile.getLocation();
                location.getWorld().spawnParticle(Particle.DUST, location, 2, .15, .15, .15, 0,
                        new Particle.DustOptions(Color.fromRGB(255, 215, 120), .8f), true);
            }), Runnable::run, ex -> plugin.getLogger().warning("Ichor visual effect failed: " + ex));
            return;
        }
        if (result.failure() != null) warn(id, result.failure());
        retryAfter.put(id, cycle + 100); // Ten seconds at the two-tick task period.
        if (retryAfter.size() > MAX_TRACKED) {
            UUID oldest = retryAfter.keySet().iterator().next();
            retryAfter.remove(oldest);
            if (!held.containsKey(oldest)) warned.remove(oldest);
        }
        if (result.status() == IchorAcquisition.Status.RECOVERED
                || result.status() == IchorAcquisition.Status.STALE_MARKER && recover(projectile)) {
            held.remove(id);
        }
    }

    private void warn(UUID id, RuntimeException ex) {
        if ((!held.containsKey(id) && !retryAfter.containsKey(id)) || warned.add(id))
            plugin.getLogger().warning("Ichor recovery for " + id + " failed or was interrupted: " + ex);
    }
    private boolean recover(Entity entity) {
        try { restore(entity); return true; }
        catch (RuntimeException ex) { warn(entity.getUniqueId(), ex); return false; }
    }

    private void restore(Entity entity) {
        PersistentDataContainer data = entity.getPersistentDataContainer();
        Byte gravity = data.get(previousGravity, PersistentDataType.BYTE);
        if (gravity == null) {
            if (data.has(previousGravity)) throw new IllegalStateException("Invalid gravity marker type");
            return;
        }
        if (gravity != 0 && gravity != 1) throw new IllegalStateException("Invalid saved gravity marker");
        boolean expected = gravity != 0;
        entity.setGravity(expected);
        if (entity.hasGravity() != expected) throw new IllegalStateException("Gravity restoration not confirmed");
        data.remove(previousGravity);
        if (data.has(previousGravity, PersistentDataType.BYTE)) throw new IllegalStateException("Gravity marker removal not confirmed");
    }

    @EventHandler public void onEntitiesUnload(EntitiesUnloadEvent event) {
        for (Entity entity : event.getEntities()) {
            Held entry = held.get(entity.getUniqueId());
            if (entry == null) continue;
            if (recover(entity)) { held.remove(entity.getUniqueId()); warned.remove(entity.getUniqueId()); }
            else held.put(entity.getUniqueId(), new Held(entry.projectile(), entry.owner(), true));
        }
    }
    /** Startup/load recovery failures consume the same bounded retry slots as active suspensions. */
    private void recoverOrTrack(Entity entity) {
        UUID id = entity.getUniqueId();
        if (recover(entity)) {
            held.remove(id);
            warned.remove(id);
            return;
        }
        if (!(entity instanceof Projectile projectile)) return;
        Held previous = held.get(id);
        Held pending = new Held(projectile, previous == null ? null : previous.owner(), true);
        if (!IchorRecoveryQueue.put(held, id, pending, MAX_TRACKED)) {
            plugin.getLogger().warning("Ichor recovery queue full; projectile " + id
                    + " requires another load or acquisition attempt.");
        }
    }

    @EventHandler public void onEntitiesLoad(EntitiesLoadEvent event) {
        for (Entity entity : event.getEntities()) recoverOrTrack(entity);
    }
    @EventHandler public void onQuit(PlayerQuitEvent event) { releaseOwner(event.getPlayer().getUniqueId()); }
    @EventHandler public void onDeath(PlayerDeathEvent event) { releaseOwner(event.getEntity().getUniqueId()); }

    private void releaseOwner(UUID owner) {
        for (Iterator<Map.Entry<UUID, Held>> iterator = held.entrySet().iterator(); iterator.hasNext();) {
            Map.Entry<UUID, Held> tracked = iterator.next();
            Held entry = tracked.getValue();
            if (!owner.equals(entry.owner())) continue;
            if (recover(entry.projectile())) { iterator.remove(); warned.remove(tracked.getKey()); }
            else tracked.setValue(new Held(entry.projectile(), entry.owner(), true));
        }
    }
    void disable() {
        if (task != null) task.cancel();
        HandlerList.unregisterAll(this);
        for (Held entry : held.values()) recover(entry.projectile());
        held.clear(); warned.clear(); retryAfter.clear();
    }
}
