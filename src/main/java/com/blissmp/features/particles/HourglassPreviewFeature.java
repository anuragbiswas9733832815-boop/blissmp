package com.blissmp.features.particles;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.commands.CommandManager;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

/** Bounded operator preview of updated/Particles/Hourglass.sk. */
public final class HourglassPreviewFeature implements Feature, Listener, CommandManager.CommandHandler {
    private static final int MAX_SESSIONS = 8;
    private final Map<UUID, BukkitTask> sessions = new HashMap<>();
    private BlissMP plugin;

    @Override public String name() { return "Particles/Hourglass.sk preview"; }
    @Override public void enable(BlissMP plugin) {
        this.plugin = plugin;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        plugin.getCommands().register(this, "hourglasstest", "testendrodcircle");
    }
    @Override public void disable() {
        HandlerList.unregisterAll(this);
        sessions.values().forEach(BukkitTask::cancel);
        sessions.clear();
        plugin = null;
    }
    @EventHandler public void onQuit(PlayerQuitEvent event) { cancel(event.getPlayer().getUniqueId()); }
    private void cancel(UUID id) {
        BukkitTask old = sessions.remove(id);
        if (old != null) old.cancel();
    }

    @Override public boolean execute(CommandSender sender, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("This preview requires a player.");
            return true;
        }
        if (!sender.isOp()) { sender.sendMessage("You must be an operator."); return true; }
        String command = label.toLowerCase(java.util.Locale.ROOT);
        int colon = command.indexOf(':');
        if (colon >= 0) command = command.substring(colon + 1);
        if (command.equals("testendrodcircle")) return startCircle(player, args);
        double width = 4, height = 4.4;
        try {
            if (args.length > 2) throw new IllegalArgumentException();
            if (args.length > 0) width = Double.parseDouble(args[0]);
            if (args.length > 1) height = Double.parseDouble(args[1]);
            if (!HourglassGeometry.validSize(width) || !HourglassGeometry.validSize(height))
                throw new IllegalArgumentException();
        } catch (IllegalArgumentException ex) {
            sender.sendMessage("Usage: /hourglasstest [width] [height] (each 0.25–8)");
            return true;
        }
        UUID id = player.getUniqueId();
        if (!sessions.containsKey(id) && sessions.size() >= MAX_SESSIONS) {
            sender.sendMessage("Too many hourglass previews are already running.");
            return true;
        }
        cancel(id);
        Location center = player.getLocation().add(0, 0.1, 0);
        final double w = width, h = height;
        BukkitTask task = new BukkitRunnable() {
            int tick;
            @Override public void run() {
                if (!player.isOnline() || Bukkit.getPlayer(id) != player
                        || center.getWorld() == null || !center.isChunkLoaded()) {
                    sessions.remove(id);
                    cancel();
                    return;
                }
                tick++;
                boolean rendered = PreviewRenderGuard.render(() -> {
                    if (tick % 5 == 1) outline(center, w, h);
                    if (tick <= 70 && tick % 2 == 1) swirl(center, w, h, tick);
                    sparkles(center, w, h);
                }, ex -> plugin.getLogger().log(java.util.logging.Level.WARNING,
                        "Hourglass preview stopped after a rendering failure for " + id, ex));
                if (!rendered || tick >= 80) { sessions.remove(id); cancel(); }
            }
        }.runTaskTimer(plugin, 0L, 2L);
        sessions.put(id, task);
        return true;
    }

    private boolean startCircle(Player player, String[] args) {
        if (args.length > 1) { player.sendMessage("Usage: /testendrodcircle [player]"); return true; }
        Player target = args.length == 0 ? player : Bukkit.getPlayerExact(args[0]);
        if (target == null) { player.sendMessage("Player not found online."); return true; }
        UUID id = player.getUniqueId();
        if (!sessions.containsKey(id) && sessions.size() >= MAX_SESSIONS) {
            player.sendMessage("Too many hourglass previews are already running.");
            return true;
        }
        cancel(id);
        Location center = target.getLocation().clone();
        BukkitTask task = new BukkitRunnable() {
            int tick;
            @Override public void run() {
                if (!player.isOnline() || Bukkit.getPlayer(id) != player
                        || center.getWorld() == null || !center.isChunkLoaded()) {
                    sessions.remove(id);
                    cancel();
                    return;
                }
                boolean rendered = PreviewRenderGuard.render(
                        () -> EndRodCircleVisual.draw(center, tick++),
                        ex -> plugin.getLogger().log(java.util.logging.Level.WARNING,
                                "End rod circle preview stopped after a rendering failure for " + id, ex));
                if (!rendered || tick >= EndRodCircleGeometry.DURATION) { sessions.remove(id); cancel(); }
            }
        }.runTaskTimer(plugin, 0L, 1L);
        sessions.put(id, task);
        player.sendMessage("End rod circle at " + target.getName());
        return true;
    }

    private static void particle(Location center, double x, double z, Particle particle) {
        double[] offset = HourglassGeometry.rotate(x, z, center.getYaw());
        center.getWorld().spawnParticle(particle, center.getX() + offset[0], center.getY(),
                center.getZ() + offset[1], 1, 0, 0, 0, 0);
    }
    private static void line(Location center, double x1, double z1, double x2, double z2) {
        int n = HourglassGeometry.lineSegments(x1, z1, x2, z2, 0.15);
        for (int i = 0; i <= n; i++) {
            double t = (double) i / n;
            particle(center, x1 + (x2 - x1) * t, z1 + (z2 - z1) * t, Particle.END_ROD);
        }
    }
    private static void outline(Location center, double width, double height) {
        double x = width / 2, z = height / 2;
        line(center, -x, z, x, z); line(center, -x, -z, x, -z);
        line(center, -x, z, x, -z); line(center, x, z, -x, -z);
        double r = Math.hypot(x, z);
        int n = HourglassGeometry.ringPoints(width, height, 0.15);
        for (int i = 1; i <= n; i++) {
            double a = 2 * Math.PI * i / n;
            particle(center, r * Math.cos(a), r * Math.sin(a), Particle.END_ROD);
        }
    }
    private static void swirl(Location center, double width, double height, int tick) {
        double r = Math.hypot(width / 2, height / 2), fade = 1 - tick / 70.0;
        var random = ThreadLocalRandom.current();
        for (int arm = 0; arm < 3; arm++) for (int i = 0; i < 20; i++) {
            double f = i / 19.0;
            if (random.nextDouble() >= (1 - f * 0.6) * fade) continue;
            double radius = r * (1.15 + 2.6 * Math.pow(f, 1.3));
            double angle = Math.toRadians(tick * 2 + arm * 120 + f * 260);
            particle(center, radius * Math.cos(angle), radius * Math.sin(angle), Particle.SCULK_SOUL);
        }
    }
    private static void sparkles(Location center, double width, double height) {
        var random = ThreadLocalRandom.current();
        for (int i = 0; i < 8; i++)
            particle(center, (random.nextDouble() - 0.5) * width,
                    (random.nextDouble() - 0.5) * height, Particle.CRIT);
    }
}
