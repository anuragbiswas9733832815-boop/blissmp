package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import com.blissmp.features.gems.astra.AstraFeature;
import com.blissmp.features.particles.DomeParticlesFeature;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Capped, session-scoped Nemesis Astra Void, centered at its original target location. */
final class NemAstralVoid {
    private static final class Session {
        final Player owner;
        final Location center;
        BukkitTask task;
        int pulses;
        boolean visualFailed, targetFailed;
        Session(Player owner, Location center) { this.owner = owner; this.center = center; }
    }
    private final Map<UUID, Session> sessions = new HashMap<>();

    boolean start(Player owner, Location location) {
        World world = location.getWorld();
        if (world == null || !NemAstralVoidRules.canStart(sessions.containsKey(owner.getUniqueId()),
                sessions.size(), world.isChunkLoaded(location.getBlockX() >> 4, location.getBlockZ() >> 4))) return false;
        UUID id = owner.getUniqueId();
        Session session = new Session(owner, location.clone());
        sessions.put(id, session);
        try {
            session.task = Bukkit.getScheduler().runTaskTimer(BlissMP.getInstance(), () -> pulse(id, session), 1L, 20L);
            return true;
        } catch (RuntimeException ex) {
            stop(id, session);
            BlissMP.getInstance().getLogger().warning("Nem Astra Void scheduling failed for " + id + ": " + ex);
            return false;
        }
    }

    private void pulse(UUID id, Session session) {
        if (sessions.get(id) != session) return;
        try {
            Player owner = session.owner;
            World world = session.center.getWorld();
            if (world == null || !owner.isOnline() || owner.isDead() || !owner.isValid()
                    || Bukkit.getPlayer(id) != owner || !owner.getWorld().equals(world)
                    || !world.isChunkLoaded(session.center.getBlockX() >> 4, session.center.getBlockZ() >> 4)) {
                stop(id, session);
                return;
            }
            for (Player target : world.getNearbyPlayers(session.center, 8)) {
                if (sessions.get(id) != session || !owner.isOnline() || owner.isDead()
                        || !owner.getWorld().equals(world)) break;
                try {
                    boolean sameWorld = target.getWorld().equals(world);
                    double distance = sameWorld ? target.getLocation().distanceSquared(session.center) : Double.NaN;
                    boolean trusted = !target.getUniqueId().equals(id) && Bliss.isTrusted(owner, target);
                    if (NemAstralVoidRules.target(target.getUniqueId().equals(id), sameWorld,
                            target.isOnline(), target.isValid(), target.isDead(), trusted, distance)
                            && NemAstralVoidRules.mayRefresh(Vars.getTemp("-Disabled::" + target.getUniqueId())))
                        AstraFeature.astraSetDisabled(target, 2);
                } catch (RuntimeException ex) {
                    if (!session.targetFailed) {
                        session.targetFailed = true;
                        BlissMP.getInstance().getLogger().warning("Nem Astra Void target failed for " + id + ": " + ex);
                    }
                }
            }
            if (sessions.get(id) != session) return;
            if (!session.visualFailed) {
                try { DomeParticlesFeature.domeparticles(session.center, 7, 1); }
                catch (RuntimeException ex) {
                    session.visualFailed = true;
                    BlissMP.getInstance().getLogger().warning("Nem Astra Void visuals stopped for " + id + ": " + ex);
                }
            }
            if (++session.pulses >= NemAstralVoidRules.PULSES) stop(id, session);
        } catch (RuntimeException ex) {
            BlissMP.getInstance().getLogger().warning("Nem Astra Void stopped for " + id + ": " + ex);
            stop(id, session);
        }
    }
    private void stop(UUID id, Session session) {
        if (sessions.remove(id, session) && session.task != null) session.task.cancel();
    }
    void stop(UUID id) { Session session = sessions.get(id); if (session != null) stop(id, session); }
    void clear() { for (UUID id : Set.copyOf(sessions.keySet())) stop(id); }
}
