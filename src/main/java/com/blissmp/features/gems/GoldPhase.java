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
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Shared ten-tick Astra phase for ordinary and Awakened Gold. */
final class GoldPhase implements Listener {
    private static final class Session {
        final Player target;
        final Set<UUID> hiddenFrom = new HashSet<>();
        BukkitTask expiry;
        Session(Player target) { this.target = target; }
    }
    private final BlissMP plugin;
    private final Map<UUID, Session> sessions = new HashMap<>();
    private long generation;

    GoldPhase(BlissMP plugin) { this.plugin = plugin; }
    void enable() { generation++; Bukkit.getPluginManager().registerEvents(this, plugin); }

    static boolean canStart(boolean sessionOwned, boolean alreadyPhasing) {
        return !sessionOwned && !alreadyPhasing;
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

    boolean start(Player target) {
        UUID id = target.getUniqueId();
        if (!canStart(sessions.containsKey(id), Boolean.TRUE.equals(Vars.getTemp("-phasing::" + id)))) return false;
        Session session = new Session(target);
        sessions.put(id, session);
        Vars.setTemp("-phasing::" + id, true);
        try {
            for (Player viewer : Bukkit.getOnlinePlayers()) hide(session, viewer);
            session.expiry = Bukkit.getScheduler().runTaskLater(plugin, () -> end(id), 10L);
            return true;
        } catch (RuntimeException ex) {
            end(id);
            plugin.getLogger().warning("Gold Astra phase could not start: " + ex);
            return false;
        }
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

    void disable() {
        generation++;
        HandlerList.unregisterAll(this);
        for (UUID id : Set.copyOf(sessions.keySet())) end(id);
    }
}
