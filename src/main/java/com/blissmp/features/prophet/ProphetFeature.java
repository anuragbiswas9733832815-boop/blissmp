package com.blissmp.features.prophet;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.commands.CommandManager;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Text;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Native Prophet/Wisp manifestation and dialogue from updated/Prophet/prophett.sk. */
public final class ProphetFeature implements Feature, Listener, CommandManager.CommandHandler {
    private static final Set<String> MODES = Set.of("prophet", "manifestation", "balance");
    private static final Set<String> PRIVATE_COMMANDS = Set.of("msg", "tell", "w", "whisper");
    private final Map<UUID, BukkitTask> dialogueTasks = new HashMap<>();
    private BlissMP plugin;
    private BukkitTask wispTask;
    private UUID visualTarget;
    private double lastYaw;
    private double sway;
    private int angle;
    private long nextVisualWarning;

    @Override public String name() { return "Prophet/prophett.sk"; }

    @Override
    public void enable(BlissMP plugin) {
        this.plugin = plugin;
        plugin.getCommands().register(this, "prophet", "delprophet", "wisp", "manifestation");
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        wispTask = Bukkit.getScheduler().runTaskTimer(plugin, this::safeTickWisp, 1L, 1L);
    }

    @Override
    public void disable() {
        HandlerList.unregisterAll(this);
        if (wispTask != null) wispTask.cancel();
        wispTask = null;
        for (BukkitTask task : dialogueTasks.values()) task.cancel();
        dialogueTasks.clear();
        visualTarget = null;
        plugin = null;
    }

    /** Orthonormal right/up/forward basis, with angles in degrees as in Skript. */
    static Vector[] basis(double yaw, double pitch) {
        double y = Math.toRadians(yaw);
        double p = Math.toRadians(pitch);
        double sy = Math.sin(y), cy = Math.cos(y), sp = Math.sin(p), cp = Math.cos(p);
        return new Vector[]{new Vector(-cy, 0, -sy),
                new Vector(-sy * sp, cp, cy * sp),
                new Vector(-sy * cp, -sp, cy * cp)};
    }

    private static Vector direction(Vector[] b, double right, double up, double forward) {
        return b[0].clone().multiply(right).add(b[1].clone().multiply(up)).add(b[2].clone().multiply(forward));
    }

    private static double cos(double degrees) { return Math.cos(Math.toRadians(degrees)); }
    private static double sin(double degrees) { return Math.sin(Math.toRadians(degrees)); }

    private static UUID activeId() {
        Object value = Vars.get("manifestation");
        if (value instanceof UUID id) return id;
        if (!(value instanceof String text)) return null;
        try { return UUID.fromString(text); }
        catch (IllegalArgumentException ignored) { return null; }
    }

    private void warnVisual(RuntimeException ex) {
        long now = System.currentTimeMillis();
        if (now < nextVisualWarning) return;
        nextVisualWarning = now + 10_000;
        plugin.getLogger().warning("Prophet manifestation visual failed; will retry: " + ex);
    }

    private void safeTickWisp() {
        try { tickWisp(); }
        catch (RuntimeException ex) { warnVisual(ex); }
    }

    private void tickWisp() {
        UUID id = activeId();
        if (id == null) {
            visualTarget = null;
            return;
        }
        Player player = Bukkit.getPlayer(id);
        if (player == null || !player.isOnline()) {
            visualTarget = null;
            return;
        }
        if (!id.equals(visualTarget)) {
            visualTarget = id;
            lastYaw = player.getLocation().getYaw();
            sway = 0;
            angle = 0;
        }
        angle = (angle + 3) % 360;
        if (player.isDead()) return;
        Location playerLocation = player.getLocation();
        List<Player> viewers = new ArrayList<>(player.getWorld().getNearbyPlayers(playerLocation, 20));
        if (viewers.isEmpty()) return;
        double height = player.isSneaking() ? 1.1 : 1.35;
        if (player.isGliding() || player.isSwimming()) height = 0.4;
        double yaw = playerLocation.getYaw();
        double deltaYaw = yaw - lastYaw;
        if (deltaYaw > 180) deltaYaw -= 360;
        if (deltaYaw < -180) deltaYaw += 360;
        lastYaw = yaw;
        sway = Math.max(-40, Math.min(40, sway * 0.8 + deltaYaw * 1.2));
        String mode = Vars.getString("manifestation::mode", "prophet");
        double pitch = Math.max(-89, Math.min(89, playerLocation.getPitch() * 1.4));
        Vector[] b = basis(yaw + sway, pitch);
        double back = mode.equals("prophet") ? 0.55 : 0.3;
        Location origin = playerLocation.clone().add(sin(yaw) * back, height, -cos(yaw) * back);
        double length = Vars.getDouble("manifestation::sculklen", 2.4);
        if (!Double.isFinite(length) || length < 0.5 || length > 10) length = 2.4;
        for (Player viewer : viewers) {
            try {
                boolean sameWorld = viewer.getWorld().equals(playerLocation.getWorld());
                double distance = sameWorld ? viewer.getLocation().distanceSquared(playerLocation) : Double.NaN;
                if (!WispViewRules.visible(viewer.isOnline(), sameWorld, distance)) continue;
                List<Player> recipient = List.of(viewer);
                if (mode.equals("prophet") || mode.equals("manifestation")) sculk(recipient, origin, b, angle, length);
                if (mode.equals("prophet")) {
                    rods(recipient, origin, b, angle, 7, 51.43, 25.7, -0.08, 0.13);
                    if (angle % 2 == 0) sparks(recipient, origin, b, angle);
                } else if (mode.equals("balance")) {
                    rods(recipient, origin, b, angle, 6, 60, 30, -0.1, 0.145);
                }
            } catch (RuntimeException ex) {
                // A disconnected or incompatible viewer must not cancel the shared timer or other viewers.
                warnVisual(ex);
            }
        }
    }

