package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import com.blissmp.managers.Vars;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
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

    GoldPhase(BlissMP plugin) { this.plugin = plugin; }
    void enable() { Bukkit.getPluginManager().registerEvents(this, plugin); }

    static boolean canStart(boolean sessionOwned, boolean alreadyPhasing) {
        return !sessionOwned && !alreadyPhasing;
    }

    boolean start(Player target) {
        UUID id = target.getUniqueId();
        if (!canStart(sessions.containsKey(id), Boolean.TRUE.equals(Vars.getTemp("-phasing::" + id)))) return false;
        Session session = new Session(target);
        sessions.put(id, session);
        Vars.setTemp("-phasing::" + id, true);
        try {
            for (Player viewer : Bukkit.getOnlinePlayers()) {
                if (viewer.equals(target) || !viewer.canSee(target)) continue;
                session.hiddenFrom.add(viewer.getUniqueId());
                viewer.hidePlayer(plugin, target);
            }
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
        if (session.expiry != null) session.expiry.cancel();
        for (UUID viewerId : session.hiddenFrom) {
            Player viewer = Bukkit.getPlayer(viewerId);
            if (viewer == null) continue;
            try { viewer.showPlayer(plugin, session.target); }
            catch (RuntimeException ex) { plugin.getLogger().warning("Could not restore Gold phase visibility: " + ex); }
        }
        Vars.setTemp("-phasing::" + id, false);
    }

    @EventHandler public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        end(id);
        for (Session session : sessions.values()) session.hiddenFrom.remove(id);
    }

    void disable() {
        HandlerList.unregisterAll(this);
        for (UUID id : Set.copyOf(sessions.keySet())) end(id);
    }
}
