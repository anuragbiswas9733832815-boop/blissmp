package com.blissmp.features.gems.speed;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import net.kyori.adventure.sound.Sound;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Input;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowball;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerInputEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Conversion of {@code Gems/speed.sk} — Speed gem: Thunder Step (swap / double-tap),
 * Blur strike with Citizens NPC clones, Speedy Storm clouds, dolphin-grace passives.
 *
 * <p>Citizens and SkinsRestorer are soft dependencies accessed reflectively
 * ({@link Npc}, {@link Skins}); when absent the NPC visuals degrade to the
 * lightning/dust effects only. {@code {thunderstep::rightclick/keys::*}},
 * {@code {-Terminal::*}} and {@code {-speed::dolphingrace}} are shared Vars keys
 * read/written exactly as in Skript.</p>
 */
public class SpeedGemFeature implements Feature {
    static final String PREFIX = "<##FEFD17>🔮 ";

    private static final int BLUR_DIRS_COUNT = 4;

    // ==================================================================
    // Vars helpers (temp keys carry the Skript "-" prefix)
    // ==================================================================
    private static Object tget(String k) { return Vars.getTemp(k); }
    private static void tset(String k, Object v) { Vars.setTemp(k, v); }
    private static void tdel(String k) { Vars.deleteTemp(k); }
    private static boolean tisset(String k) { return Vars.isTempSet(k); }
    private static boolean ttrue(String k) { return Boolean.TRUE.equals(Vars.getTemp(k)); }
    private static boolean tfalse(String k) { return Boolean.FALSE.equals(Vars.getTemp(k)); }

    private static List<Object> tlist(String base) {
        List<Object> l = Vars.getTempList(base + "::*");
        return l == null ? new ArrayList<>() : new ArrayList<>(l);
    }

    private static void tsetList(String base, List<Object> v) {
        Vars.setTemp(base + "::*", new ArrayList<>(v));
    }

    private static void tlistAdd(String base, Object v) {
        List<Object> l = tlist(base);
        if (!l.contains(v)) {
            l.add(v);
            tsetList(base, l);
        }
    }

    private static void tlistRemove(String base, Object v) {
        List<Object> l = tlist(base);
        l.remove(v);
        tsetList(base, l);
    }

    private static String uk(UUID id) { return id.toString(); }

    // ==================================================================
    // Generic particle helpers (Skript draw/force semantics)
    // ==================================================================
    /** {@code draw N of particle at loc with offset vector with extra x} — force has no API equivalent. */
    static void draw(Particle p, Location loc, int count, Vector offset, double extra) {
        if (loc == null || loc.getWorld() == null) return;
        loc.getWorld().spawnParticle(p, loc, Math.max(0, Math.min(count, 16384)),
                offset.getX(), offset.getY(), offset.getZ(), extra);
    }

    static void drawData(Particle p, Location loc, int count, Vector offset, double extra,
                         Object data) {
        if (loc == null || loc.getWorld() == null) return;
        loc.getWorld().spawnParticle(p, loc, Math.max(0, Math.min(count, 16384)),
                offset.getX(), offset.getY(), offset.getZ(), extra, data);
    }

    /** count == 0 → offset + extra define the normal distribution (Bukkit semantics). */
    static void draw0(Particle p, Location loc, Vector offset, double extra) {
        if (loc == null || loc.getWorld() == null) return;
        loc.getWorld().spawnParticle(p, loc, 0,
                offset.getX(), offset.getY(), offset.getZ(), extra);
    }

    private static void drawDust(Location loc, int count, Vector offset, float size, Color color) {
        if (loc == null || loc.getWorld() == null) return;
        loc.getWorld().spawnParticle(Particle.DUST, loc, Math.max(0, Math.min(count, 16384)),
                offset.getX(), offset.getY(), offset.getZ(), 0,
                new Particle.DustOptions(color, size));
    }

    private static void soundAt(Player p, String key, float vol, float pitch) {
        p.playSound(Sound.sound(Bliss.soundKey(key),
                Sound.Source.MASTER, vol, pitch));
    }

    private static void soundAt(World w, Location l, String key, float vol, float pitch) {
        if (w == null || l == null) return;
        w.playSound(Sound.sound(Bliss.soundKey(key),
                Sound.Source.MASTER, vol, pitch), l.getX(), l.getY(), l.getZ());
    }

    private static void msg(Player p, String s) {
        p.sendMessage(Text.mm(s));
    }

    private static void later(long ticks, Runnable r) {
        if (ticks <= 0) {
            r.run();
            return;
        }
        Bukkit.getScheduler().runTaskLater(plugin(), r, ticks);
    }

    private static void repeatTimer(long period, java.util.function.IntConsumer step, int total) {
        new BukkitRunnable() {
            int i = 0;
            @Override public void run() {
                i++;
                step.accept(i);
                if (i >= total) cancel();
            }
        }.runTaskTimer(plugin(), period, period);
    }

    private static BlissMP plugin() {
        return BlissMP.getPlugin(BlissMP.class);
    }

    /** Skript spherical vector: radius, yaw (Skript degrees), pitch (Skript degrees). */
    public static Vector sphericalV(double r, double yawDeg, double pitchDeg) {
        double yaw = yawDeg > 270 ? yawDeg - 270 : yawDeg + 90;
        double phi = Math.toRadians(pitchDeg + 90);
        double theta = Math.toRadians(yaw);
        double x = r * Math.sin(phi) * Math.cos(theta);
        double y = r * Math.cos(phi);
        double z = r * Math.sin(phi) * Math.sin(theta);
        return new Vector(x, y, z);
    }

    private static void rotateAround(Vector v, String axis, double degrees) {
        double rad = Math.toRadians(degrees);
        switch (axis) {
            case "x" -> v.rotateAroundX(rad);
            case "y" -> v.rotateAroundY(rad);
            default -> v.rotateAroundZ(rad);
        }
    }

    // ==================================================================
    // Line / lightning visuals (speed.sk functions)
    // ==================================================================
    private static void particleLine(Particle particle, Location a, Location b,
                                     double resolution, int amount, Vector spread,
                                     double speed, Object data, boolean force) {
        if (!Bliss.sameWorld(a, b) || resolution <= 0) return;
        double distance = a.distance(b);
        if (distance <= 1.0e-6) {
            draw(particle, a, amount, spread, speed);
            return;
        }
        int loopAmount = (int) ((distance / resolution) + 2);
        Vector v = Bliss.safeNormalize(b.toVector().subtract(a.toVector()))
                .multiply(distance / loopAmount);
        Location loc = a.clone();
        for (int i = 0; i < loopAmount; i++) {
            draw(particle, loc, amount, spread, speed);
            loc.add(v);
        }
    }

    private static void sparkLine(Location a, Location b, double resolution, int amount,
                                  Vector spread, double speed, boolean force) {
        particleLine(Particle.ELECTRIC_SPARK, a, b, resolution, amount, spread, speed, null, force);
    }

    /** {@code delayedLine(...)} — wait {@code delay} ticks, then one spark segment. */
    private static void delayedLine(Location a, Location b, double delay, boolean force) {
        long d = Math.max(1L, (long) delay);
        later(d, () -> sparkLine(a, b, 0.15, 1, new Vector(0, 0, 0), 0, force));
    }

    /** {@code lightning(loc, direction, split, amount)} — speed.sk:39 */
    public static void lightning(Location loc, Vector direction, boolean split, double amount) {
        Map<Long, List<Location[]>> byDelay = new LinkedHashMap<>();
        collectLightningSegments(loc, direction, split, amount, byDelay);
        Vector zero = new Vector(0, 0, 0);
        for (Map.Entry<Long, List<Location[]>> entry : byDelay.entrySet()) {
            List<Location[]> segments = entry.getValue();
            later(entry.getKey(), () -> {
                for (Location[] seg : segments) {
                    sparkLine(seg[0], seg[1], 0.15, 1, zero, 0, true);
                }
            });
        }
    }

    private static void collectLightningSegments(Location loc, Vector direction, boolean split,
                                                 double amount,
                                                 Map<Long, List<Location[]>> byDelay) {
        int[] degrees = {30, 25, 0, -25, -30};
        long delay = 0L;
        int total = (int) amount;
        Vector baseDir = Bliss.safeNormalize(direction.clone());
        for (int i = 0; i < total; i++) {
            double length = 0.2 + ThreadLocalRandom.current().nextDouble() * 1.0; // 0.2..1.2
            Vector offset = baseDir.clone().multiply(length);
            rotateAround(offset, "x", degrees[ThreadLocalRandom.current().nextInt(5)]);
            rotateAround(offset, "y", degrees[ThreadLocalRandom.current().nextInt(5)]);
            rotateAround(offset, "z", degrees[ThreadLocalRandom.current().nextInt(5)]);
            Location loc2 = loc.clone().add(offset);
            byDelay.computeIfAbsent(delay + 1L, k -> new ArrayList<>())
                    .add(new Location[]{loc.clone(), loc2.clone()});
            loc = loc2;
            if (split && ThreadLocalRandom.current().nextInt(100) < 50) {
                collectLightningSegments(loc2, baseDir, false,
                        8.0 + ThreadLocalRandom.current().nextDouble() * 6.0, byDelay);
            }
            if (ThreadLocalRandom.current().nextInt(100) < 15) {
                delay++;
            }
        }
    }

    /** {@code blurLightningVisual(l1, l2)} — speed.sk:479 */
    private static void blurLightningVisual(Location l1, Location l2) {
        if (!Bliss.sameWorld(l1, l2)) return;
        double distance = l1.distance(l2);
        if (distance <= 0.05) return;
        Vector unit = Bliss.safeNormalize(l2.toVector().subtract(l1.toVector()));
        Vector right = new Vector(-unit.getZ(), 0, unit.getX());
        if (right.lengthSquared() <= 0.001 * 0.001) {
            right = new Vector(1, 0, 0);
        } else {
            right = right.normalize();
        }
        Vector up = new Vector(0, 1, 0);
        Location previous = l1.clone();
        for (int n = 1; n <= 6; n++) {
            double progress = n / 6.0;
            double off = ThreadLocalRandom.current().nextDouble(-0.62, 0.62);
            double height = ThreadLocalRandom.current().nextDouble(-0.38, 0.38);
            Location point = l1.clone().add(unit.clone().multiply(distance * progress))
                    .add(right.clone().multiply(off))
                    .add(up.clone().multiply(height));
            sparkLine(previous, point, 0.045, 2, new Vector(0, 0, 0), 0.001, true);
            if (n == 2 || n == 3 || n == 4 || n == 5) {
                Vector branch = right.clone().multiply(
                                ThreadLocalRandom.current().nextDouble(-1.0, 1.0))
                        .add(up.clone().multiply(
                                ThreadLocalRandom.current().nextDouble(-0.65, 0.65)));
                Location end = point.clone().add(branch.multiply(
                        ThreadLocalRandom.current().nextDouble(0.35, 0.85)));
                sparkLine(point, end, 0.045, 1, new Vector(0, 0, 0), 0.001, true);
            }
            previous = point;
        }
        sparkLine(previous, l2, 0.045, 2, new Vector(0, 0, 0), 0.001, true);
    }

    /** {@code lightningLine(start, end, amount)} — speed.sk:1082 */
    public static void lightningLine(Location startLoc, Location endLoc, int amount) {
        if (!Bliss.sameWorld(startLoc, endLoc)) return;
        double distance = startLoc.distance(endLoc);
        if (distance <= 0.01) return;
        Vector direction = Bliss.safeNormalize(endLoc.toVector().subtract(startLoc.toVector()));
        Vector right = new Vector(-direction.getZ(), 0, direction.getX());
        if (right.lengthSquared() <= 0.001 * 0.001) {
            right = new Vector(1, 0, 0);
        } else {
            right = right.normalize();
        }
        int segments = (int) Math.ceil(distance / 0.28);
        if (segments < 8) segments = 8;
        Location previous = startLoc.clone();
        for (int n = 1; n <= segments; n++) {
            double progress = (double) n / segments;
            Location point = startLoc.clone()
                    .add(direction.clone().multiply(distance * progress));
            if (n != segments) {
                point.add(right.clone().multiply(
                        ThreadLocalRandom.current().nextDouble(-0.32, 0.32)));
                point.add(0, ThreadLocalRandom.current().nextDouble(-0.18, 0.18), 0);
            }
            sparkLine(previous, point, 0.055, 2,
                    new Vector(0.015, 0.015, 0.015), 0.001, true);
            previous = point;
        }
        sparkLine(previous, endLoc, 0.055, 2, new Vector(0, 0, 0), 0.001, true);
    }

