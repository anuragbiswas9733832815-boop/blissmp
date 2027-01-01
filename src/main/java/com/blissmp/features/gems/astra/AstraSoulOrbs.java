package com.blissmp.features.gems.astra;

import com.blissmp.BlissMP;
import com.blissmp.managers.Vars;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Bounded temporary soul orbs; captured types are not identified by shared location lists. */
public final class AstraSoulOrbs {
    private static final Particle.DustOptions DUST = new Particle.DustOptions(Color.fromRGB(160, 31, 255), 1);
    private static final class Orb {
        final Player owner;
        final Location center;
        final String mobType; // null for a player soul
        BukkitTask task;
        int pulses;
        boolean visualFailed;
        Orb(Player owner, Location center, String mobType) {
            this.owner = owner; this.center = center; this.mobType = mobType;
        }
    }
    private final BlissMP plugin;
    private final Map<UUID, Orb> orbs = new HashMap<>();
    public AstraSoulOrbs(BlissMP plugin) { this.plugin = plugin; }

    public boolean start(Player owner, Location location, String mobType) {
        World world = location.getWorld();
        if (world == null || !AstraSoulOrbRules.canStart(orbs.size(),
                world.isChunkLoaded(location.getBlockX() >> 4, location.getBlockZ() >> 4))) return false;
        UUID id = UUID.randomUUID();
        Orb orb = new Orb(owner, location.clone(), mobType);
        orbs.put(id, orb);
        try {
            orb.task = Bukkit.getScheduler().runTaskTimer(plugin, () -> pulse(id, orb), 1L, 10L);
            return true;
        } catch (RuntimeException ex) {
            stop(id, orb);
            plugin.getLogger().warning("Astra soul orb scheduling failed: " + ex);
            return false;
        }
    }

    private void pulse(UUID id, Orb orb) {
        if (orbs.get(id) != orb) return;
        try {
            Player player = orb.owner;
            World world = orb.center.getWorld();
            if (world == null || !player.isOnline() || !player.isValid() || player.isDead()
                    || Bukkit.getPlayer(player.getUniqueId()) != player || !player.getWorld().equals(world)
                    || !world.isChunkLoaded(orb.center.getBlockX() >> 4, orb.center.getBlockZ() >> 4)) {
                stop(id, orb);
                return;
            }
            boolean captureBlocked = orb.mobType != null && plugin.getAstraCaptureClaims().blocked(player.getUniqueId());
            if (!captureBlocked && AstraSoulOrbRules.canCollect(true, player.getLocation().distanceSquared(orb.center))) {
                // Claim before effects; ambiguous partial writes are never retried automatically.
                stop(id, orb);
                collect(orb);
                return;
            }
            if (!orb.visualFailed) {
                try {
                    world.spawnParticle(Particle.DUST, orb.center.clone().add(0, 1, 0), 180,
                            .15, .15, .15, 0, DUST, true);
                } catch (RuntimeException ex) {
                    orb.visualFailed = true;
                    plugin.getLogger().warning("Astra soul orb visuals stopped: " + ex);
                }
            }
            if (++orb.pulses >= AstraSoulOrbRules.MAX_PULSES) {
                if (captureBlocked) plugin.getLogger().warning("Astra soul orb expired while capture placement was locked for " + player.getUniqueId());
                stop(id, orb);
            }
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("Astra soul orb stopped: " + ex);
            stop(id, orb);
        }
    }

    private void collect(Orb orb) {
        Player player = orb.owner;
        if (orb.mobType != null) {
            attempt("capture", () -> {
                String key = "-mobkills::" + player.getName() + "::*";
                List<Object> existing = Vars.getTempList(key);
                Vars.setTemp(key, AstraSoulOrbRules.capture(existing, orb.mobType));
            });
            attempt("first heal", () -> heal(player, 4));
            attempt("first saturation", () -> saturate(player, 4));
            attempt("second heal", () -> heal(player, 4));
            attempt("second saturation", () -> saturate(player, 3));
        } else {
            attempt("player heal", () -> heal(player, 8));
            attempt("player saturation", () -> saturate(player, 10));
        }
    }
    private void attempt(String stage, Runnable action) {
        try { action.run(); }
        catch (RuntimeException ex) { plugin.getLogger().warning("Astra soul orb " + stage + " failed: " + ex); }
    }
    private static void heal(Player player, double amount) {
        AttributeInstance max = player.getAttribute(Attribute.MAX_HEALTH);
        double maxHealth = max == null ? 20 : max.getValue();
        player.setHealth(Math.min(maxHealth, player.getHealth() + amount));
    }
    private static void saturate(Player player, float amount) {
        player.setSaturation(Math.min(player.getFoodLevel(), player.getSaturation() + amount));
    }
    private void stop(UUID id, Orb orb) {
        if (orbs.remove(id, orb) && orb.task != null) orb.task.cancel();
    }
    public void stopPlayer(UUID player) {
        for (Map.Entry<UUID, Orb> entry : List.copyOf(orbs.entrySet()))
            if (entry.getValue().owner.getUniqueId().equals(player)) stop(entry.getKey(), entry.getValue());
    }
    public void clear() { for (UUID id : Set.copyOf(orbs.keySet())) stop(id, orbs.get(id)); }
}
