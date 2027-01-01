package com.blissmp.features.gems.speed;

import com.blissmp.BlissMP;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowball;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Bounded, owned projectile flights; canceled or unobserved impacts cannot start a cloud. */
final class SpeedStormFlights implements Listener {
    interface Landing { void accept(Player owner, Snowball ball, Location last, int stage); }
    private static final int LIMIT = 64;
    private static final class Flight {
        final Player owner;
        final Snowball ball;
        final UUID world;
        final int stage;
        Location last;
        ProjectileHitEvent hit;
        int age;
        boolean trail = true;
        Flight(Player owner, Snowball ball, int stage) {
            this.owner = owner; this.ball = ball; this.stage = stage;
            this.last = ball.getLocation().clone();
            this.world = last.getWorld().getUID();
        }
    }
    private final BlissMP plugin;
    private final Landing landing;
    private final Map<UUID, Flight> flights = new HashMap<>();
    private BukkitTask timer;

    SpeedStormFlights(BlissMP plugin, Landing landing) { this.plugin = plugin; this.landing = landing; }
    void enable() {
        Bukkit.getPluginManager().registerEvents(this, plugin);
        timer = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }
    boolean hasCapacity() { return flights.size() < LIMIT; }

    void launch(Player player, int stage) {
        if (!hasCapacity()) throw new IllegalStateException("Speed Storm projectile limit reached");
        Snowball ball = player.launchProjectile(Snowball.class);
        try {
            ball.setVelocity(player.getLocation().getDirection().multiply(1.5));
            ball.setVisibleByDefault(false);
            flights.put(ball.getUniqueId(), new Flight(player, ball, stage));
        } catch (RuntimeException ex) {
            remove(ball);
            throw ex;
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(ProjectileHitEvent event) {
        Flight flight = flights.get(event.getEntity().getUniqueId());
        if (flight != null && flight.ball == event.getEntity()) flight.hit = event;
    }
    @EventHandler public void onQuit(PlayerQuitEvent event) {
        Iterator<Flight> it = flights.values().iterator();
        while (it.hasNext()) {
            Flight flight = it.next();
            if (!flight.owner.getUniqueId().equals(event.getPlayer().getUniqueId())) continue;
            it.remove();
            remove(flight.ball);
        }
    }

    private void tick() {
        for (Flight flight : List.copyOf(flights.values())) {
            if (flights.get(flight.ball.getUniqueId()) != flight) continue;
            try {
                Location last = flight.last;
                boolean sameWorld = flight.owner.getWorld().getUID().equals(flight.world)
                        && flight.ball.getWorld().getUID().equals(flight.world);
                boolean loaded = last.getWorld() != null && last.getWorld().isChunkLoaded(last.getBlockX() >> 4, last.getBlockZ() >> 4);
                boolean valid = flight.ball.isValid() && !flight.ball.isDead();
                SpeedStormFlightRules.Step step = SpeedStormFlightRules.step(
                        flight.owner.isOnline() && !flight.owner.isDead(), sameWorld, loaded,
                        flight.hit != null, flight.hit != null && flight.hit.isCancelled(), valid, ++flight.age);
                if (step != SpeedStormFlightRules.Step.CONTINUE) {
                    flights.remove(flight.ball.getUniqueId(), flight);
                    if (step == SpeedStormFlightRules.Step.LAND) {
                        // Expired projectiles must be removed before attempting the cloud.
                        if (valid && !remove(flight.ball)) continue;
                        landing.accept(flight.owner, flight.ball, last.clone(), flight.stage);
                    } else remove(flight.ball);
                    continue;
                }
                flight.hit = null;
                Location now = flight.ball.getLocation();
                if (flight.trail) {
                    try { SpeedStormTrail.draw(last, now); }
                    catch (RuntimeException ex) {
                        flight.trail = false;
                        plugin.getLogger().warning("Speed Storm trail stopped: " + ex);
                    }
                }
                flight.last = now.clone();
            } catch (RuntimeException ex) {
                flights.remove(flight.ball.getUniqueId(), flight);
                remove(flight.ball);
                plugin.getLogger().warning("Speed Storm projectile stopped: " + ex);
            }
        }
    }

    private boolean remove(Snowball ball) {
        try { if (ball.isValid()) ball.remove(); return true; }
        catch (RuntimeException ex) { plugin.getLogger().warning("Speed Storm projectile cleanup failed: " + ex); return false; }
    }
    void disable() {
        HandlerList.unregisterAll(this);
        if (timer != null) timer.cancel();
        for (Flight flight : flights.values()) remove(flight.ball);
        flights.clear();
    }
}
