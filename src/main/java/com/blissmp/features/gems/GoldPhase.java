package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import com.blissmp.managers.Vars;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Shared ten-tick Astra phase lifecycle for gem and Gold variants. */
public final class GoldPhase implements Listener {
    private static final class Session {
        final Player target;
        final Set<UUID> hiddenFrom = new HashSet<>();
        BukkitTask expiry;
        final Runnable onExpiry;
        Session(Player target, Runnable onExpiry) { this.target = target; this.onExpiry = onExpiry; }
    }
    private final BlissMP plugin;
    private final Map<UUID, Session> sessions = new HashMap<>();
    private long generation;

    public GoldPhase(BlissMP plugin) { this.plugin = plugin; }
    public void enable() { generation++; Bukkit.getPluginManager().registerEvents(this, plugin); }

    static boolean canStart(boolean sessionOwned, boolean alreadyPhasing) {
        return !sessionOwned && !alreadyPhasing;
    }

    static boolean startAndCancel(java.util.function.BooleanSupplier start, Runnable cancel) {
        if (!start.getAsBoolean()) return false;
        cancel.run();
        return true;
    }

    static boolean mayAward(boolean hasCallback, boolean online, boolean dead, boolean sameSession) {
        return hasCallback && online && !dead && sameSession;
    }

    static boolean lowHealthAtHit(double health) {
        return Double.isFinite(health) && health >= 0 && health < 4.0;
    }

    static boolean shouldHideViewer(boolean active, boolean viewerOnline, boolean self, boolean canSee) {
        return active && viewerOnline && !self && canSee;
    }

    private void hide(Session session, Player viewer) {
        UUID viewerId = viewer.getUniqueId();
        if (!shouldHideViewer(sessions.get(session.target.getUniqueId()) == session, viewer.isOnline(),
                viewerId.equals(session.target.getUniqueId()), viewer.canSee(session.target))) return;
        // Record before hide so cleanup is attempted even if an implementation throws after mutation.
        session.hiddenFrom.add(viewerId);
        viewer.hidePlayer(plugin, session.target);
    }

    public boolean start(Player target) { return start(target, null); }

    public boolean start(Player target, Runnable onExpiry) {
        UUID id = target.getUniqueId();
        if (!canStart(sessions.containsKey(id), Boolean.TRUE.equals(Vars.getTemp("-phasing::" + id)))) return false;
        Session session = new Session(target, onExpiry);
        sessions.put(id, session);
        try {
            Vars.setTemp("-phasing::" + id, true);
            for (Player viewer : Bukkit.getOnlinePlayers()) hide(session, viewer);
            session.expiry = Bukkit.getScheduler().runTaskLater(plugin, () -> expire(id, session), 10L);
            return true;
        } catch (RuntimeException ex) {
            end(id);
            plugin.getLogger().warning("Gold Astra phase could not start: " + ex);
            return false;
        }
    }

    private void expire(UUID id, Session session) {
        if (sessions.get(id) != session) return;
        end(id);
        if (!mayAward(session.onExpiry != null, session.target.isOnline(), session.target.isDead(),
                Bukkit.getPlayer(id) == session.target)) return;
        try { session.onExpiry.run(); }
        catch (RuntimeException ex) { plugin.getLogger().warning("Astra phase expiry callback failed: " + ex); }
    }

    private void end(UUID id) {
        Session session = sessions.remove(id);
        if (session == null) return;
        if (session.expiry != null) {
            try { session.expiry.cancel(); }
            catch (RuntimeException ex) { plugin.getLogger().warning("Could not cancel Gold phase expiry: " + ex); }
        }
        for (UUID viewerId : session.hiddenFrom) {
            Player viewer = Bukkit.getPlayer(viewerId);
            if (viewer == null) continue;
            try { viewer.showPlayer(plugin, session.target); }
            catch (RuntimeException ex) { plugin.getLogger().warning("Could not restore Gold phase visibility: " + ex); }
        }
        Vars.setTemp("-phasing::" + id, false);
    }

    @EventHandler public void onJoin(PlayerJoinEvent event) {
        Player viewer = event.getPlayer();
        long expectedGeneration = generation;
        try {
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (generation != expectedGeneration || !viewer.isOnline() || Bukkit.getPlayer(viewer.getUniqueId()) != viewer) return;
                for (Session session : java.util.List.copyOf(sessions.values())) {
                    try { hide(session, viewer); }
                    catch (RuntimeException ex) { plugin.getLogger().warning("Could not hide Gold phase from joining viewer: " + ex); }
                }
            });
        } catch (RuntimeException ex) { plugin.getLogger().warning("Could not schedule Gold phase viewer update: " + ex); }
    }

    @EventHandler public void onQuit(PlayerQuitEvent event) {
        Player viewer = event.getPlayer();
        UUID id = viewer.getUniqueId();
        end(id);
        for (Session session : sessions.values()) {
            if (!session.hiddenFrom.contains(id)) continue;
            try {
                viewer.showPlayer(plugin, session.target);
                session.hiddenFrom.remove(id);
            } catch (RuntimeException ex) { plugin.getLogger().warning("Could not release Gold phase visibility on quit: " + ex); }
        }
    }

    @EventHandler public void onDeath(PlayerDeathEvent event) { end(event.getEntity().getUniqueId()); }
    @EventHandler public void onWorldChange(PlayerChangedWorldEvent event) { end(event.getPlayer().getUniqueId()); }

    public void disable() {
        generation++;
        HandlerList.unregisterAll(this);
        for (UUID id : Set.copyOf(sessions.keySet())) end(id);
    }
}
