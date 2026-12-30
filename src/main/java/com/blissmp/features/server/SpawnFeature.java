package com.blissmp.features.server;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.commands.CommandManager;
import com.blissmp.managers.Vars;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Configurable spawn location and commands from updated/Server Stuff/Spawn.sk. */
public final class SpawnFeature implements Feature, Listener, CommandManager.CommandHandler {
    private static final String SPAWN_KEY = "spawn.spawn";
    private BlissMP plugin;
    private final Map<UUID, BukkitTask> pending = new HashMap<>();
    private final Map<UUID, Long> spawnCooldowns = new HashMap<>();
    private final Map<UUID, Long> instantCooldowns = new HashMap<>();

    @Override
    public String name() {
        return "Server Stuff/Spawn.sk";
    }

    @Override
    public void enable(BlissMP plugin) {
        this.plugin = plugin;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        plugin.getCommands().register(this, "spawn", "setspawn", "s");
    }

    @Override
    public void disable() {
        HandlerList.unregisterAll(this);
        for (BukkitTask task : pending.values()) task.cancel();
        pending.clear();
        spawnCooldowns.clear();
        instantCooldowns.clear();
        plugin = null;
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        Location spawn = Vars.getLocation(SPAWN_KEY);
        if (spawn != null && spawn.getWorld() != null) event.setRespawnLocation(spawn);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        cancelCountdown(id);
        spawnCooldowns.remove(id);
        instantCooldowns.remove(id);
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        cancelCountdown(event.getEntity().getUniqueId());
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent event) {
        cancelCountdown(event.getPlayer().getUniqueId());
    }

    private void cancelCountdown(UUID id) {
        BukkitTask task = pending.remove(id);
        if (task != null) task.cancel();
    }

    private boolean teleportToSpawn(Player player, Location spawn) {
        if (!player.teleport(spawn)) {
            player.sendActionBar(Component.text("Spawn teleport was cancelled.", NamedTextColor.RED));
            return false;
        }
        Location actual = player.getLocation();
        boolean sameWorld = spawn.getWorld().equals(actual.getWorld());
        double distanceSquared = sameWorld ? spawn.distanceSquared(actual) : Double.POSITIVE_INFINITY;
        if (SpawnTeleportRules.reachedDestination(sameWorld, distanceSquared)) {
            player.sendActionBar(Component.text("Teleported!", NamedTextColor.GREEN));
        } else {
            player.sendActionBar(Component.text("Spawn destination was changed.", NamedTextColor.RED));
        }
        return true;
    }

    @Override
    public boolean execute(CommandSender sender, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Only players can use this command.", NamedTextColor.RED));
            return true;
        }
        String command = label.toLowerCase(Locale.ROOT);
        int colon = command.indexOf(':');
        if (colon >= 0) command = command.substring(colon + 1);
        String permission = switch (command) {
            case "spawn" -> "spawn.spawn";
            case "setspawn" -> "spawn.setspawn";
            case "s" -> "op.spawn";
            default -> "";
        };
        if (permission.isEmpty()) return false;
        if (!player.hasPermission(permission)) {
            player.sendMessage(Component.text("You do not have permission to use this command.", NamedTextColor.RED));
            return true;
        }
        if (command.equals("setspawn")) {
            Vars.set(SPAWN_KEY, player.getLocation().clone());
            player.sendMessage(Component.text("Spawn location set.", NamedTextColor.GREEN));
            return true;
        }
        Map<UUID, Long> cooldowns = command.equals("spawn") ? spawnCooldowns : instantCooldowns;
        long now = System.currentTimeMillis();
        long cooldown = command.equals("spawn") ? 3000L : 1000L;
        if (now - cooldowns.getOrDefault(player.getUniqueId(), 0L) < cooldown) {
            player.sendMessage(Component.text("Please wait before using this command again.", NamedTextColor.RED));
            return true;
        }
        cooldowns.put(player.getUniqueId(), now);
        Location spawn = Vars.getLocation(SPAWN_KEY);
        if (spawn == null || spawn.getWorld() == null) {
            player.sendMessage(Component.text("No spawn point has been set.", NamedTextColor.RED));
            return true;
        }
        if (command.equals("s")) {
            if (teleportToSpawn(player, spawn)) cancelCountdown(player.getUniqueId());
            return true;
        }
        if (pending.containsKey(player.getUniqueId())) {
            player.sendMessage(Component.text("A spawn teleport is already pending.", NamedTextColor.RED));
            return true;
        }
        player.sendMessage(Component.text("Please wait 5 seconds to teleport to spawn.", NamedTextColor.AQUA));
        scheduleCountdown(player.getUniqueId(), player.getLocation().clone(), 6);
        return true;
    }

    private void scheduleCountdown(UUID id, Location start, int remaining) {
        BukkitTask task = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            pending.remove(id);
            Player player = Bukkit.getPlayer(id);
            if (player == null || !player.isOnline()) return;
            Location current = player.getLocation();
            boolean sameWorld = start.getWorld().equals(current.getWorld());
            double distanceSquared = sameWorld ? start.distanceSquared(current) : Double.POSITIVE_INFINITY;
            if (SpawnTeleportRules.moved(sameWorld, distanceSquared)) {
                player.sendMessage(Component.text("You moved! Teleport cancelled.", NamedTextColor.RED));
                player.sendActionBar(Component.text("Teleportation cancelled!", NamedTextColor.RED));
                return;
            }
            int next = remaining - 1;
            player.sendActionBar(Component.text("Teleporting in " + next, NamedTextColor.AQUA));
            if (next > 0) {
                scheduleCountdown(id, start, next);
                return;
            }
            Location spawn = Vars.getLocation(SPAWN_KEY);
            if (spawn == null || spawn.getWorld() == null) {
                player.sendMessage(Component.text("The spawn point is no longer available.", NamedTextColor.RED));
                return;
            }
            teleportToSpawn(player, spawn);
        }, 20L);
        pending.put(id, task);
    }
}