    private static void expandingRing(Particle p, Location loc, double radius, double step) {
        for (double angle = 0; angle < 360; angle += step) {
            draw0(p, loc, sphericalV(radius, angle, 0), 1);
        }
    }

    public static void expandingCloud(Location loc, double radius, double step) {
        expandingRing(Particle.CLOUD, loc, radius, step);
    }

    public static void expandingRod(Location loc, double radius, double step) {
        expandingRing(Particle.END_ROD, loc, radius, step);
    }

    // ==================================================================
    // Thunder Step (speed.sk:44, 527, 597)
    // ==================================================================
    private static boolean thunderPassable(Block b) {
        Material m = b.getType();
        if (m == Material.AIR) return true;
        if (m == Material.SHORT_GRASS || m == Material.TALL_GRASS
                || m == Material.FERN || m == Material.LARGE_FERN
                || m == Material.DEAD_BUSH || m == Material.SEAGRASS) {
            return true;
        }
        if (Tag.REPLACEABLE.isTagged(m)) return true;
        if (Tag.FLOWERS.isTagged(m)) return true;
        return b.isPassable();
    }

    private static boolean thunderSafeSpace(Location at) {
        World world = at.getWorld();
        if (world == null || at.getBlockY() < world.getMinHeight() || at.getBlockY() + 1 >= world.getMaxHeight()
                || !world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)
                || !world.getWorldBorder().isInside(at)) return false;
        Block feet = at.getBlock();
        Block head = feet.getRelative(0, 1, 0);
        return feet.getType() != Material.LAVA && head.getType() != Material.LAVA
                && thunderPassable(feet) && thunderPassable(head);
    }

    private static Location thunderDestinationDir(Player p, double dist, Vector dir) {
        Location start = p.getLocation();
        Location best = start.clone();
        Location c = start.clone();
        Vector step = dir.clone().multiply(0.5);
        double i = 0.5;
        while (i <= dist) {
            c.add(step);
            if (!thunderSafeSpace(c)) break;
            best = c.clone();
            i += 0.5;
        }
        return best;
    }

    private static Location thunderDestination(Player p, double dist) {
        Location flat = p.getLocation().clone();
        flat.setPitch(0);
        return thunderDestinationDir(p, dist, flat.getDirection());
    }

    private static void thunderBurst(Location l) {
        Location c = l.clone().add(0, 1, 0);
        draw(Particle.ELECTRIC_SPARK, c, 20, new Vector(0.3, 0.6, 0.3), 0.15);
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int i = 0; i < 4; i++) {
            Location point = l.clone().add(random.nextDouble(-0.5, 0.5), 0,
                    random.nextDouble(-0.5, 0.5));
            for (int j = 0; j < 9; j++) {
                point.add(random.nextDouble(-0.22, 0.22), 0.25, random.nextDouble(-0.22, 0.22));
                drawDust(point, 1, new Vector(), 1.3f, Color.fromRGB(254, 236, 40));
                drawDust(point, 1, new Vector(0.08, 0.08, 0.08), 0.9f, Color.fromRGB(200, 170, 30));
            }
        }
        drawDust(c, 14, new Vector(0.5, 0.7, 0.5), 1.6f, Color.fromRGB(196, 182, 255));
        drawDust(c, 10, new Vector(0.5, 0.7, 0.5), 1.4f, Color.fromRGB(245, 244, 255));
    }

    /** Updated right-click ability teleports behind the target rather than swapping them. */
    private static Location thunderBehind(Entity target) {
        Location targetLocation = target.getLocation();
        Location flat = targetLocation.clone();
        flat.setPitch(0);
        Vector facing = flat.getDirection();
        for (double distance = 1.6; distance > 0.2; distance -= 0.4) {
            Location candidate = targetLocation.clone().add(-facing.getX() * distance, 0, -facing.getZ() * distance);
            if (thunderSafeSpace(candidate)) {
                candidate.setYaw(targetLocation.getYaw());
                candidate.setPitch(0);
                return candidate;
            }
        }
        return null; // Do not fall back into an occupied or hazardous target location.
    }

    /** {@code thunderStep(l)} — speed.sk:610 (spherical cloud ring). */
    private static void thunderStep(Location l) {
        Location ll = l.clone().add(0, 1, 0);
        double y = ll.getYaw() - 90;
        double pitch = ll.getPitch();
        double angle = 0;
        while (angle < 360) {
            angle += 4;
            Vector v = sphericalV(0.1, y, pitch);
            Vector v2 = sphericalV(1.2, y, angle);
            rotateAround(v2, "x", pitch);
            rotateAround(v2, "z", pitch);
            rotateAround(v, "x", pitch);
            rotateAround(v, "z", pitch);
            // Skript "make 0 of cloud at (l ~ v) with offset v2 with extra 0.1"
            draw0(Particle.CLOUD, ll.clone().add(v), v2, 0.1);
        }
    }

    private static void thunderDoTeleport(Player p, Location dest, Location origin,
                                          boolean directionalKeys) {
        TerminalVelocityRules.TeleportOutcome outcome;
        try {
            boolean accepted = p.teleport(dest);
            Location actual = p.getLocation();
            boolean originWorld = actual.getWorld() != null && actual.getWorld().equals(origin.getWorld());
            boolean destinationWorld = actual.getWorld() != null && actual.getWorld().equals(dest.getWorld());
            outcome = TerminalVelocityRules.teleportOutcome(accepted, originWorld,
                    originWorld ? origin.distanceSquared(actual) : Double.NaN, destinationWorld,
                    destinationWorld ? dest.distanceSquared(actual) : Double.NaN);
        } catch (RuntimeException ex) {
            // The teleport could have moved the player before throwing; prevent a free retry.
            outcome = TerminalVelocityRules.TeleportOutcome.UNCERTAIN;
            plugin().getLogger().warning("Terminal Velocity teleport could not be confirmed: " + ex);
        }
        if (outcome == TerminalVelocityRules.TeleportOutcome.REJECTED) {
            try { msg(p, PREFIX + "<##FF686F>Terminal Velocity was blocked."); }
            catch (RuntimeException ex) { plugin().getLogger().warning("Terminal Velocity notification failed: " + ex); }
            return;
        }
        try {
            // Commit before cosmetics: rendering or notification failures must not grant free casts.
            Bliss.setDCooldown("Thunder::" + uk(p.getUniqueId()), TerminalVelocityRules.cooldownMillis(directionalKeys));
        } catch (RuntimeException ex) {
            plugin().getLogger().warning("Terminal Velocity cooldown could not be confirmed: " + ex);
            return;
        }
        if (outcome != TerminalVelocityRules.TeleportOutcome.CONFIRMED) {
            try { msg(p, PREFIX + "<##FF686F>Terminal Velocity was redirected or could not be confirmed; cooldown retained."); }
            catch (RuntimeException ex) { plugin().getLogger().warning("Terminal Velocity notification failed: " + ex); }
            return;
        }
        TerminalVelocityRules.effects(List.<Runnable>of(
                () -> p.setVelocity(new Vector(0, 0, 0)),
                () -> thunderBurst(origin), () -> thunderBurst(dest), () -> thunderStep(origin),
                () -> soundAt(p, "entity.breeze.death", 1f, 1.2f),
                () -> soundAt(p, "entity.warden.attack_impact", 1f, 1.4f),
                () -> msg(p, PREFIX + "<##FEFD17>You activated <##FF686F>Terminal Velocity")
        ), ex -> plugin().getLogger().warning("Terminal Velocity follow-up failed: " + ex));
    }

    /** Binding-vow entry point: shares the normal Terminal Velocity cooldown and effects. */
    public static void castVowTerminal(Player player) {
        String key = "Thunder::" + uk(player.getUniqueId());
        if (!Bliss.canUsePower(key)) {
            msg(player, PREFIX + "<##FF686F>Terminal Velocity is on cooldown for " + Bliss.getCooldownSeconds(key));
            return;
        }
        thunderSwap(player);
    }

    /** Right-click Terminal Velocity: move behind a target or forwards. */
    private static void thunderSwap(Player p) {
        Location origin = p.getLocation().clone();
        Entity target = p.getTargetEntity(5);
        Location destination = target != null ? thunderBehind(target) : thunderDestination(p, 6.5);
        if (destination == null || target == null && origin.distance(destination) < 1) {
            msg(p, PREFIX + "<##FF686F>Terminal Velocity has no room to teleport!");
            return;
        }
        thunderDoTeleport(p, destination, origin, false);
    }

    // ==================================================================
    // Double-tap keys Thunder Step (speed.sk:560)
    // ==================================================================
    static void thunderKeyPress(Player p, String key) {
        String uuid = uk(p.getUniqueId());
        if (!Boolean.TRUE.equals(Vars.get("thunderstep::keys::" + uuid))) return;
        String tapKey = "-thunderTap::" + uuid + "::" + key;
        Object last = tget(tapKey);
        if (last instanceof Long ms
                && System.currentTimeMillis() - ms < 300) {
            tdel(tapKey);
            thunderKeyStep(p, key);
            return;
        }
        tset(tapKey, System.currentTimeMillis());
    }

    static void thunderKeyStep(Player p, String key) {
        String uuid = uk(p.getUniqueId());
        if (Bliss.isDisabled(p)) return;
        ItemStack off = p.getInventory().getItemInOffHand();
        if (!Bliss.isWieldingGemOrGold(off, "speed")) return;
        if (!Bliss.gemNotBroken(off)) return;
        if (!Bliss.canUsePower("Thunder::" + uuid)) {
            int secs = Bliss.getCooldownSeconds("Thunder::" + uuid);
            msg(p, PREFIX + "<##FF686F>Terminal Velocity is on cooldown for " + secs);
            return;
        }
        Location loc1 = p.getLocation().clone();
        Location flat = loc1.clone();
        flat.setPitch(0);
        Vector f = flat.getDirection();
        double fx = f.getX();
        double fz = f.getZ();
        int fwd = 0;
        int side = 0;
        switch (key) {
            case "forward" -> fwd = 1;
            case "backward" -> fwd = -1;
            case "right" -> side = 1;
            default -> side = -1;
        }
        boolean heldLeft = ttrue("-thunderHeld::" + uuid + "::left");
        boolean heldRight = ttrue("-thunderHeld::" + uuid + "::right");
        boolean heldFwd = ttrue("-thunderHeld::" + uuid + "::forward");
        boolean heldBwd = ttrue("-thunderHeld::" + uuid + "::backward");
        if (key.equals("forward") || key.equals("backward")) {
            if (heldLeft) {
                if (!heldRight) side = -1;
            } else if (heldRight) {
                side = 1;
            }
        } else {
            if (heldFwd) {
                if (!heldBwd) fwd = 1;
            } else if (heldBwd) {
                fwd = -1;
            }
        }
        double dx = (fx * fwd) + ((-fz) * side);
        double dz = (fz * fwd) + (fx * side);
        Vector dir = Bliss.safeNormalize(new Vector(dx, 0, dz));
        if (dir.lengthSquared() <= 1.0e-12) return;
        Location dest = thunderDestinationDir(p, 6.5, dir);
        if (loc1.distance(dest) < 1) {
            msg(p, PREFIX + "<##FF686F>Terminal Velocity has no room to teleport!");
            return;
        }
        thunderDoTeleport(p, dest, loc1, true);
    }

    // ==================================================================
    // Blur — prime / strike / interrupt (speed.sk:10, 326, 447)
    // ==================================================================
    private static void applyBlurCooldown(Player p, int energy, boolean isGold) {
        String key = "Blur::" + uk(p.getUniqueId());
        if (isGold) {
            Bliss.blissSetCooldown(key, 90_000, p);
            return;
        }
        switch (energy) {
            case 1 -> Bliss.blissSetCooldown(key, 110_000, p);
            case 2 -> Bliss.blissSetCooldown(key, 105_000, p);
            case 3 -> Bliss.blissSetCooldown(key, 100_000, p);
            case 4 -> Bliss.blissSetCooldown(key, 95_000, p);
            default -> {
                if (energy > 4) Bliss.blissSetCooldown(key, 90_000, p);
                else Bliss.blissSetCooldown(key, 105_000, p);
            }
        }
    }

    /** Left-click prime — speed.sk:447. */
    private static void blurPrime(Player p) {
        if (Bliss.isDisabled(p)) return;
        ItemStack held = p.getInventory().getItemInMainHand();
        if (!Bliss.isWieldingGemOrGold(held, "speed")) return;
        if (Bliss.getTier(held) != 2) return;
        if (!Bliss.gemNotBroken(held)) return;
        primeBlur(p, Bliss.getEnergy(held), Bliss.isGoldGem(held), false);
    }

    /** Vow Blur has no held-gem requirement and shares the existing Blur state. */
    public static void castVowBlur(Player p) {
        primeBlur(p, 0, false, true);
    }

    private static void primeBlur(Player p, int energy, boolean gold, boolean notifyCooldown) {
        if (!Bliss.canUsePower("Blur::" + uk(p.getUniqueId()))) {
            if (notifyCooldown) msg(p, PREFIX + "<##FF686F>Blur is on cooldown for "
                    + Bliss.getCooldownSeconds("Blur::" + uk(p.getUniqueId())));
            return;
        }
        String blurKey = "-blur::" + uk(p.getUniqueId());
        if (ttrue(blurKey)) return;
        tset("-blurEnergy::" + uk(p.getUniqueId()), energy);
        tset("-blurGold::" + uk(p.getUniqueId()), gold);
        tset(blurKey, true);
        tlistAdd("-SpeedBlurPlayers", uk(p.getUniqueId()));
        tset("-blured::" + uk(p.getUniqueId()), 0);
        tset("-blurHits::" + uk(p.getUniqueId()), 0);
        tset("-blurTimeout::" + uk(p.getUniqueId()), 0);
        draw(Particle.ELECTRIC_SPARK, p.getLocation().add(0, 1, 0), 5,
                new Vector(0.5, 0.5, 0.5), 0.00001);
        msg(p, "<##FEFD17>Your next hit will inflict Blur!");
        later(100L, () -> {
            Object to = tget("-blurTimeout::" + uk(p.getUniqueId()));
            int timeout = to instanceof Number n ? n.intValue() : 0;
            if (timeout == 0) {
                tdel(blurKey);
                tlistRemove("-SpeedBlurPlayers", uk(p.getUniqueId()));
                tdel("-blured::" + uk(p.getUniqueId()));
                tdel("-blurHits::" + uk(p.getUniqueId()));
                tdel("-blurEnergy::" + uk(p.getUniqueId()));
                tdel("-blurGold::" + uk(p.getUniqueId()));
                tdel("-blurTimeout::" + uk(p.getUniqueId()));
                msg(p, "<##FEFD17>Blur Unredied, You took too long");
            }
        });
    }

    /** NPC strike chain — the per-direction loop with 5-tick waits (speed.sk:364). */
    private static void blurStrike(Player attacker, Player victim, List<Integer> dirs,
                                   int idx, String token) {
        String aKey = "-blur::" + uk(attacker.getUniqueId());
        if (idx >= dirs.size()) {
            blurPostLoop(attacker, victim, token);
            return;
        }
        int directionId = dirs.get(idx);
        Vector facing = victim.getLocation().getDirection();
        Location loc;
        switch (directionId) {
            case 1 -> loc = victim.getLocation().clone()
                    .add(facing.clone().multiply(1.45));
            case 3 -> loc = victim.getLocation().clone()
                    .add(facing.clone().multiply(1.45).rotateAroundY(-Math.PI / 2));
            case 5 -> loc = victim.getLocation().clone()
                    .add(facing.clone().multiply(-1.45));
            default -> loc = victim.getLocation().clone()
                    .add(facing.clone().multiply(1.45).rotateAroundY(Math.PI / 2));
        }
        loc.add(0, 1, 0);
        Location l1 = loc.clone();
        Location l2 = victim.getLocation().clone().add(0, 1, 0);
        blurLightningVisual(l1, l2);
        Vector direction = l2.toVector().subtract(l1.toVector());
        Vector unit = direction.lengthSquared() > 1.0e-9 ? direction.clone().normalize()
                : new Vector(0, 0, 1);
        double pit = Math.toDegrees(Math.asin(Math.max(-1, Math.min(1, -unit.getY()))));
        double yaw = Math.toDegrees(Math.atan2(-unit.getX(), unit.getZ()));
        loc.setPitch((float) pit);
        loc.setYaw((float) yaw);

        // prepare NPC
        Object npc;
        try {
            npc = npcFor(attacker, idx + 1);
        } catch (ReflectiveOperationException ex) {
            npc = null;
        }
        boolean invisibleAttacker = attacker.isInvisible();
        if (npc != null) {
            try {
                if (Npc.isSpawned(npc)) Npc.despawn(npc);
                Npc.prepareDisplay(npc, attacker, invisibleAttacker);
                Npc.spawn(npc, loc);
                tset("-blurNPC::" + uk(attacker.getUniqueId()), Npc.getId(npc));
                blurEquip(npc, attacker);
                Entity ent = Npc.entityOf(npc);
                if (ent != null) ent.setGravity(false);
            } catch (ReflectiveOperationException ignored) {
                // cosmetic only
            }
        }

        victim.damage(2.0, attacker); // "damage by 1 heart"
        victim.setNoDamageTicks(0);
        Vector kb = unit.clone().multiply(0.4);
        kb.setY(0.6);
        victim.setVelocity(victim.getVelocity().add(kb));
        soundAt(attacker, "item.trident.thunder", 0.5f, 1.5f);
        soundAt(attacker, "block.amethyst_cluster.break", 1.5f, 1.2f);

        final Object npcRef = npc;
        later(5L, () -> {
            if (npcRef != null) {
                try {
                    if (Npc.isSpawned(npcRef)) Npc.despawn(npcRef);
                } catch (ReflectiveOperationException ignored) {
                }
            }
            tdel("-blurNPC::" + uk(attacker.getUniqueId()));
            if (!ttrue(aKey)) return; // stop — blur was interrupted
            blurStrike(attacker, victim, dirs, idx + 1, token);
        });
    }

    private static void blurPostLoop(Player attacker, Player victim, String token) {
        String aKey = "-blur::" + uk(attacker.getUniqueId());
        String uuid = uk(attacker.getUniqueId());
        tdel("-Blurring");
        tdel("-blurVictim::" + uuid);
        tset("-BlurringIgniteFalse", false);
        later(5L, () -> {
            tdel("-Blurring::" + uk(victim.getUniqueId()));
            later(100L, () -> {
                Object to = tget("-blurTimeout::" + uuid);
                int current = to instanceof Number n ? n.intValue() : -1;
                if (String.valueOf(current).equals(token) && ttrue(aKey)) {
                    tdel(aKey);
                    tlistRemove("-SpeedBlurPlayers", uuid);
                    tdel("-blured::" + uuid);
                    if (Bliss.canUsePower("Blur::" + uuid)) {
                        int energy = 0;
                        Object e = tget("-blurEnergy::" + uuid);
                        if (e instanceof Number n) energy = n.intValue();
                        boolean gold = ttrue("-blurGold::" + uuid);
                        applyBlurCooldown(attacker, energy, gold);
                    }
                    tdel("-blurEnergy::" + uuid);
                    tdel("-blurGold::" + uuid);
                    tdel("-blurTimeout::" + uuid);
                }
            });
        });
    }

    /** The attack-damage handler body (speed.sk:326). */
    private static void blurOnAttack(EntityDamageByEntityEvent e) {
        if (e.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK) return;
        if (!(e.getDamager() instanceof Player attacker)) return;
        if (!(e.getEntity() instanceof Player victim)) return;
        if (Bliss.isDisabled(attacker)) return;
        String vKey = "-Blurring::" + uk(victim.getUniqueId());
        if (ttrue(vKey)) return;
        String aUuid = uk(attacker.getUniqueId());
        if (!Bliss.canUsePower("Blur::" + aUuid)) return;
        if (Bliss.isTrusted(attacker, victim)) {
            // trusted → cleanup path
            tdel("-Blurring");
            tdel(vKey);
            tset("-BlurringIgniteFalse", false);
            tdel("-blur::" + aUuid);
            tdel("-blurEnergy::" + aUuid);
            tdel("-blurGold::" + aUuid);
            return;
        }
        if (!ttrue("-blur::" + aUuid)) return;

        int hits = 0;
        Object h = tget("-blurHits::" + aUuid);
        if (h instanceof Number n) hits = n.intValue();
        hits++;
        tset("-blurHits::" + aUuid, hits);
        int timeout = 0;
        Object to = tget("-blurTimeout::" + aUuid);
        if (to instanceof Number n) timeout = n.intValue();
        timeout++;
        tset("-blurTimeout::" + aUuid, timeout);
        String token = String.valueOf(timeout);
        tset(vKey, true);
        tset("-blurVictim::" + aUuid, uk(victim.getUniqueId()));

        boolean attackerInvis = attacker.isInvisible();
        boolean victimInvis = victim.isInvisible();
        if (!attackerInvis) {
            msg(victim, PREFIX + "<##B8FFFB>You have been affected by <##FEFD17>Blur <##B8FFFB>by <##FEFD17>"
                    + attacker.getName());
        } else {
            msg(victim, PREFIX + "<##B8FFFB>You have been affected by <##FEFD17>Blur <##B8FFFB>by <##FEFD17>&k???");
        }
        if (!victimInvis) {
            msg(attacker, PREFIX + "<##B8FFFB>You have used <##FEFD17>Blur <##B8FFFB>on <##FEFD17>"
                    + victim.getName());
        } else {
            msg(attacker, PREFIX + "<##B8FFFB>You have used <##FEFD17>Blur <##B8FFFB>on <##FEFD17>&k???");
        }
        tset("-Blurring", aUuid);
        int blured = 0;
        Object b = tget("-blured::" + aUuid);
        if (b instanceof Number n) blured = n.intValue();
        tset("-blured::" + aUuid, blured + 1);

        if (!victim.isValid()) return;

        if (!attackerInvis) speedCacheBlurSkin(attacker);
        List<Integer> dirs = new ArrayList<>(List.of(1, 3, 5, 7));
        // Skript picks a random element and removes it each iteration
        List<Integer> ordered = new ArrayList<>();
        while (!dirs.isEmpty()) {
            ordered.add(dirs.remove(ThreadLocalRandom.current().nextInt(dirs.size())));
        }
        blurStrike(attacker, victim, ordered, 0, token);
    }

    /** Interrupt path — damage to the blur user (speed.sk:10). */
    private static void blurOnInterrupt(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player victim)) return;
        String vUuid = uk(victim.getUniqueId());
        if (!ttrue("-blur::" + vUuid)) return;
        speedHideBlurNPCs(victim);
        tdel("-blurNPC::" + vUuid);
        tdel("-Blurring");
        Object vic = tget("-blurVictim::" + vUuid);
        if (vic instanceof String vicId) {
            tdel("-Blurring::" + vicId);
        }
        tdel("-blurVictim::" + vUuid);
        tdel("-Blurring::" + vUuid);
        tdel("-Blurring");
        if (Bliss.canUsePower("Blur::" + vUuid)) {
            int energy = 0;
            Object en = tget("-blurEnergy::" + vUuid);
            if (en instanceof Number n) energy = n.intValue();
            boolean gold = ttrue("-blurGold::" + vUuid);
            applyBlurCooldown(victim, energy, gold);
        }
        tdel("-blur::" + vUuid);
        tlistRemove("-SpeedBlurPlayers", vUuid);
        tdel("-blured::" + vUuid);
        tdel("-blurHits::" + vUuid);
        tdel("-blurEnergy::" + vUuid);
        tdel("-blurGold::" + vUuid);
        tdel("-blurTimeout::" + vUuid);
        msg(victim, "<##FEFD17>🔮 <##FF686F>Blur was interrupted");
    }

    // ==================================================================
    // Citizens NPC pool (reflective)
    // ==================================================================
    private static Object npcFor(Player p, int index) throws ReflectiveOperationException {
        String uuid = uk(p.getUniqueId());
        Object pool = tget("-BlurNPCPool::" + uuid + "::" + index);
        if (pool instanceof Integer id) {
            Object npc = Npc.getById(id);
            if (npc != null) {
                Npc.configure(npc);
                return npc;
            }
        }
        Object storedId = tget("-BlurNPCId::" + uuid + "::" + index);
        if (storedId instanceof Integer id) {
            Object npc = Npc.getById(id);
            if (npc != null) {
                Npc.configure(npc);
                tset("-BlurNPCPool::" + uuid + "::" + index, Npc.getId(npc));
                speedApplyBlurNPCSkin(npc, p);
                return npc;
            }
        }
        speedPrepareBlurNPCs(p);
        Object again = tget("-BlurNPCPool::" + uuid + "::" + index);
        if (again instanceof Integer id2) {
            return Npc.getById(id2);
        }
        return null;
    }

    private static void blurEquip(Object npc, Player p) throws ReflectiveOperationException {
        Entity ent = Npc.entityOf(npc);
        if (!(ent instanceof LivingEntity le)) return;
        var eq = le.getEquipment();
        if (eq == null) return;
        eq.setHelmet(p.getInventory().getHelmet());
        eq.setChestplate(p.getInventory().getChestplate());
        eq.setLeggings(p.getInventory().getLeggings());
        eq.setBoots(p.getInventory().getBoots());
        eq.setItemInMainHand(p.getInventory().getItemInMainHand());
        eq.setItemInOffHand(p.getInventory().getItemInOffHand());
    }

    /** speed.sk:197 — cache the player's skin texture via SkinsRestorer (reflective). */
    private static void speedCacheBlurSkin(Player p) {
        String uuid = uk(p.getUniqueId());
        String[] tex = Skins.skinOf(p);
        if (tex != null && tex[0] != null) {
            tset("-BlurSkinTexture::" + uuid, tex[0]);
            if (tex[1] != null) {
                tset("-BlurSkinSignature::" + uuid, tex[1]);
            } else {
                tdel("-BlurSkinSignature::" + uuid);
            }
        } else {
            tdel("-BlurSkinTexture::" + uuid);
            tdel("-BlurSkinSignature::" + uuid);
        }
    }

    private static void speedApplyBlurNPCSkin(Object npc, Player p) {
        String uuid = uk(p.getUniqueId());
        Object texture = tget("-BlurSkinTexture::" + uuid);
        Object signature = tget("-BlurSkinSignature::" + uuid);
        try {
            if (texture instanceof String tex && signature instanceof String sig) {
                Npc.setSkinPersistent(npc, p.getName(), sig, tex);
            } else {
                Npc.setSkinName(npc, p.getName(), true);
            }
        } catch (ReflectiveOperationException ignored) {
        }
        tset("-BlurNPCSkinMode::" + uuid, "player");
    }

    /** speed.sk:216 — create/refresh the 4-NPC pool. */
    private static void speedPrepareBlurNPCs(Player p) {
        String uuid = uk(p.getUniqueId());
        List<Object> refresh = tlist("-BlurSkinRefreshPlayers");
        if (!refresh.contains(uuid)) {
            tlistAdd("-BlurSkinRefreshPlayers", uuid);
        }
        speedCacheBlurSkin(p);
        try {
            Npc.registry(); // named BlissBlur registry (creates on demand)
            for (int index = 1; index <= 4; index++) {
                Object pool = tget("-BlurNPCPool::" + uuid + "::" + index);
                Object npc = pool instanceof Integer id ? Npc.getById(id) : null;
                if (npc == null) {
                    Object storedId = tget("-BlurNPCId::" + uuid + "::" + index);
                    if (storedId instanceof Integer id) npc = Npc.getById(id);
                }
                if (npc == null) {
                    npc = Npc.create("__BlissBlur_" + uuid + "_" + index);
                }
                if (npc != null) {
                    Npc.configure(npc);
                    tset("-BlurNPCPool::" + uuid + "::" + index, Npc.getId(npc));
                    tset("-BlurNPCId::" + uuid + "::" + index, Npc.getId(npc));
                    speedApplyBlurNPCSkin(npc, p);
                }
            }
        } catch (ReflectiveOperationException ignored) {
            // Citizens absent — blur runs without NPC clones
        }
    }

    private static void speedPrepareBlurNPCDisplay(Object npc, Player p, boolean invisible) {
        String uuid = uk(p.getUniqueId());
        try {
            if (invisible) {
                Npc.setName(npc, "§k???");
                tset("-BlurNPCSkinMode::" + uuid, "mugm");
                String skinName = Npc.getSkinName(npc);
                if (!"Mugm_".equals(skinName)) {
                    Npc.setSkinName(npc, "Mugm_", true);
                }
            } else {
                Npc.setName(npc, p.getName());
                speedApplyBlurNPCSkin(npc, p);
            }
        } catch (ReflectiveOperationException ignored) {
        }
    }

    private static void speedRefreshBlurNPCSkins(Player p) {
        String uuid = uk(p.getUniqueId());
        if (!tisset("-BlurNPCPool::" + uuid + "::1")) return;
        Object oldTexture = tget("-BlurSkinTexture::" + uuid);
        Object oldSignature = tget("-BlurSkinSignature::" + uuid);
        speedCacheBlurSkin(p);
        boolean changed = false;
        if (!String.valueOf(oldTexture).equals(String.valueOf(tget("-BlurSkinTexture::" + uuid)))) {
            changed = true;
        } else if (!String.valueOf(oldSignature)
                .equals(String.valueOf(tget("-BlurSkinSignature::" + uuid)))) {
            changed = true;
        }
        for (int i = 1; i <= 4; i++) {
            Object pool = tget("-BlurNPCPool::" + uuid + "::" + i);
            if (!(pool instanceof Integer id)) continue;
            try {
                Object npc = Npc.getById(id);
                if (npc == null) continue;
                if (!Npc.isSpawned(npc)) {
                    if ("mugm".equals(tget("-BlurNPCSkinMode::" + uuid))) {
                        String skinName = Npc.getSkinName(npc);
                        if (!"Mugm_".equals(skinName)) {
                            Npc.setSkinName(npc, "Mugm_", true);
                        }
                    } else if (changed) {
                        speedApplyBlurNPCSkin(npc, p);
                    }
                }
            } catch (ReflectiveOperationException ignored) {
            }
        }
    }

    private static void speedHideBlurNPCs(Player p) {
        String uuid = uk(p.getUniqueId());
        for (int i = 1; i <= 4; i++) {
            Object pool = tget("-BlurNPCPool::" + uuid + "::" + i);
            if (!(pool instanceof Integer id)) continue;
            try {
                Object npc = Npc.getById(id);
                if (npc != null && Npc.isSpawned(npc)) Npc.despawn(npc);
            } catch (ReflectiveOperationException ignored) {
            }
        }
    }

    private static void speedDestroyBlurNPCs(Player p) {
        String uuid = uk(p.getUniqueId());
        tlistRemove("-BlurSkinRefreshPlayers", uuid);
        tdel("-BlurSkinTexture::" + uuid);
        tdel("-BlurSkinSignature::" + uuid);
        tdel("-BlurNPCSkinMode::" + uuid);
        for (int i = 1; i <= 4; i++) {
            Object pool = tget("-BlurNPCPool::" + uuid + "::" + i);
            if (pool instanceof Integer id) {
                try {
                    Object npc = Npc.getById(id);
                    if (npc != null) {
                        if (Npc.isSpawned(npc)) Npc.despawn(npc);
                        Npc.destroy(npc);
                    }
                } catch (ReflectiveOperationException ignored) {
                }
            }
        }
        tdel("-BlurNPCPool::" + uuid + "::*");
        tdel("-BlurNPCId::" + uuid + "::*");
    }

    // ==================================================================
    // Speedy Storm (speed.sk:795+)
    // ==================================================================
    private static int stormDuration(int stage) {
        if (stage >= 3) return 20;
        if (stage == 2) return 100;
        return 200;
    }

    private static void applySpeedStormPositive(Player p, int level) {
        int amp = Math.max(1, Math.min(3, level)) - 1;
        p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 6, amp));
    }

    private static void applySpeedStormNegative(Player p, int level) {
        int amp = Math.max(1, Math.min(3, level)) - 1;
        p.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 6, amp));
    }

    private static void speedStormEffects(Location loc, Player owner, int stage) {
        int effectLevel = Math.max(1, Math.min(3, stage));
        for (Player target : loc.getWorld().getNearbyPlayers(loc, 4.5)) {
            try { applyStormToPlayer(owner, target, effectLevel); }
            catch (RuntimeException ex) { plugin().getLogger().warning("Speed Storm target failed: " + ex); }
        }
    }

    private static void speedStormMaxEffects(Location loc, Player owner) {
        for (Player target : loc.getWorld().getNearbyPlayers(loc, 5)) {
            try { applyStormToPlayer(owner, target, 3); }
            catch (RuntimeException ex) { plugin().getLogger().warning("Speed Storm target failed: " + ex); }
        }
    }

    private static void applyStormToPlayer(Player owner, Player target, int level) {
        boolean friendly = target.equals(owner) || Bliss.isTrusted(owner, target);
        List<Runnable> effects = new ArrayList<>();
        effects.add(() -> {
            if (friendly) applySpeedStormPositive(target, level);
            else applySpeedStormNegative(target, level);
        });
        if (!friendly) effects.add(() -> target.setCooldown(Material.WIND_CHARGE, 50));
        effects.add(() -> {
            if (stormAttackModifiers != null) stormAttackModifiers.apply(target, level, friendly);
        });
        TerminalVelocityRules.effects(effects,
                ex -> plugin().getLogger().warning("Speed Storm target effect failed: " + ex));
    }

    private static UUID uuidOf(String s) {
        try {
            return UUID.fromString(s);
        } catch (IllegalArgumentException ex) {
            return new UUID(0, 0);
        }
    }

    /** {@code speedStormTryStack} — speed.sk:887. */
    private static boolean speedStormTryStack(Location loc, Player owner, int stage) {
        String ownerUuid = uk(owner.getUniqueId());
        int addedTime = stormDuration(stage);
        List<Object> ids = tlist("-SpeedStormIds::" + ownerUuid);
        for (Object o : ids) {
            int existingId;
            try {
                existingId = Integer.parseInt(String.valueOf(o));
            } catch (NumberFormatException ex) {
                continue;
            }
            Object el = tget("-SpeedStormLocation::" + ownerUuid + "::" + existingId);
            if (!(el instanceof Location existingLoc)) continue;
            if (!loc.getWorld().equals(existingLoc.getWorld())) continue;
            if (loc.distance(existingLoc) > 4.5) continue;
            int existingStage = 0;
            int timerKey = existingId;
            Object st = tget("-SpeedStormStage::" + ownerUuid + "::" + existingId);
            if (st instanceof Number n) existingStage = n.intValue();
            if (existingStage == 3 && stage < 3) {
                if (!ttrue("-SpeedStormStacked::" + ownerUuid + "::" + timerKey)) {
                    tset("-SpeedStormTimer::" + ownerUuid + "::" + timerKey, addedTime);
                    tset("-SpeedStormStacked::" + ownerUuid + "::" + timerKey, true);
                } else {
                    addStormTimer(ownerUuid, timerKey, addedTime);
                }
            } else {
                addStormTimer(ownerUuid, timerKey, addedTime);
            }
            return true;
        }
        return false;
    }

    private static void addStormTimer(String ownerUuid, int id, int add) {
        Object cur = tget("-SpeedStormTimer::" + ownerUuid + "::" + id);
        int v = cur instanceof Number n ? n.intValue() : 0;
        tset("-SpeedStormTimer::" + ownerUuid + "::" + id, v + add);
    }

    /** Remove only this storm's records; independent attempts avoid stranding later entries. */
    private static void cleanupStorm(String ownerUuid, Location loc, int stormId) {
        TerminalVelocityRules.effects(List.<Runnable>of(
                () -> tlistRemove("-CloudLocations::" + ownerUuid, loc.clone()),
                () -> tlistRemove("-SpeedStormIds::" + ownerUuid, stormId),
                () -> tdel("-SpeedStormLocation::" + ownerUuid + "::" + stormId),
                () -> tdel("-SpeedStormStage::" + ownerUuid + "::" + stormId),
                () -> tdel("-SpeedStormTimer::" + ownerUuid + "::" + stormId),
                () -> tdel("-SpeedStormStacked::" + ownerUuid + "::" + stormId)
        ), ex -> plugin().getLogger().warning("Speed Storm record cleanup failed: " + ex));
    }

    /** The source's opening and storm particles; visual failures do not stop its pulse timer. */
    private static void renderStormFrame(Location loc, int it, int maxLightning, boolean max) {
        if (it <= 5) {
            lightningLine(loc.clone().add(0, (it - 1) * 2.0, 0),
                    loc.clone().add(0, it * 2.0, 0), 1);
            return;
        }
        Location above = loc.clone().add(0, 10, 0);
        double spread = max ? 1.52 : 1.42;
        drawData(Particle.DUST_COLOR_TRANSITION, above, 8, new Vector(spread, .57, spread), 0,
                new Particle.DustTransition(Color.fromRGB(166, 152, 151), Color.fromRGB(224, 220, 220), 4f));
        drawData(Particle.DUST_COLOR_TRANSITION, above, 8, new Vector(spread, .57, spread), 0,
                new Particle.DustTransition(Color.fromRGB(237, 230, 230), Color.fromRGB(115, 108, 108), 4f));
        draw(Particle.ELECTRIC_SPARK, above, 15, new Vector(1.7, .68, 1.7), 0);
        draw(Particle.FALLING_WATER, above, 10, new Vector(1.42, 0, 1.42), 0);
        if ((it - 6) % 15 != 0) return;
        soundAt(loc.getWorld(), above, "entity.lightning_bolt.thunder", 3f, 1.3f);
        soundAt(loc.getWorld(), above, "item.trident.thunder", 1f, 1.1f);
        if (maxLightning > 1) {
            Vector v = new Vector(ThreadLocalRandom.current().nextDouble(1, 2),
                    ThreadLocalRandom.current().nextDouble(1, 2),
                    ThreadLocalRandom.current().nextDouble(1, 2)).normalize();
            v.multiply(ThreadLocalRandom.current().nextDouble(0, 1.66));
            v.setY(10);
            lightning(loc.clone().add(v), new Vector(0, -1, 0), true, 12);
            expandingRod(loc.clone().add(0, .2, 0), 1.1, 12);
        } else {
            lightning(loc.clone().add(0, 10, 0), new Vector(0, -1, 0), true, 12);
            expandingCloud(loc.clone().add(0, .2, 0), 1.1, 4.5);
        }
    }

    private static void stormOpening(Location loc) {
        World world = loc.getWorld();
        if (world == null || !world.isChunkLoaded(loc.getBlockX() >> 4, loc.getBlockZ() >> 4)) return;
        TerminalVelocityRules.effects(List.<Runnable>of(
                () -> expandingRod(loc.clone().add(0, .2, 0), 1.1, 12),
                () -> expandingCloud(loc.clone().add(0, .2, 0), 1.1, 4.5)
        ), ex -> plugin().getLogger().warning("Speed Storm opening visual failed: " + ex));
    }

    /** {@code cloud(...)} — normal timed storm; stacking remains source-compatible. */
    private static void cloud(Location loc, Player owner, int maxLightning, int stage) {
        if (speedStormTryStack(loc, owner, stage)) {
            try { soundAt(loc.getWorld(), loc, "block.amethyst_cluster.break", .6f, 1.4f); }
            catch (RuntimeException ex) { plugin().getLogger().warning("Speed Storm stack sound failed: " + ex); }
            return;
        }
        if (stormCloudSessions == null || !stormCloudSessions.hasCapacity()) {
            try { msg(owner, "<#FF8A8A>Too many storm clouds are active; this cloud was skipped."); }
            catch (RuntimeException ex) { plugin().getLogger().warning("Speed Storm capacity notice failed: " + ex); }
            return;
        }
        String ownerUuid = uk(owner.getUniqueId());
        Object n = tget("-SpeedStormNextId::" + ownerUuid);
        int stormId = (n instanceof Number num ? num.intValue() : 0) + 1;
        Runnable cleanup = () -> cleanupStorm(ownerUuid, loc, stormId);
        try {
            tset("-SpeedStormNextId::" + ownerUuid, stormId);
            tset("-SpeedStormLocation::" + ownerUuid + "::" + stormId, loc.clone());
            tset("-SpeedStormStage::" + ownerUuid + "::" + stormId, stage);
            tset("-SpeedStormTimer::" + ownerUuid + "::" + stormId, stormDuration(stage));
            tlistAdd("-SpeedStormIds::" + ownerUuid, stormId);
            tlistAdd("-CloudLocations::" + ownerUuid, loc.clone());
        } catch (RuntimeException ex) {
            cleanup.run();
            plugin().getLogger().warning("Speed Storm setup failed: " + ex);
            return;
        }
        final int[] iteration = {0};
        final boolean[] visuals = {true};
        boolean started = stormCloudSessions.start(owner, loc, () -> {
            Object t = tget("-SpeedStormTimer::" + ownerUuid + "::" + stormId);
            int timer = t instanceof Number num ? num.intValue() : 0;
            if (timer <= 0) return false;
            int it = ++iteration[0];
            if (it == 1 || it > 5 && it % 5 == 0) {
                try { speedStormEffects(loc, owner, stage); }
                catch (RuntimeException ex) { plugin().getLogger().warning("Speed Storm pulse failed: " + ex); }
            }
            if (visuals[0]) {
                try { renderStormFrame(loc, it, maxLightning, false); }
                catch (RuntimeException ex) {
                    visuals[0] = false;
                    plugin().getLogger().warning("Speed Storm cloud visuals stopped: " + ex);
                }
            }
            // Another event can stack or clear this storm during an effect callback.
            Object latest = tget("-SpeedStormTimer::" + ownerUuid + "::" + stormId);
            if (!(latest instanceof Number remaining)) return false;
            tset("-SpeedStormTimer::" + ownerUuid + "::" + stormId, remaining.intValue() - 1);
            return true;
        }, cleanup);
        if (started) stormOpening(loc);
    }

    /** {@code cloud2(...)} — max storm, bounded to 400 ticks. */
    private static void cloud2(Location loc, Player owner, int maxLightning) {
        if (stormCloudSessions == null || !stormCloudSessions.hasCapacity()) {
            try { msg(owner, "<#FF8A8A>Too many storm clouds are active; this cloud was skipped."); }
            catch (RuntimeException ex) { plugin().getLogger().warning("Speed Storm capacity notice failed: " + ex); }
            return;
        }
        String ownerUuid = uk(owner.getUniqueId());
        Runnable cleanup = () -> tlistRemove("-MaxCloudLocations::" + ownerUuid, loc.clone());
        try { tlistAdd("-MaxCloudLocations::" + ownerUuid, loc.clone()); }
        catch (RuntimeException ex) {
            cleanup.run();
            plugin().getLogger().warning("Max Speed Storm setup failed: " + ex);
            return;
        }
        final int[] iteration = {0};
        final boolean[] visuals = {true};
        boolean started = stormCloudSessions.start(owner, loc, () -> {
            int it = ++iteration[0];
            if (it == 1 || it > 5 && it % 5 == 0) {
                try { speedStormMaxEffects(loc, owner); }
                catch (RuntimeException ex) { plugin().getLogger().warning("Max Speed Storm pulse failed: " + ex); }
            }
            if (visuals[0]) {
                try { renderStormFrame(loc, it, maxLightning, true); }
                catch (RuntimeException ex) {
                    visuals[0] = false;
                    plugin().getLogger().warning("Max Speed Storm cloud visuals stopped: " + ex);
                }
            }
            return it < 400;
        }, cleanup);
        if (started) stormOpening(loc);
    }

    // ==================================================================
    // Snowball storm launcher (speed.sk:1030)
    // ==================================================================
    private static void launchStormSnowball(Player p) {
        if (Bliss.isDisabled(p)) return;
        ItemStack held = p.getInventory().getItemInMainHand();
        if (!Bliss.isWieldingGemOrGold(held, "speed")) return;
        Entity ray = p.getTargetEntity(5);
        if (ray != null) return; // bare-condition guard: only when no target entity
        if (Bliss.getTier(held) == 1) {
            msg(p, "<#FEFD17>🔺 <#FF8A8A>You need tier 2 gem to cast this skill!");
            return;
        }
        launchStorm(p);
    }

    /** Vow Storm shares charges and recharge with the normal Speed gem. */
    public static void castVowStorm(Player p) { launchStorm(p); }

    private static void launchStorm(Player p) {
        String uuid = uk(p.getUniqueId());
        if (!tisset("-Clouds::" + uuid)) {
            tset("-Clouds::" + uuid, 3);
        }
        int clouds = tget("-Clouds::" + uuid) instanceof Number n ? n.intValue() : 3;
        if (clouds <= 0) {
            msg(p, "<#FF8A8A>You dont have any clouds left!");
            return;
        }
        if (stormFlights == null || !stormFlights.hasCapacity()) {
            msg(p, "<#FF8A8A>Too many storm projectiles are active; try again shortly.");
            return;
        }
        int nowTick = Bukkit.getCurrentTick();
        Object lastCast = tget("-SpeedStormCastTick::" + uuid);
        if (lastCast instanceof Integer lt && nowTick - lt < 4) {
            return;
        }
        tset("-SpeedStormCastTick::" + uuid, nowTick);
        int stormStage = Math.max(1, Math.min(3, clouds));
        tset("-Clouds::" + uuid, clouds - 1);
        tlistAdd("-SpeedCloudRechargePlayers", uuid);

        try { stormFlights.launch(p, stormStage); }
        catch (RuntimeException ex) {
            // Spawn/setup may have partially succeeded; do not issue an automatic charge refund.
            plugin().getLogger().warning("Speed Storm projectile could not be started: " + ex);
            try { msg(p, "<#FF8A8A>Speed Storm could not start; the charge remains spent."); }
            catch (RuntimeException ignored) { }
            return;
        }
        TerminalVelocityRules.effects(List.<Runnable>of(
                () -> soundAt(p, "block.vault.open_shutter", 3f, 1.3f),
                () -> soundAt(p, "block.respawn_anchor.deplete", 1f, 1.1f)
        ), ex -> plugin().getLogger().warning("Speed Storm launch sound failed: " + ex));
    }

    /** Max Storm uses all three shared charges; a fresh player starts with three. */
    public static void castVowMaxStorm(Player p) {
        String uuid = uk(p.getUniqueId());
        if (!tisset("-Clouds::" + uuid)) tset("-Clouds::" + uuid, 3);
        int clouds = tget("-Clouds::" + uuid) instanceof Number n ? n.intValue() : 3;
        if (clouds != 3) {
            msg(p, "<#FF8A8A>You need to have max clouds!");
            return;
        }
        if (stormCloudSessions == null || !stormCloudSessions.hasCapacity()) {
            msg(p, "<#FF8A8A>Too many storm clouds are active; try again shortly.");
            return;
        }
        tset("-Clouds::" + uuid, 0);
        tlistAdd("-SpeedCloudRechargePlayers", uuid);
        cloud2(p.getLocation().clone(), p, 1);
    }

    private static void stormLand(Player p, Snowball ball, Location lastLoc, int stormStage) {
        Location land = ball.isValid() ? ball.getLocation() : lastLoc;
        TerminalVelocityRules.effects(List.<Runnable>of(
                () -> soundAt(land.getWorld(), land, "block.vault.open_shutter", 3f, 2f),
                () -> soundAt(land.getWorld(), land, "block.respawn_anchor.deplete", 1f, 2f)
        ), ex -> plugin().getLogger().warning("Speed Storm landing sound failed: " + ex));
        Location loc = lastLoc.clone();
        String uuid = uk(p.getUniqueId());
        List<Object> clouds = tlist("-CloudLocations::" + uuid);
        for (Object o : clouds) {
            if (!(o instanceof Location c)) continue;
            if (loc.getWorld() != null && loc.getWorld().equals(c.getWorld())
                    && loc.distance(c) < 5) {
                loc = c;
                break;
            }
        }
        cloud(loc, p, 1, stormStage);
    }

    // ==================================================================
    // Citizens / SkinsRestorer reflective bridges
    // ==================================================================
    static final class Npc {
        private static boolean warned;
        private static Object registry;

        static Object registry() throws ReflectiveOperationException {
            if (registry != null) return registry;
            Class<?> api = Class.forName("net.citizensnpcs.api.CitizensAPI");
            Method named = api.getMethod("getNamedNPCRegistry", String.class);
            Object reg = named.invoke(null, "BlissBlur");
            if (reg == null) {
                Method create = api.getMethod("createInMemoryNPCRegistry", String.class);
                reg = create.invoke(null, "BlissBlur");
            }
            registry = reg;
            return reg;
        }

        static Object create(String name) throws ReflectiveOperationException {
            Object reg = registry();
            Object npc = null;
            for (Method m : reg.getClass().getMethods()) {
                if (!m.getName().equals("createNPC")) continue;
                Class<?>[] params = m.getParameterTypes();
                try {
                    if (params.length == 2
                            && params[0] == EntityType.class
                            && params[1] == String.class) {
                        npc = m.invoke(reg, EntityType.PLAYER, name);
                    } else if (params.length == 3
                            && params[0].isEnum()
                            && params[1] == EntityType.class
                            && params[2] == String.class) {
                        @SuppressWarnings({"unchecked", "rawtypes"})
                        Object type = java.lang.Enum.valueOf(
                                (Class<Enum>) params[0].asSubclass(Enum.class), "HUMAN");
                        npc = m.invoke(reg, type, EntityType.PLAYER, name);
                    }
                } catch (ReflectiveOperationException ignored) {
                }
                if (npc != null) break;
            }
            if (npc == null) throw new NoSuchMethodException("createNPC");
            npc.getClass().getMethod("setProtected", boolean.class).invoke(npc, true);
            npc.getClass().getMethod("setFlyable", boolean.class).invoke(npc, true);
            npc.getClass().getMethod("setUseMinecraftAI", boolean.class).invoke(npc, false);
            Object nav = npc.getClass().getMethod("getNavigator").invoke(npc);
            nav.getClass().getMethod("setPaused", boolean.class).invoke(nav, true);
            return npc;
        }

        static void configure(Object npc) throws ReflectiveOperationException {
            npc.getClass().getMethod("setProtected", boolean.class).invoke(npc, true);
            npc.getClass().getMethod("setFlyable", boolean.class).invoke(npc, true);
            npc.getClass().getMethod("setUseMinecraftAI", boolean.class).invoke(npc, false);
            Object nav = npc.getClass().getMethod("getNavigator").invoke(npc);
            try {
                nav.getClass().getMethod("cancelNavigation").invoke(nav);
            } catch (NoSuchMethodException ignored) {
            }
            nav.getClass().getMethod("setPaused", boolean.class).invoke(nav, true);
        }

        static Object getById(int id) throws ReflectiveOperationException {
            Object reg = registry();
            return reg.getClass().getMethod("getById", int.class).invoke(reg, id);
        }

        static int getId(Object npc) throws ReflectiveOperationException {
            return (Integer) npc.getClass().getMethod("getId").invoke(npc);
        }

        static boolean isSpawned(Object npc) throws ReflectiveOperationException {
            return (Boolean) npc.getClass().getMethod("isSpawned").invoke(npc);
        }

        static void spawn(Object npc, Location loc) throws ReflectiveOperationException {
            npc.getClass().getMethod("spawn", Location.class).invoke(npc, loc);
        }

        static void despawn(Object npc) throws ReflectiveOperationException {
            npc.getClass().getMethod("despawn").invoke(npc);
        }

        static void destroy(Object npc) throws ReflectiveOperationException {
            npc.getClass().getMethod("destroy").invoke(npc);
        }

        static void setName(Object npc, String name) throws ReflectiveOperationException {
            npc.getClass().getMethod("setName", String.class).invoke(npc, name);
        }

        static Entity entityOf(Object npc) throws ReflectiveOperationException {
            Object e = npc.getClass().getMethod("getEntity").invoke(npc);
            return e instanceof Entity ent ? ent : null;
        }

        private static Object trait(Object npc) throws ReflectiveOperationException {
            Class<?> traitClass = Class.forName("net.citizensnpcs.trait.SkinTrait");
            try {
                return npc.getClass().getMethod("getOrAddTrait", Class.class)
                        .invoke(npc, traitClass);
            } catch (NoSuchMethodException ex) {
                npc.getClass().getMethod("addTrait", Class.class).invoke(npc, traitClass);
                return npc.getClass().getMethod("getTrait", Class.class).invoke(npc, traitClass);
            }
        }

        static void setSkinPersistent(Object npc, String name, String sig, String tex)
                throws ReflectiveOperationException {
            Object t = trait(npc);
            t.getClass().getMethod("setSkinPersistent", String.class, String.class, String.class)
                    .invoke(t, name, sig, tex);
        }

        static void setSkinName(Object npc, String name, boolean cache)
                throws ReflectiveOperationException {
            Object t = trait(npc);
            t.getClass().getMethod("setSkinName", String.class, boolean.class)
                    .invoke(t, name, cache);
        }

        static String getSkinName(Object npc) throws ReflectiveOperationException {
            Object t = trait(npc);
            Object v = t.getClass().getMethod("getSkinName").invoke(t);
            return v == null ? null : String.valueOf(v);
        }

        static void prepareDisplay(Object npc, Player p, boolean invisible)
                throws ReflectiveOperationException {
            speedPrepareBlurNPCDisplay(npc, p, invisible);
        }

        static void resetRegistry() throws ReflectiveOperationException {
            Object reg = registry();
            Method iterator = reg.getClass().getMethod("iterator");
            Object it = iterator.invoke(reg);
            Method hasNext = it.getClass().getMethod("hasNext");
            Method next = it.getClass().getMethod("next");
            List<Object> old = new ArrayList<>();
            while ((Boolean) hasNext.invoke(it)) {
                old.add(next.invoke(it));
            }
            for (Object npc : old) {
                try {
                    if (isSpawned(npc)) despawn(npc);
                    destroy(npc);
                } catch (ReflectiveOperationException ignored) {
                }
            }
        }

        static void cleanupLegacy() throws ReflectiveOperationException {
            Class<?> api = Class.forName("net.citizensnpcs.api.CitizensAPI");
            Object reg = api.getMethod("getNPCRegistry").invoke(null);
            Method iterator = reg.getClass().getMethod("iterator");
            Object it = iterator.invoke(reg);
            Method hasNext = it.getClass().getMethod("hasNext");
            Method next = it.getClass().getMethod("next");
            List<Object> legacy = new ArrayList<>();
            while ((Boolean) hasNext.invoke(it)) {
                Object npc = next.invoke(it);
                String name = String.valueOf(npc.getClass().getMethod("getName").invoke(npc));
                if (name.startsWith("__BlissBlur_")) legacy.add(npc);
            }
            for (Object npc : legacy) {
                try {
                    if (isSpawned(npc)) despawn(npc);
                    destroy(npc);
                } catch (ReflectiveOperationException ignored) {
                }
            }
        }

        static boolean available() {
            try {
                Class.forName("net.citizensnpcs.api.CitizensAPI");
                return true;
            } catch (ClassNotFoundException ex) {
                if (!warned) {
                    warned = true;
                    Bukkit.getLogger().warning("[BlissMP] Citizens not available; "
                            + "speed blur runs without NPC clones.");
                }
                return false;
            }
        }
    }

    static final class Skins {
        /** @return {texture, signature} or null. */
        static String[] skinOf(Player p) {
            try {
                Class<?> provider = Class.forName("net.skinsrestorer.api.SkinsRestorerProvider");
                Object api = provider.getMethod("get").invoke(null);
                Object storage = api.getClass().getMethod("getPlayerStorage").invoke(api);
                Object opt = storage.getClass()
                        .getMethod("getSkinOfPlayer", UUID.class)
                        .invoke(storage, p.getUniqueId());
                if (opt instanceof Optional<?> o && o.isPresent()) {
                    Object prop = o.get();
                    String value = String.valueOf(prop.getClass().getMethod("getValue").invoke(prop));
                    Object sigObj = null;
                    try {
                        sigObj = prop.getClass().getMethod("getSignature").invoke(prop);
                    } catch (NoSuchMethodException ignored) {
                    }
                    return new String[]{value, sigObj == null ? null : String.valueOf(sigObj)};
                }
            } catch (ReflectiveOperationException ignored) {
                // fall through to the player's own profile textures
            }
            var props = p.getPlayerProfile().getProperties();
            for (var prop : props) {
                if ("textures".equals(prop.getName())) {
                    return new String[]{prop.getValue(), prop.getSignature()};
                }
            }
            return null;
        }
    }

    // ==================================================================
    // Timers
    // ==================================================================
    private static int dolphinTick;
    private static SpeedStormFlights stormFlights;
    private static SpeedStormAttackModifiers stormAttackModifiers;
    private static SpeedStormCloudSessions stormCloudSessions;
    private Handler listener;
    private final List<org.bukkit.scheduler.BukkitTask> scheduledTasks = new ArrayList<>();

    private static void dolphinPulse(String id) {
        Player sp = Bukkit.getPlayer(uuidOf(id));
        if (sp == null || !sp.isOnline()) {
            tlistRemove("-SpeedDolphinPlayers", id);
            return;
        }
        if (Bliss.isDisabled(sp)) return;
        ItemStack off = sp.getInventory().getItemInOffHand();
        ItemStack held = sp.getInventory().getItemInMainHand();
        if (!(Bliss.isWieldingGemOrGold(off, "speed") && Bliss.gemNotBroken(off))
                && !(Bliss.isWieldingGemOrGold(held, "speed") && Bliss.gemNotBroken(held))) {
            tlistRemove("-SpeedDolphinPlayers", id);
            return;
        }
        ItemStack boots = sp.getInventory().getBoots();
        boolean depthStrider = boots != null && boots.containsEnchantment(org.bukkit.enchantments.Enchantment.DEPTH_STRIDER);
        if (!SpeedDolphinRules.eligible(sp.isSwimming(), depthStrider)) return;
        try {
            Location at = sp.getLocation().clone().add(0, .2, 0)
                    .subtract(sp.getLocation().getDirection().multiply(.5));
            World world = at.getWorld();
            if (world != null && world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4))
                world.spawnParticle(Particle.DUST, at, 1, 0, 0, 0, 0,
                        new Particle.DustOptions(Color.fromRGB(254, 253, 23), 1f), true);
        } catch (RuntimeException ex) { plugin().getLogger().warning("Speed dolphin particle failed: " + ex); }
        PotionEffect existing = sp.getPotionEffect(PotionEffectType.DOLPHINS_GRACE);
        if (existing == null || existing.getDuration() <= 15)
            sp.addPotionEffect(new PotionEffect(PotionEffectType.DOLPHINS_GRACE, 40, 0));
    }

    private void startTimers() {
        // every 1 tick — dolphin race pulse + blur particles
        scheduledTasks.add(new BukkitRunnable() {
            @Override public void run() {
                dolphinTick++;
                if (ttrue("-speed::dolphingrace") && SpeedDolphinRules.refreshIndex(dolphinTick)) {
                    // Hand/swap events observe the old inventory; reconciliation catches their final state,
                    // inventory edits, reloads and enabling the option while players are already online.
                    for (Player player : Bukkit.getOnlinePlayers()) {
                        try { Handler.dolphinListUpdate(player); }
                        catch (RuntimeException ex) { plugin().getLogger().warning("Speed dolphin index failed: " + ex); }
                    }
                }
                if (ttrue("-speed::dolphingrace") && dolphinTick % 2 == 0) {
                    for (Object o : tlist("-SpeedDolphinPlayers")) {
                        try { dolphinPulse(String.valueOf(o)); }
                        catch (RuntimeException ex) { plugin().getLogger().warning("Speed dolphin pulse failed: " + ex); }
                    }
                }
                // every tick blur particles
                List<Object> blurPlayers = tlist("-SpeedBlurPlayers");
                if (!blurPlayers.isEmpty()) {
                    for (Object o : blurPlayers) {
                        String id = String.valueOf(o);
                        Player bp = Bukkit.getPlayer(uuidOf(id));
                        if (bp == null || !bp.isOnline()) {
                            tlistRemove("-SpeedBlurPlayers", id);
                            continue;
                        }
                        if (ttrue("-blur::" + id)) {
                            Location at = bp.getLocation().clone().add(0, 1, 0);
                            drawDust(at, 1, new Vector(0.35, 0.45, 0.35), 1f,
                                    Color.fromRGB(254, 253, 23));
                            draw(Particle.ELECTRIC_SPARK, at, 1, new Vector(0.35, 0.45, 0.35), 0);
                        } else {
                            tlistRemove("-SpeedBlurPlayers", id);
                        }
                    }
                }
            }
        }.runTaskTimer(plugin(), 1L, 1L));

        // every 5 seconds — skin refresh
        scheduledTasks.add(new BukkitRunnable() {
            @Override public void run() {
                List<Object> refresh = tlist("-BlurSkinRefreshPlayers");
                if (refresh.isEmpty()) return;
                for (Object o : refresh) {
                    String id = String.valueOf(o);
                    Player rp = Bukkit.getPlayer(uuidOf(id));
                    if (rp != null && rp.isOnline()) {
                        speedRefreshBlurNPCSkins(rp);
                    } else {
                        tlistRemove("-BlurSkinRefreshPlayers", id);
                    }
                }
            }
        }.runTaskTimer(plugin(), 100L, 100L));

        // every 1 second — cloud recharge
        scheduledTasks.add(new BukkitRunnable() {
            @Override public void run() {
                List<Object> recharge = tlist("-SpeedCloudRechargePlayers");
                if (recharge.isEmpty()) return;
                for (Object o : recharge) {
                    String id = String.valueOf(o);
                    Player cp = Bukkit.getPlayer(uuidOf(id));
                    if (cp == null || !cp.isOnline()) {
                        tlistRemove("-SpeedCloudRechargePlayers", id);
                        continue;
                    }
                    if (!tisset("-Clouds::" + id)) {
                        tset("-Clouds::" + id, 3);
                    }
                    int clouds = tget("-Clouds::" + id) instanceof Number n ? n.intValue() : 3;
                    if (clouds < 3) {
                        if (!tisset("-CloudRecharge::" + id)) {
                            tset("-CloudRecharge::" + id, 20);
                        }
                        int rc = tget("-CloudRecharge::" + id) instanceof Number n ? n.intValue() : 20;
                        rc--;
                        tset("-CloudRecharge::" + id, rc);
                        if (rc <= 0) {
                            clouds++;
                            tset("-Clouds::" + id, clouds);
                            tset("-CloudRecharge::" + id, 20);
                            msg(cp, "<#FF8A8A>☁ You recharged a cloud! &7(" + clouds + "/3)");
                            if (clouds >= 3) {
                                tdel("-CloudRecharge::" + id);
                                tlistRemove("-SpeedCloudRechargePlayers", id);
                            }
                        }
                    } else {
                        tdel("-CloudRecharge::" + id);
                        tlistRemove("-SpeedCloudRechargePlayers", id);
                    }
                }
            }
        }.runTaskTimer(plugin(), 20L, 20L));
    }

    /** on load — speed.sk:502 */
    private static void onLoadInit() {
        tsetList("-BlurSkinRefreshPlayers", new ArrayList<>());
        if (!ttrue("-BlurLegacyRegistryCleanupDone")) {
            try {
                Npc.cleanupLegacy();
            } catch (ReflectiveOperationException ignored) {
            }
            tset("-BlurLegacyRegistryCleanupDone", true);
        }
        try {
            Npc.resetRegistry();
        } catch (ReflectiveOperationException ignored) {
        }
        for (Player p : Bukkit.getOnlinePlayers()) {
            String uuid = uk(p.getUniqueId());
            tdel("-BlurNPCPool::" + uuid + "::*");
            tdel("-BlurNPCId::" + uuid + "::*");
            tdel("-BlurNPCSkinMode::" + uuid);
            if (!tisset("-Clouds::" + uuid)) {
                tset("-Clouds::" + uuid, 3);
            }
            int clouds = tget("-Clouds::" + uuid) instanceof Number n ? n.intValue() : 3;
            if (clouds < 3) {
                tlistAdd("-SpeedCloudRechargePlayers", uuid);
            } else {
                tdel("-CloudRecharge::" + uuid);
                tlistRemove("-SpeedCloudRechargePlayers", uuid);
            }
        }
    }

    // ==================================================================
    // Commands
    // ==================================================================
    public static class ThunderRightClickCommand
            implements com.blissmp.commands.CommandManager.CommandHandler {
        @Override public boolean execute(CommandSender s, String label, String[] args) {
            if (!(s instanceof Player p)) return true;
            String uuid = uk(p.getUniqueId());
            String key = "thunderstep::rightclick::" + uuid;
            if (Boolean.FALSE.equals(Vars.get(key))) {
                Vars.set(key, true);
                msg(p, PREFIX + "<##B8FFFB>Terminal Velocity right-click <##FEFD17>enabled");
            } else {
                Vars.set(key, false);
                msg(p, PREFIX + "<##B8FFFB>Terminal Velocity right-click <##FF686F>disabled");
            }
            return true;
        }
    }

    public static class ThunderKeysCommand
            implements com.blissmp.commands.CommandManager.CommandHandler {
        @Override public boolean execute(CommandSender s, String label, String[] args) {
            if (!(s instanceof Player p)) return true;
            String uuid = uk(p.getUniqueId());
            String key = "thunderstep::keys::" + uuid;
            if (Boolean.TRUE.equals(Vars.get(key))) {
                Vars.set(key, false);
                msg(p, PREFIX + "<##B8FFFB>Terminal Velocity keys <##FF686F>disabled");
            } else {
                Vars.set(key, true);
                msg(p, PREFIX + "<##B8FFFB>Terminal Velocity keys <##FEFD17>enabled "
                        + "<##B8FFFB>- double-tap W, A, S or D (hold a second key for diagonals)");
            }
            return true;
        }
    }

    // ==================================================================
    // Feature wiring
    // ==================================================================
    @Override
    public String name() { return "speed"; }

    @Override
    public void enable(BlissMP p) {
        stormCloudSessions = new SpeedStormCloudSessions(p);
        stormCloudSessions.enable();
        stormAttackModifiers = new SpeedStormAttackModifiers(p);
        stormAttackModifiers.enable();
        stormFlights = new SpeedStormFlights(p, SpeedGemFeature::stormLand);
        stormFlights.enable();
        listener = new Handler();
        Bukkit.getPluginManager().registerEvents(listener, p);
        p.getCommands().register(new ThunderRightClickCommand(), "thundersteprightclick");
        p.getCommands().register(new ThunderKeysCommand(), "thunderstepkeys");
        Npc.available();
        startTimers();
        scheduledTasks.add(Bukkit.getScheduler().runTask(p, SpeedGemFeature::onLoadInit));
    }

    @Override
    public void disable() {
        if (stormCloudSessions != null) {
            stormCloudSessions.disable();
            stormCloudSessions = null;
        }
        if (stormAttackModifiers != null) {
            stormAttackModifiers.disable();
            stormAttackModifiers = null;
        }
        if (stormFlights != null) {
            stormFlights.disable();
            stormFlights = null;
        }
        if (listener != null) {
            listener.active = false;
            listener.pendingTerminal.clear();
            listener.pendingStorm.clear();
            listener.pendingMaxStorm.clear();
            HandlerList.unregisterAll(listener);
            listener = null;
        }
        for (org.bukkit.scheduler.BukkitTask t : scheduledTasks) {
            if (t != null && !t.isCancelled()) t.cancel();
        }
        scheduledTasks.clear();
    }

    // ==================================================================
    // Event handler
    // ==================================================================
    static final class Handler implements Listener {
        private boolean active = true;
        private final Map<UUID, Object> pendingTerminal = new HashMap<>();
        private final Map<UUID, Object> pendingStorm = new HashMap<>();
        private final Map<UUID, Object> pendingMaxStorm = new HashMap<>();

        // ---- on damage: lightning cancel + blur interrupt (speed.sk:3, 10)
        @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
        public void onDamage(EntityDamageEvent e) {
            if (e.getCause() == EntityDamageEvent.DamageCause.LIGHTNING) {
                if (Vars.isTempSet("-Blurring")) {
                    e.setCancelled(true);
                }
            }
            blurOnInterrupt(e);
        }

        // ---- on damage: attack → blur strike (speed.sk:326)
        @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
        public void onAttack(EntityDamageByEntityEvent e) {
            blurOnAttack(e);
        }

        // ---- on left click: prime blur (speed.sk:447)
        @EventHandler
        public void onLeftClick(PlayerInteractEvent e) {
            if (e.getHand() != EquipmentSlot.HAND) return;
            if (e.getAction() != Action.LEFT_CLICK_AIR
                    && e.getAction() != Action.LEFT_CLICK_BLOCK) return;
            blurPrime(e.getPlayer());
        }

        // ---- on right click: thunder step swap + storm snowball (speed.sk:44, 1030)
        @EventHandler
        public void onRightClick(PlayerInteractEvent e) {
            if (!Bliss.isPrimaryRightClick(e)) return;
            Player p = e.getPlayer();
            String uuid = uk(p.getUniqueId());

            // Wait for the interaction's other listeners before teleporting.
            if (!Boolean.FALSE.equals(Vars.get("thunderstep::rightclick::" + uuid)) && !Bliss.isDisabled(p)) {
                ItemStack item = p.getInventory().getItemInMainHand();
                ItemStack off = p.getInventory().getItemInOffHand();
                boolean weapon = Bliss.isSword(item) || Bliss.isAxe(item) || item.getType().isAir();
                if (weapon && Bliss.isWieldingGemOrGold(off, "speed") && Bliss.gemNotBroken(off))
                    queueTerminal(e, p, item, off);
            }

            // Storm uses the final interaction state too; max-storm intent wins regardless of event order.
            ItemStack held = p.getInventory().getItemInMainHand();
            if (Bliss.isWieldingGemOrGold(held, "speed")) queueStorm(e, p, held);
        }

        private void queueTerminal(PlayerInteractEvent event, Player player, ItemStack main, ItemStack off) {
            UUID id = player.getUniqueId();
            Object token = new Object();
            if (pendingTerminal.putIfAbsent(id, token) != null) return;
            try {
                UUID world = player.getWorld().getUID();
                int slot = player.getInventory().getHeldItemSlot();
                ItemStack mainSnapshot = main.clone(), offSnapshot = off.clone();
                boolean block = event.getAction() == Action.RIGHT_CLICK_BLOCK;
                boolean initialItemDenied = event.useItemInHand() == Event.Result.DENY;
                Bukkit.getScheduler().runTask(plugin(), () -> {
                    if (!pendingTerminal.remove(id, token)) return;
                    try {
                        if (!active || !player.isOnline() || player.isDead() || Bukkit.getPlayer(id) != player
                                || !player.getWorld().getUID().equals(world)
                                || player.getInventory().getHeldItemSlot() != slot
                                || !mainSnapshot.equals(player.getInventory().getItemInMainHand())
                                || !offSnapshot.equals(player.getInventory().getItemInOffHand())
                                || Boolean.FALSE.equals(Vars.get("thunderstep::rightclick::" + id))
                                || Bliss.isDisabled(player)
                                || !TerminalVelocityRules.clickAllowed(block, initialItemDenied,
                                event.useItemInHand() == Event.Result.DENY,
                                event.useInteractedBlock() == Event.Result.DENY)) return;
                        String key = "Thunder::" + id;
                        if (Bliss.canUsePower(key)) thunderSwap(player);
                        else msg(player, PREFIX + "<##FF686F>Terminal Velocity is on cooldown for " + Bliss.getCooldownSeconds(key));
                    } catch (RuntimeException ex) { plugin().getLogger().warning("Terminal Velocity deferred click failed: " + ex); }
                });
            } catch (RuntimeException ex) {
                pendingTerminal.remove(id, token);
                plugin().getLogger().warning("Terminal Velocity click could not be scheduled: " + ex);
            }
        }

        private boolean stormPlayerReady(Player player, UUID id, UUID world, int slot, ItemStack snapshot) {
            return SpeedStormClickRules.playerReady(active, player.isOnline(), !player.isDead(),
                    Bukkit.getPlayer(id) == player, player.getWorld().getUID().equals(world),
                    player.getInventory().getHeldItemSlot() == slot,
                    snapshot.equals(player.getInventory().getItemInMainHand()), Bliss.isDisabled(player));
        }

        private void queueStorm(PlayerInteractEvent event, Player player, ItemStack item) {
            UUID id = player.getUniqueId();
            Object token = new Object();
            if (pendingStorm.putIfAbsent(id, token) != null) return;
            try {
                UUID world = player.getWorld().getUID();
                int slot = player.getInventory().getHeldItemSlot(), clickTick = Bukkit.getCurrentTick();
                ItemStack snapshot = item.clone();
                boolean block = event.getAction() == Action.RIGHT_CLICK_BLOCK;
                boolean initialItemDenied = event.useItemInHand() == Event.Result.DENY;
                Bukkit.getScheduler().runTask(plugin(), () -> {
                    if (!pendingStorm.remove(id, token)) return;
                    try {
                        Object maxTick = tget("-SpeedMaxCloudTick::" + id);
                        if (maxTick instanceof Integer mt && mt == clickTick) return;
                        if (!stormPlayerReady(player, id, world, slot, snapshot)
                                || !TerminalVelocityRules.clickAllowed(block, initialItemDenied,
                                event.useItemInHand() == Event.Result.DENY,
                                event.useInteractedBlock() == Event.Result.DENY)) return;
                        launchStormSnowball(player);
                    } catch (RuntimeException ex) { plugin().getLogger().warning("Speed Storm deferred click failed: " + ex); }
                });
            } catch (RuntimeException ex) {
                pendingStorm.remove(id, token);
                plugin().getLogger().warning("Speed Storm click could not be scheduled: " + ex);
            }
        }

        private void queueMaxStorm(PlayerInteractEntityEvent event, Player player, ItemStack item) {
            UUID id = player.getUniqueId();
            Object token = new Object();
            if (pendingMaxStorm.putIfAbsent(id, token) != null) return;
            try {
                UUID world = player.getWorld().getUID();
                int slot = player.getInventory().getHeldItemSlot();
                ItemStack snapshot = item.clone();
                Entity target = event.getRightClicked();
                Bukkit.getScheduler().runTask(plugin(), () -> {
                    if (!pendingMaxStorm.remove(id, token)) return;
                    try {
                        if (!stormPlayerReady(player, id, world, slot, snapshot)
                                || !SpeedStormClickRules.targetReady(event.isCancelled(), target.isValid() && !target.isDead(),
                                target.getWorld().getUID().equals(world))
                                || !Bliss.isWieldingGemOrGold(snapshot, "speed")
                                || Bliss.getTier(snapshot) != 2 || !Bliss.gemNotBroken(snapshot)) return;
                        castVowMaxStorm(player);
                    } catch (RuntimeException ex) { plugin().getLogger().warning("Max Speed Storm deferred click failed: " + ex); }
                });
            } catch (RuntimeException ex) {
                pendingMaxStorm.remove(id, token);
                plugin().getLogger().warning("Max Speed Storm click could not be scheduled: " + ex);
            }
        }

        // ---- on right click on entity → max cloud (speed.sk:954)
        @EventHandler
        public void onRightClickEntity(PlayerInteractEntityEvent e) {
            if (e.getHand() != EquipmentSlot.HAND) return;
            Player p = e.getPlayer();
            String uuid = uk(p.getUniqueId());
            if (Bliss.isDisabled(p)) return;
            ItemStack held = p.getInventory().getItemInMainHand();
            if (!Bliss.isWieldingGemOrGold(held, "speed")) return;
            if (Bliss.getTier(held) != 2) return;
            if (!Bliss.gemNotBroken(held)) return;
            tset("-SpeedMaxCloudTick::" + uuid, Bukkit.getCurrentTick());
            if (!e.isCancelled()) queueMaxStorm(e, p, held);
        }

        // ---- on death (speed.sk:1124)
        @EventHandler
        public void onDeath(EntityDeathEvent e) {
            if (!(e.getEntity() instanceof Player victim)) return;
            speedHideBlurNPCs(victim);
            Object blurring = tget("-Blurring");
            if (blurring instanceof String attackerId) {
                if (tisset("-Blurring::" + uk(victim.getUniqueId()))) {
                    Player attacker = Bukkit.getPlayer(uuidOf(attackerId));
                    boolean victimInvis = victim.isInvisible();
                    boolean attackerInvis = attacker == null || attacker.isInvisible();
                    String aName = attacker != null ? attacker.getName() : "&k???";
                    if (!victimInvis) {
                        if (!attackerInvis) {
                            ((PlayerDeathEvent) e).deathMessage(Text.parse(victim.getName()
                                    + " couldn't keep up with " + aName));
                        } else {
                            ((PlayerDeathEvent) e).deathMessage(Text.parse(victim.getName()
                                    + " couldn't keep up with &k???"));
                        }
                    } else {
                        if (!attackerInvis) {
                            ((PlayerDeathEvent) e).deathMessage(Text.parse("&k??? &fcouldn't keep up with " + aName));
                        } else {
                            ((PlayerDeathEvent) e).deathMessage(Text.parse("&k??? &fcouldn't keep up with &k???"));
                        }
                    }
                }
            }
        }

        // ---- on join (speed.sk:517, 1153, 1230)
        @EventHandler
        public void onJoin(PlayerJoinEvent e) {
            Player p = e.getPlayer();
            String uuid = uk(p.getUniqueId());
            Vars.setTemp("-eatcooldown::" + uuid, false);
            tdel("-thunderHeld::" + uuid + "::*");
            tdel("-thunderTap::" + uuid + "::*");
            if (!tisset("-Clouds::" + uuid)) {
                tset("-Clouds::" + uuid, 3);
            }
            int clouds = tget("-Clouds::" + uuid) instanceof Number n ? n.intValue() : 3;
            if (clouds < 3) {
                tlistAdd("-SpeedCloudRechargePlayers", uuid);
            } else {
                tdel("-CloudRecharge::" + uuid);
                tlistRemove("-SpeedCloudRechargePlayers", uuid);
            }
            tdel("-MaxCloudLocations::" + uuid + "::*");
            tdel("-blur::" + uuid);
            tlistRemove("-SpeedBlurPlayers", uuid);
            tdel("-blurTriggered::" + uuid);
            tdel("-blured::" + uuid);
            tdel("-blurHits::" + uuid);
            tdel("-blurEnergy::" + uuid);
            tdel("-blurGold::" + uuid);
            tdel("-blurTimeout::" + uuid);
            tdel("-blurNPC::" + uuid);
            tdel("-blurVictim::" + uuid);
            tdel("-Blurring::" + uuid);
            if (tisset("-BlurNPCPool::" + uuid + "::1")) {
                tlistAdd("-BlurSkinRefreshPlayers", uuid);
            }
            // dolphin race join
            if (ttrue("-speed::dolphingrace")) {
                ItemStack off = p.getInventory().getItemInOffHand();
                ItemStack held = p.getInventory().getItemInMainHand();
                if (Bliss.isWieldingGemOrGold(off, "speed")
                        || Bliss.isWieldingGemOrGold(held, "speed")) {
                    tlistAdd("-SpeedDolphinPlayers", uuid);
                }
            }
        }

        // ---- on quit (speed.sk:496, 1207)
        @EventHandler
        public void onQuit(PlayerQuitEvent e) {
            Player p = e.getPlayer();
            pendingTerminal.remove(p.getUniqueId());
            pendingStorm.remove(p.getUniqueId());
            pendingMaxStorm.remove(p.getUniqueId());
            String uuid = uk(p.getUniqueId());
            speedHideBlurNPCs(p);
            tlistRemove("-BlurSkinRefreshPlayers", uuid);
            tdel("-thunderHeld::" + uuid + "::*");
            tdel("-thunderTap::" + uuid + "::*");
            tdel("-MaxCloudLocations::" + uuid + "::*");
            tdel("-blur::" + uuid);
            tdel("-blurTriggered::" + uuid);
            tdel("-blured::" + uuid);
            tdel("-blurHits::" + uuid);
            tdel("-blurEnergy::" + uuid);
            tdel("-blurGold::" + uuid);
            tdel("-blurTimeout::" + uuid);
            tdel("-blurNPC::" + uuid);
            tdel("-blurVictim::" + uuid);
            tdel("-Blurring::" + uuid);
        }

        // ---- movement-key double tap (speed.sk:575) via Paper PlayerInputEvent
        @EventHandler
        public void onPlayerInput(PlayerInputEvent e) {
            Player p = e.getPlayer();
            String uuid = uk(p.getUniqueId());
            if (!Boolean.TRUE.equals(Vars.get("thunderstep::keys::" + uuid))) {
                return;
            }
            Input in = e.getInput();
            handleThunderKey(p, uuid, "forward", in.isForward());
            handleThunderKey(p, uuid, "backward", in.isBackward());
            handleThunderKey(p, uuid, "left", in.isLeft());
            handleThunderKey(p, uuid, "right", in.isRight());
        }

        private void handleThunderKey(Player p, String uuid, String key, boolean down) {
            String heldKey = "-thunderHeld::" + uuid + "::" + key;
            if (down) {
                boolean wasHeld = ttrue(heldKey);
                tset(heldKey, true);
                if (!wasHeld) {
                    thunderKeyPress(p, key);
                }
            } else {
                tdel(heldKey);
            }
        }

        // ---- on player's held item change + swap hand (speed.sk:1239, 1253)
        @EventHandler
        public void onHeldItemChange(PlayerItemHeldEvent e) {
            dolphinListUpdate(e.getPlayer());
        }

        @EventHandler
        public void onSwapHand(PlayerSwapHandItemsEvent e) {
            dolphinListUpdate(e.getPlayer());
        }

        private static void dolphinListUpdate(Player p) {
            if (!ttrue("-speed::dolphingrace")) return;
            String uuid = uk(p.getUniqueId());
            ItemStack off = p.getInventory().getItemInOffHand();
            ItemStack held = p.getInventory().getItemInMainHand();
            boolean eligible = Bliss.isWieldingGemOrGold(off, "speed") && Bliss.gemNotBroken(off)
                    || Bliss.isWieldingGemOrGold(held, "speed") && Bliss.gemNotBroken(held);
            boolean listed = tlist("-SpeedDolphinPlayers").contains(uuid);
            if (eligible && !listed) tlistAdd("-SpeedDolphinPlayers", uuid);
            else if (!eligible && listed) tlistRemove("-SpeedDolphinPlayers", uuid);
        }

        // ---- on shoot: Terminal arrow logic (speed.sk:1218)
        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        public void onShoot(org.bukkit.event.entity.EntityShootBowEvent e) {
            if (!(e.getProjectile() instanceof Arrow arrow) || !(e.getEntity() instanceof Player shooter)) return;
            String uuid = uk(shooter.getUniqueId());
            if (!ttrue("-Terminal::" + uuid) || Bliss.isDisabled(shooter) || ttrue("-IWannaShoot::" + uuid)) return;
            UUID world = arrow.getWorld().getUID();
            try {
                // Preserve the actual arrow, bow properties and vanilla ammunition handling.
                // Wait for later listeners to cancel or replace the projectile before changing it.
                Bukkit.getScheduler().runTask(plugin(), () -> {
                    try {
                        if (!SpeedArrowRules.mayAccelerate(active, e.isCancelled(), e.getProjectile() == arrow,
                                arrow.isValid() && !arrow.isDead(), arrow.isInBlock(),
                                shooter.isOnline() && !shooter.isDead(),
                                world.equals(arrow.getWorld().getUID()) && world.equals(shooter.getWorld().getUID()))) return;
                        Vector velocity = arrow.getVelocity();
                        SpeedArrowRules.Motion motion = SpeedArrowRules.accelerate(velocity.getX(), velocity.getY(), velocity.getZ());
                        if (motion != null) arrow.setVelocity(new Vector(motion.x(), motion.y(), motion.z()));
                    } catch (RuntimeException ex) { plugin().getLogger().warning("Terminal arrow acceleration failed: " + ex); }
                });
            } catch (RuntimeException ex) { plugin().getLogger().warning("Terminal arrow acceleration could not be scheduled: " + ex); }
        }
    }
}
