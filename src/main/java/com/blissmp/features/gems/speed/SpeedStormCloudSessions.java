package com.blissmp.features.gems.speed;

import com.blissmp.BlissMP;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/** Bounded cloud tasks with one cleanup on expiry, owner interruption or disable. */
final class SpeedStormCloudSessions implements Listener {
    private final class Session {
        final UUID id = UUID.randomUUID();
        final Player owner;
        final Location center;
        final BooleanSupplier advance;
        final Runnable cleanup;
        BukkitTask task;
        Session(Player owner, Location center, BooleanSupplier advance, Runnable cleanup) {
            this.owner = owner; this.center = center.clone(); this.advance = advance; this.cleanup = cleanup;
        }
    }
    private final BlissMP plugin;
    private final Map<UUID, Session> active = new HashMap<>();
    SpeedStormCloudSessions(BlissMP plugin) { this.plugin = plugin; }
    void enable() { Bukkit.getPluginManager().registerEvents(this, plugin); }
    boolean hasCapacity() { return SpeedStormCloudRules.capacity(active.size()); }

    boolean start(Player owner, Location center, BooleanSupplier advance, Runnable cleanup) {
        if (!hasCapacity()) {
            try { cleanup.run(); }
            catch (RuntimeException ex) { plugin.getLogger().warning("Speed Storm cloud cleanup failed: " + ex); }
            return false;
        }
        Session session;
        try {
            session = new Session(owner, center, advance, cleanup);
            active.put(session.id, session);
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("Speed Storm cloud setup failed: " + ex);
            try { cleanup.run(); }
            catch (RuntimeException cleanupEx) { plugin.getLogger().warning("Speed Storm cloud cleanup failed: " + cleanupEx); }
            return false;
        }
        try {
            session.task = new BukkitRunnable() {
                @Override public void run() {
                    try {
                        var world = session.center.getWorld();
                        boolean sameWorld = world != null && world.equals(owner.getWorld());
                        boolean loaded = world != null && world.isChunkLoaded(session.center.getBlockX() >> 4,
                                session.center.getBlockZ() >> 4);
                        if (!SpeedStormCloudRules.continueCloud(owner.isOnline(), !owner.isDead(), sameWorld, loaded)
                                || !session.advance.getAsBoolean()) finish(session);
                    } catch (RuntimeException ex) {
                        plugin.getLogger().warning("Speed Storm cloud stopped: " + ex);
                        finish(session);
                    }
                }
            }.runTaskTimer(plugin, 1L, 1L);
            return true;
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("Speed Storm cloud could not start: " + ex);
            finish(session);
            return false;
        }
    }
    private void finish(Session session) {
        if (!active.remove(session.id, session)) return;
        if (session.task != null) {
            try { session.task.cancel(); }
            catch (RuntimeException ex) { plugin.getLogger().warning("Speed Storm cloud task cleanup failed: " + ex); }
        }
        try { session.cleanup.run(); }
        catch (RuntimeException ex) { plugin.getLogger().warning("Speed Storm cloud cleanup failed: " + ex); }
    }
    @EventHandler public void onQuit(PlayerQuitEvent event) {
        UUID owner = event.getPlayer().getUniqueId();
        for (Session session : List.copyOf(active.values()))
            if (session.owner.getUniqueId().equals(owner)) finish(session);
    }
    void disable() {
        HandlerList.unregisterAll(this);
        for (Session session : List.copyOf(active.values())) finish(session);
    }
}