    private static void spawnFor(List<Player> viewers, Particle particle, Location location,
                                 int count, Vector velocity, double speed) {
        for (Player viewer : viewers) {
            viewer.spawnParticle(particle, location, count, velocity.getX(), velocity.getY(), velocity.getZ(), speed, null, true);
        }
    }

    private static void sculk(List<Player> viewers, Location location, Vector[] b, double time, double length) {
        for (int i = 1; i <= 8; i++) {
            double a = time + i * 45;
            Vector v = direction(b, cos(a) * length, sin(a) * length, -0.15 * length);
            spawnFor(viewers, Particle.SCULK_SOUL, location, 0, v, 0.055);
        }
    }

    private static void rods(List<Player> viewers, Location location, Vector[] b, double time,
                             int count, double spacing, double offset, double forward, double speed) {
        for (int i = 0; i < count; i++) {
            double a = time + i * spacing;
            double reverse = 360 - time + offset + i * spacing;
            spawnFor(viewers, Particle.END_ROD, location, 0, direction(b, cos(a), sin(a), forward), speed);
            spawnFor(viewers, Particle.END_ROD, location, 0, direction(b, cos(reverse), sin(reverse), forward), speed);
        }
    }

    private static void sparks(List<Player> viewers, Location location, Vector[] b, double time) {
        for (int i = 1; i <= 3; i++) {
            double a = time * 1.5 + i * 120;
            double c = cos(a) * 2.2, s = sin(a) * 2.2, wobble = sin(a * 2) * 0.35;
            for (int sign : new int[]{1, -1}) {
                Location point = location.clone().add(direction(b, c, sign * wobble, s));
                spawnFor(viewers, Particle.ELECTRIC_SPARK, point, 1, new Vector(), 0);
            }
        }
    }

    private static void showProphetTitle(Player target) {
        if (!"prophet".equals(Vars.getString("manifestation::mode", "prophet"))) return;
        Component title = Component.text("\uE900", NamedTextColor.WHITE).font(Key.key("bliss", "overlay"));
        target.showTitle(Title.title(title, Component.empty(), Title.Times.times(
                Duration.ofMillis(250), Duration.ofMillis(750), Duration.ofMillis(1500))));
        target.playSound(target.getLocation(), "item.trident.thunder", 1f, 2f);
        target.playSound(target.getLocation(), "entity.allay.ambient_with_item", 1f, 1f);
    }

    private static Player target(CommandSender sender, String name) {
        return name == null ? (sender instanceof Player player ? player : null) : Bukkit.getPlayerExact(name);
    }

    @Override
    public boolean execute(CommandSender sender, String label, String[] args) {
        if (!sender.isOp()) {
            Text.send(sender, "&cOnly operators can use this command.");
            return true;
        }
        String command = label.toLowerCase(Locale.ROOT);
        if (command.equals("delprophet")) {
            Vars.delete("manifestation");
            Text.send(sender, "&cManifestation disabled.");
            return true;
        }
        if (command.equals("prophet")) {
            Player player = target(sender, args.length > 0 ? args[0] : null);
            if (player == null) {
                Text.send(sender, "&cUsage: /prophet <online player>");
                return true;
            }
            if (player.getUniqueId().equals(activeId())) {
                Vars.delete("manifestation");
                Text.send(sender, "&cDisabled Manifestation for &e" + player.getName() + "&c.");
            } else {
                Vars.set("manifestation", player.getUniqueId().toString());
                showProphetTitle(player);
                Text.send(sender, "&aEnabled Manifestation for &e" + player.getName() + "&a.");
            }
            return true;
        }
        if (command.equals("wisp")) {
            if (args.length > 0 && args[0].equalsIgnoreCase("off")) {
                Vars.delete("manifestation");
                Text.send(sender, "&cWisp disabled.");
                return true;
            }
            if (args.length < 2 || !args[0].equalsIgnoreCase("set")) {
                Text.send(sender, "&cUsage: /wisp set <balance|manifestation|prophet> [player] | /wisp off");
                return true;
            }
            String mode = args[1].toLowerCase(Locale.ROOT);
            Player player = target(sender, args.length > 2 ? args[2] : null);
            if (!MODES.contains(mode) || player == null) {
                Text.send(sender, "&cChoose a valid mode and online player.");
                return true;
            }
            Vars.set("manifestation::mode", mode);
            Vars.set("manifestation", player.getUniqueId().toString());
            showProphetTitle(player);
            Text.send(sender, "&aWisp set to &e" + mode + "&a for &e" + player.getName() + "&a.");
            return true;
        }
        if (command.equals("manifestation")) {
            if (args.length > 0 && args[0].equalsIgnoreCase("reset")) {
                Vars.delete("manifestation::sculklen");
                Text.send(sender, "&aSculk arm length reset.");
                return true;
            }
            if (args.length > 1 && args[0].equalsIgnoreCase("length")) {
                try {
                    double length = Double.parseDouble(args[1]);
                    if (!Double.isFinite(length) || length < 0.5 || length > 10) throw new NumberFormatException();
                    Vars.set("manifestation::sculklen", length);
                    Text.send(sender, "&aSculk arm length set to &e" + length + "&a.");
                } catch (NumberFormatException ex) {
                    Text.send(sender, "&cLength must be between 0.5 and 10.");
                }
                return true;
            }
            Text.send(sender, "&cUsage: /manifestation length <number> | /manifestation reset");
            return true;
        }
        return false;
    }

    @Override
    public List<String> tabComplete(CommandSender sender, String label, String[] args) {
        if (!sender.isOp()) return List.of();
        String command = label.toLowerCase(Locale.ROOT);
        if (command.equals("wisp")) {
            if (args.length == 1) return CommandManager.filter(List.of("set", "off"), args[0]);
            if (args.length == 2 && args[0].equalsIgnoreCase("set")) return CommandManager.filter(List.of("balance", "manifestation", "prophet"), args[1]);
            if (args.length == 3 && args[0].equalsIgnoreCase("set")) return playerNames(args[2]);
        }
        if (command.equals("prophet") && args.length == 1) return playerNames(args[0]);
        if (command.equals("manifestation") && args.length == 1) return CommandManager.filter(List.of("length", "reset"), args[0]);
        return List.of();
    }

    private static List<String> playerNames(String prefix) {
        List<String> names = new ArrayList<>();
        for (Player player : Bukkit.getOnlinePlayers()) names.add(player.getName());
        return CommandManager.filter(names, prefix);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPrivateMessage(PlayerCommandPreprocessEvent event) {
        Player sender = event.getPlayer();
        if (!sender.getUniqueId().equals(activeId())) return;
        String raw = event.getMessage();
        if (raw == null || !raw.startsWith("/")) return;
        String[] parts = raw.substring(1).split("\\s+", 3);
        if (parts.length < 3) return;
        String command = parts[0].toLowerCase(Locale.ROOT);
        if (command.startsWith("minecraft:") || command.startsWith("essentials:")) command = command.substring(command.indexOf(':') + 1);
        if (!PRIVATE_COMMANDS.contains(command)) return;
        Player recipient = Bukkit.getPlayerExact(parts[1]);
        if (recipient == null || !recipient.isOnline()) return;
        event.setCancelled(true);
        sender.sendMessage(Component.text("(to ", NamedTextColor.GRAY)
                .append(Component.text(recipient.getName(), NamedTextColor.WHITE))
                .append(Component.text(") ", NamedTextColor.GRAY))
                .append(Component.text(parts[2], NamedTextColor.WHITE)));
        startDialogue(recipient, parts[2]);
    }

    private void startDialogue(Player player, String message) {
        UUID id = player.getUniqueId();
        BukkitTask old = dialogueTasks.remove(id);
        if (old != null) old.cancel();
        int[] characters = message.codePoints().toArray();
        BukkitRunnable typing = new BukkitRunnable() {
            int count;
            @Override public void run() {
                Player online = Bukkit.getPlayer(id);
                if (online == null || !online.isOnline()) {
                    dialogueTasks.remove(id);
                    cancel();
                    return;
                }
                count++;
                online.sendActionBar(gradient(characters, Math.min(count, characters.length)));
                online.playSound(online.getLocation(), "ui.button.click", 0.35f, 1.6f);
                if (count >= characters.length) {
                    cancel();
                    dialogueTasks.put(id, Bukkit.getScheduler().runTaskLater(plugin, () -> {
                        dialogueTasks.remove(id);
                        Player target = Bukkit.getPlayer(id);
                        if (target != null && target.isOnline()) target.sendActionBar(Component.empty());
                    }, 200L));
                }
            }
        };
        dialogueTasks.put(id, typing.runTaskTimer(plugin, 0L, 1L));
    }

    static Component gradient(int[] characters, int shown) {
        Component text = Component.empty();
        int count = Math.min(Math.max(shown, 0), characters.length);
        for (int i = 0; i < count; i++) {
            double t = count <= 1 ? 0 : (double) i / (count - 1);
            int red = (int) Math.round(255 + (252 - 255) * t);
            int green = (int) Math.round(212 + (255 - 212) * t);
            int blue = (int) Math.round(0 + (247 * t));
            text = text.append(Component.text(new String(Character.toChars(characters[i])), TextColor.color(red, green, blue)));
        }
        return text;
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        BukkitTask task = dialogueTasks.remove(id);
        if (task != null) task.cancel();
        if (id.equals(visualTarget)) visualTarget = null;
    }
}
