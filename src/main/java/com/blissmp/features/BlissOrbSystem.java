package com.blissmp.features;

import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.util.Vector;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * The Bliss point orb, activation layout, orbiting particles, teleport
 * animation and gliding flight pipeline converted from
 * {@code Main system/bliss.sk} ({@code BlissDisplayOrb},
 * {@code activateBlissPoint}, {@code deactivateBlissPoint},
 * {@code BlissPointOrbit}, {@code teleportAnimation},
 * {@code generateLightning}, the {@code on jump} trigger and the
 * {@code every 1 tick} loop).
 *
 * <p>Skript's {@code cos}/{@code sin} take degrees; helpers here convert.
 * {@code {BlissPointEntity}} is persisted as the display's UUID string and
 * re-resolved each use. The unknown {@code expand(location ...)} statement in
 * {@code teleportAnimation} (no known Skript/addon effect) is dropped.</p>
 */
public final class BlissOrbSystem {

    private BlissOrbSystem() {
    }

    // ------------------------------------------------------------------
    // helpers
    // ------------------------------------------------------------------

    static double sinDeg(double degrees) {
        return Math.sin(Math.toRadians(degrees));
    }

    static double cosDeg(double degrees) {
        return Math.cos(Math.toRadians(degrees));
    }

    private static double num(Object v) {
        return v instanceof Number n ? n.doubleValue() : 0;
    }

    private static double rand(double min, double max) {
        return min + ThreadLocalRandom.current().nextDouble() * (max - min);
    }

    private static Entity resolveOrb() {
        Object v = Vars.get("BlissPointEntity");
        if (v instanceof Entity e) {
            return e;
        }
        if (v instanceof String s) {
            try {
                return Bukkit.getEntity(UUID.fromString(s));
            } catch (IllegalArgumentException ex) {
                return null;
            }
        }
        return null;
    }

    private static void setOrb(Entity e) {
        Vars.set("BlissPointEntity", e.getUniqueId().toString());
    }

    @SuppressWarnings("unchecked")
    private static List<Object> tempList(String key) {
        Object v = Vars.getTemp(key); // list keys (::*) resolve to their children
        return v instanceof List<?> list ? new ArrayList<>((List<Object>) list)
                : new ArrayList<>();
    }

    private static void setTempList(String key, List<Object> list) {
        Vars.setTemp(key, list);
    }

    private static void soundAt(Location loc, String key, float volume, float pitch) {
        if (loc == null || loc.getWorld() == null) {
            return;
        }
        var sound = net.kyori.adventure.sound.Sound.sound(
                Bliss.soundKey(key),
                net.kyori.adventure.sound.Sound.Source.MASTER, volume, pitch);
        World world = loc.getWorld();
        for (Player p : world.getPlayers()) {
            p.playSound(sound, loc.getX(), loc.getY(), loc.getZ());
        }
    }

    private static void dust(Location at, int r, int g, int b, double size) {
        World world = at.getWorld();
        if (world == null) {
            return;
        }
        world.spawnParticle(Particle.DUST, at, 1, 0, 0, 0, 0,
                new Particle.DustOptions(Color.fromRGB(r, g, b), (float) size));
    }

    // ------------------------------------------------------------------
    // BlissDisplayOrb / activate / deactivate
    // ------------------------------------------------------------------

    /** Skript: {@code BlissDisplayOrb(loc)} (dead code in the original; kept faithful). */
    public static void displayOrb(Location loc) {
        Location spawnAt = loc.clone().add(0, 8, 0);
        World world = spawnAt.getWorld();
        if (world == null) {
            return;
        }
        ItemStack paper = new ItemStack(org.bukkit.Material.PAPER);
        ItemMeta meta = paper.getItemMeta();
        if (meta != null) {
            Bliss.setCustomModelData(meta, 571);
            paper.setItemMeta(meta);
        }
        ItemDisplay display = world.spawn(spawnAt, ItemDisplay.class, e -> {
            e.setBillboard(Display.Billboard.CENTER);
            e.setItemStack(paper);
            e.setTransformation(new org.bukkit.util.Transformation(
                    new org.joml.Vector3f(0, 0, 0),
                    new org.joml.Quaternionf(0, 0, 0, 1),
                    new org.joml.Vector3f(8, 8, 8),
                    new org.joml.Quaternionf(0, 0, 0, 1)));
            e.setTeleportDuration(1);
        });
        setOrb(display);
    }

    /** Skript: {@code activateBlissPoint()}. */
    public static void activate() {
        Location pedestal = Vars.getLocation("PedestalLoc");
        if (pedestal == null || pedestal.getWorld() == null) {
            return;
        }
        Vars.set("BlissPointActive", false);
        Entity old = resolveOrb();
        if (old != null && old.isValid()) {
            old.remove();
        }
        Vars.delete("BlissPointEntity");
        World world = pedestal.getWorld();
        for (Entity e : world.getEntities()) {
            if (e.getType() != EntityType.ITEM_DISPLAY) {
                continue;
            }
            if (e.getScoreboardTags().contains("bliss_orb")
                    || e.getScoreboardTags().contains("blisspoint")) {
                e.remove();
            }
        }
        Location center = pedestal.clone();
        center.setX(Math.floor(center.getX()) + 0.5);
        center.setZ(Math.floor(center.getZ()) + 0.5);
        Location orbLoc = center.clone().add(0, 5.5, 0);
        Vars.set("BlissPointLoc", orbLoc);
        Vars.set("BlissPointCurrentLoc", orbLoc);
        Vars.setTemp("-BlissPointBobPhase", 0d);
        Vars.set("BlissPointBobHeight", 0.22d);
        Vars.set("BlissPointBobSpeed", 1.5d);
        Vars.set("BlissPointDetectionRadius", 2d);
        Vars.set("BlissPointDetectionRadiusSquared", 4d);
        Vars.set("BlissOrbitSpeed", 1.7d);
        for (int i = 1; i <= 8; i++) {
            Vars.setTemp("-BlissOrbitPhase::" + i, rand(0, 359));
            Vars.set("BlissOrbitDirection::" + i,
                    ThreadLocalRandom.current().nextInt(2) == 0 ? 1 : -1);
            Vars.set("BlissOrbitRadius::" + i, 4.7d);
            double yaw = rand(0, 359);
            double tilt = rand(28, 68);
            Vars.set("BlissOrbitPlaneYaw::" + i, yaw);
            Vars.set("BlissOrbitPlaneTilt::" + i, tilt);
            Vars.set("BlissOrbitCosYaw::" + i, cosDeg(yaw));
            Vars.set("BlissOrbitSinYaw::" + i, sinDeg(yaw));
            Vars.set("BlissOrbitCosTilt::" + i, cosDeg(tilt));
            Vars.set("BlissOrbitSinTilt::" + i, sinDeg(tilt));
        }
        double x = orbLoc.getX();
        double y = orbLoc.getY();
        double z = orbLoc.getZ();
        String dimension = "minecraft:overworld";
        switch (world.getEnvironment()) {
            case NETHER:
                dimension = "minecraft:the_nether";
                break;
            case THE_END:
                dimension = "minecraft:the_end";
                break;
            default:
                break;
        }
        // Skript escapes quotes by doubling them; the real command uses single quotes.
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(),
                "minecraft:execute in " + dimension + " positioned " + x + " " + y + " " + z
                        + " run summon minecraft:item_display ~ ~ ~ "
                        + "{Tags:[\"bliss_orb\",\"blisspoint\",\"bliss_orb_apply\"],"
                        + "item:{id:\"minecraft:paper\",count:1,components:"
                        + "{\"minecraft:item_model\":\"skyboxes:sky_2\","
                        + "\"minecraft:custom_model_data\":{colors:[8454143]}}},"
                        + "brightness:{sky:15,block:15},transformation:"
                        + "{translation:[0f,0f,0f],left_rotation:[0f,0f,0f,1f],"
                        + "right_rotation:[0f,0f,0f,1f],scale:[3f,3f,3f]}}");
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(),
                "minecraft:execute in " + dimension + " positioned " + x + " " + y + " " + z
                        + " run data merge entity "
                        + "@e[type=minecraft:item_display,tag=bliss_orb_apply,limit=1] "
                        + "{view_range:18.0f}");
        for (Entity e : world.getEntities()) {
            if (e.getType() == EntityType.ITEM_DISPLAY
                    && e.getScoreboardTags().contains("bliss_orb_apply")) {
                setOrb(e);
                e.removeScoreboardTag("bliss_orb_apply");
            }
        }
        Entity orb = resolveOrb();
        if (orb instanceof ItemDisplay itemDisplay) {
            itemDisplay.setTeleportDuration(2);
            itemDisplay.setInterpolationDuration(3);
        }
        Vars.set("BlissPointActive", true);
    }

    /** Skript: {@code deactivateBlissPoint()}. */
    public static void deactivate() {
        Entity orb = resolveOrb();
        if (orb != null && orb.isValid()) {
            orb.remove();
        }
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(),
                "minecraft:kill @e[type=minecraft:item_display,tag=bliss_orb]");
        Vars.delete("BlissPointEntity");
        Vars.delete("BlissPointLoc");
        Vars.delete("BlissPointCurrentLoc");
        Vars.delete("BlissPointBobPhase");
        Vars.delete("BlissPointBobHeight");
        Vars.delete("BlissPointBobSpeed");
        Vars.delete("BlissPointDetectionRadius");
        Vars.delete("BlissPointDetectionRadiusSquared");
        Vars.delete("BlissPointActive");
        Vars.delete("BlissOrbitSpeed");
        for (int i = 1; i <= 8; i++) {
            Vars.delete("BlissOrbitPhase::" + i);
            Vars.delete("BlissOrbitDirection::" + i);
            Vars.delete("BlissOrbitRadius::" + i);
            Vars.delete("BlissOrbitPlaneYaw::" + i);
            Vars.delete("BlissOrbitPlaneTilt::" + i);
            Vars.delete("BlissOrbitCosYaw::" + i);
            Vars.delete("BlissOrbitSinYaw::" + i);
            Vars.delete("BlissOrbitCosTilt::" + i);
            Vars.delete("BlissOrbitSinTilt::" + i);
        }
        for (Object o : tempList("BlissPointGlidingPlayers::*")) {
            if (!(o instanceof Player glider)) {
                continue;
            }
            UUID id = glider.getUniqueId();
            if (glider.isOnline() && glider.isGliding()) {
                glider.setGliding(false);
            }
            Vars.set("noFallDamage::" + id, false);
            Vars.deleteTemp("BlissPointGliding::" + id);
            Vars.delete("BlissFlightAnimation::" + id);
            Vars.deleteTemp("BlissFlightLandedAt::" + id);
            Vars.deleteTemp("BlissTrailStart::" + id);
        }
        Vars.deleteTemp("BlissPointGlidingPlayers::*");
        Vars.deleteTemp("BlissPointJumpPending::*");
        Vars.deleteTemp("BlissPointJumpPendingPlayers::*");
    }

    // ------------------------------------------------------------------
    // orbit + animation
    // ------------------------------------------------------------------

    /** Skript: {@code BlissPointOrbit(loc)} — eight coloured dust particles. */
    public static void orbit(Location loc) {
        int[][] colors = {
                {50, 255, 120}, {255, 50, 50}, {180, 70, 255}, {255, 230, 60},
                {80, 190, 255}, {255, 90, 205}, {255, 130, 25}, {255, 255, 255}
        };
        for (int i = 1; i <= 8; i++) {
            double direction = num(Vars.get("BlissOrbitDirection::" + i));
            double phase = num(Vars.getTemp("-BlissOrbitPhase::" + i))
                    + direction * num(Vars.get("BlissOrbitSpeed"));
            if (phase >= 360) {
                phase -= 360;
            }
            if (phase < 0) {
                phase += 360;
            }
            Vars.setTemp("-BlissOrbitPhase::" + i, phase);
            double planeYaw = num(Vars.get("BlissOrbitPlaneYaw::" + i));
            double planeTilt = num(Vars.get("BlissOrbitPlaneTilt::" + i));
            double radius = num(Vars.get("BlissOrbitRadius::" + i));
            double cosYaw = num(Vars.get("BlissOrbitCosYaw::" + i));
            double sinYaw = num(Vars.get("BlissOrbitSinYaw::" + i));
            double cosTilt = num(Vars.get("BlissOrbitCosTilt::" + i));
            double sinTilt = num(Vars.get("BlissOrbitSinTilt::" + i));
            if (!Vars.isSet("BlissOrbitCosYaw::" + i)) {
                cosYaw = cosDeg(planeYaw);
                sinYaw = sinDeg(planeYaw);
                cosTilt = cosDeg(planeTilt);
                sinTilt = sinDeg(planeTilt);
                Vars.set("BlissOrbitCosYaw::" + i, cosYaw);
                Vars.set("BlissOrbitSinYaw::" + i, sinYaw);
                Vars.set("BlissOrbitCosTilt::" + i, cosTilt);
                Vars.set("BlissOrbitSinTilt::" + i, sinTilt);
            }
            double cosPhase = cosDeg(phase);
            double sinPhase = sinDeg(phase);
            double ox = radius * ((cosPhase * cosYaw) - (sinPhase * sinYaw * sinTilt));
            double oy = radius * sinPhase * cosTilt;
            double oz = radius * ((cosPhase * sinYaw) + (sinPhase * cosYaw * sinTilt));
            int[] c = colors[i - 1];
            Location at = loc.clone().add(ox, oy, oz);
            dust(at, c[0], c[1], c[2], 1.4);
        }
    }

    /** Skript: {@code teleportAnimation(p)}. */
    public static void teleportAnimation(Player p) {
        UUID id = p.getUniqueId();
        Vars.set("noFallDamage::" + id, true);
        p.setGliding(true);
        soundAt(p.getLocation(), "minecraft:entity.firework_rocket.twinkle", 1f, 1f);
        p.showTitle(Title.title(
                Text.mm("<#FFF04D><font:ult_effects:fullscreen_front>"),
                Component.empty(),
                Title.Times.times(Duration.ofMillis(100), Duration.ofMillis(200),
                        Duration.ofMillis(500))));
        // Skript: expand(location 0.1 blocks above p) — unknown effect, dropped.
        World world = p.getWorld();
        world.spawnParticle(Particle.LAVA, p.getLocation(), 25, 0.2, 0.2, 0.2, 0.1, null);
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        for (int i = 1; i <= 7; i++) {
            double rx = (i * 2) - 7;
            double ry = 6;
            double rz = rnd.nextDouble(-4, 5);
            Location end = p.getLocation().clone().add(rx, ry, rz);
            generateLightning(p.getLocation(), end);
        }
        p.showTitle(Title.title(
                Text.mm("<#FFE061><font:ult_effects:fullscreen_front>"),
                Component.empty(),
                Title.Times.times(Duration.ofMillis(100), Duration.ofMillis(500),
                        Duration.ofMillis(500))));
        Vars.set("BlissFlightAnimation::" + id, true);
        Vars.deleteTemp("BlissFlightLandedAt::" + id);
        List<Object> cleanup = tempList("BlissFlightCleanupPlayers::*");
        cleanup.removeIf(o -> o instanceof Player pl && pl.getUniqueId().equals(id));
        setTempList("BlissFlightCleanupPlayers::*", cleanup);
    }

    /** Skript: {@code generateLightning(start, end)} — recursive end-rod bolt. */
    public static void generateLightning(Location start, Location end) {
        generateLightning(start, end, 0);
    }

    private static void generateLightning(Location start, Location end, int depth) {
        if (!Bliss.sameWorld(start, end)) {
            return;
        }
        double distance = start.distance(end);
        World world = start.getWorld();
        if (distance <= 2 || depth >= 64) {
            Vector v = Bliss.safeNormalize(end.toVector().subtract(start.toVector())).multiply(0.25);
            if (v.lengthSquared() <= 1.0e-12) {
                return;
            }
            int steps = Math.min((int) Math.floor(distance / 0.25), 256);
            Location cur = start.clone();
            for (int i = 0; i < steps; i++) {
                cur.add(v);
                world.spawnParticle(Particle.END_ROD, cur, 1, 0, 0, 0, 0, null, true);
                world.spawnParticle(Particle.END_ROD, cur, 1, 0.1, 0, 0.1, 0, null, true);
            }
        } else {
            Vector unit = Bliss.safeNormalize(end.toVector().subtract(start.toVector()));
            if (unit.lengthSquared() <= 1.0e-12) {
                return;
            }
            Location mid = start.clone().add(unit);
            ThreadLocalRandom rnd = ThreadLocalRandom.current();
            Vector jitter = new Vector(rnd.nextDouble(-1, 2), rnd.nextDouble(-2, 2),
                    rnd.nextDouble(-1, 2));
            mid.add(jitter);
            Vector v2 = Bliss.safeNormalize(mid.toVector().subtract(start.toVector())).multiply(0.25);
            if (v2.lengthSquared() <= 1.0e-12) {
                generateLightning(mid, end, depth + 1);
                return;
            }
            int steps = Math.min((int) Math.floor(start.distance(mid) / 0.25), 64);
            Location cur = start.clone();
            for (int i = 0; i < steps; i++) {
                cur.add(v2);
                world.spawnParticle(Particle.END_ROD, cur, 1, 0, 0, 0, 0, null, true);
                world.spawnParticle(Particle.END_ROD, cur, 1, 0.1, 0, 0.1, 0, null, true);
            }
            generateLightning(mid, end, depth + 1);
        }
    }

    // ------------------------------------------------------------------
    // triggers
    // ------------------------------------------------------------------

    /** Skript: {@code on jump}. */
    public static void onJump(Player p) {
        if (!Boolean.TRUE.equals(Vars.get("BlissPointActive"))) {
            return;
        }
        Location pointLoc = Vars.getLocation("BlissPointCurrentLoc");
        if (pointLoc == null) {
            pointLoc = Vars.getLocation("BlissPointLoc");
        }
        if (pointLoc == null || pointLoc.getWorld() == null) {
            return;
        }
        if (p.getWorld() != pointLoc.getWorld()) {
            return;
        }
        double dx = p.getLocation().getX() - pointLoc.getX();
        double dz = p.getLocation().getZ() - pointLoc.getZ();
        double distanceSquared = dx * dx + dz * dz;
        if (distanceSquared > num(Vars.get("BlissPointDetectionRadiusSquared"))) {
            return;
        }
        UUID jumpId = p.getUniqueId();
        if (Vars.isTempSet("BlissPointJumpPending::" + jumpId)) {
            return;
        }
        Vars.setTemp("BlissPointJumpPending::" + jumpId, true);
        List<Object> pending = tempList("BlissPointJumpPendingPlayers::*");
        pending.add(p);
        setTempList("BlissPointJumpPendingPlayers::*", pending);
    }

    /** Skript: {@code on quit}. */
    public static void onQuit(Player p) {
        UUID id = p.getUniqueId();
        Vars.set("noFallDamage::" + id, false);
        Vars.delete("BlissFlightAnimation::" + id);
        Vars.deleteTemp("BlissFlightLandedAt::" + id);
        Vars.deleteTemp("BlissPointGliding::" + id);
        List<Object> cleanup = tempList("BlissFlightCleanupPlayers::*");
        cleanup.removeIf(o -> o instanceof Player pl && pl.getUniqueId().equals(id));
        setTempList("BlissFlightCleanupPlayers::*", cleanup);
        Vars.deleteTemp("BlissPointJumpPending::" + id);
        Vars.deleteTemp("BlissTrailStart::" + id);
        List<Object> gliding = tempList("BlissPointGlidingPlayers::*");
        gliding.removeIf(o -> o instanceof Player pl && pl.getUniqueId().equals(id));
        setTempList("BlissPointGlidingPlayers::*", gliding);
        List<Object> pending = tempList("BlissPointJumpPendingPlayers::*");
        pending.removeIf(o -> o instanceof Player pl && pl.getUniqueId().equals(id));
        setTempList("BlissPointJumpPendingPlayers::*", pending);
    }

    // ------------------------------------------------------------------
    // every-1-tick loop
    // ------------------------------------------------------------------

    /** Skript: {@code every 1 tick} — registered as a global repeating task. */
    public static void tick() {
        boolean active = Boolean.TRUE.equals(Vars.get("BlissPointActive"));
        if (active) {
            Location orbLoc = Vars.getLocation("BlissPointLoc");
            if (orbLoc != null) {
                double phase = num(Vars.getTemp("-BlissPointBobPhase"))
                        + num(Vars.get("BlissPointBobSpeed"));
                if (phase >= 360) {
                    phase -= 360;
                }
                Vars.setTemp("-BlissPointBobPhase", phase);
                Location bobLoc = orbLoc.clone();
                bobLoc.setY(bobLoc.getY()
                        + sinDeg(phase) * num(Vars.get("BlissPointBobHeight")));
                Entity orb = resolveOrb();
                if (orb != null && orb.isValid()) {
                    orb.teleport(bobLoc);
                }
                orbit(orbLoc);
                Location endLoc = orbLoc.clone().add(
                        rand(-0.6, 0.6), rand(-0.6, 0.6), rand(-0.6, 0.6));
                World world = endLoc.getWorld();
                if (world != null) {
                    world.spawnParticle(Particle.END_ROD, endLoc, 1, 0, 0, 0, 0.38, null);
                }
                tickPending(orbLoc);
                tickGliding();
            }
        } else if (Vars.isSet("BlissPointCurrentLoc")) {
            Vars.delete("BlissPointCurrentLoc");
        }
        tickCleanup();
    }

    private static void tickPending(Location orbLoc) {
        for (Object o : tempList("BlissPointJumpPendingPlayers::*")) {
            if (!(o instanceof Player candidate)) {
                continue;
            }
            UUID jumpId = candidate.getUniqueId();
            if (candidate.isOnline()
                    && candidate.getWorld() == orbLoc.getWorld()
                    && Boolean.TRUE.equals(Vars.getTemp("BlissPointJumpPending::" + jumpId))) {
                double dx = candidate.getLocation().getX() - orbLoc.getX();
                double dz = candidate.getLocation().getZ() - orbLoc.getZ();
                double distanceSquared = dx * dx + dz * dz;
                if (distanceSquared <= num(Vars.get("BlissPointDetectionRadiusSquared"))
                        && !Vars.isTempSet("BlissPointGliding::" + jumpId)) {
                    Location launch = candidate.getLocation().clone().add(0, 250, 0);
                    candidate.teleport(launch);
                    soundAt(candidate.getLocation(),
                            "entity.firework_rocket.large_blast", 1f, 1f);
                    candidate.setVelocity(new Vector(0, -0.1, 0));
                    candidate.setGliding(true);
                    Vars.setTemp("BlissPointGliding::" + jumpId, true);
                    List<Object> gliding = tempList("BlissPointGlidingPlayers::*");
                    gliding.add(candidate);
                    setTempList("BlissPointGlidingPlayers::*", gliding);
                    Vars.setTemp("BlissTrailStart::" + jumpId,
                            System.currentTimeMillis());
                    soundAt(candidate.getLocation(),
                            "block.respawn_anchor.deplete", 0.8f, 2f);
                    teleportAnimation(candidate);
                }
            }
            // Every branch of the original ends with these two statements.
            Vars.deleteTemp("BlissPointJumpPending::" + jumpId);
            List<Object> pending = tempList("BlissPointJumpPendingPlayers::*");
            pending.removeIf(x -> x instanceof Player pl && pl.getUniqueId().equals(jumpId));
            setTempList("BlissPointJumpPendingPlayers::*", pending);
        }
    }

    private static void tickGliding() {
        for (Object o : tempList("BlissPointGlidingPlayers::*")) {
            if (!(o instanceof Player gp)) {
                continue;
            }
            UUID id = gp.getUniqueId();
            if (gp.isOnline()) {
                if (Bliss.isOnGround(gp)) {
                    gp.setGliding(false);
                    Vars.deleteTemp("BlissPointGliding::" + id);
                    if (Boolean.TRUE.equals(Vars.get("BlissFlightAnimation::" + id))) {
                        Vars.delete("BlissFlightAnimation::" + id);
                        gp.showTitle(Title.title(Component.text(" "), Component.empty(),
                                Title.Times.times(Duration.ofMillis(100),
                                        Duration.ofMillis(100), Duration.ofMillis(500))));
                        Vars.setTemp("BlissFlightLandedAt::" + id, System.currentTimeMillis());
                        List<Object> cleanup = tempList("BlissFlightCleanupPlayers::*");
                        cleanup.add(gp);
                        setTempList("BlissFlightCleanupPlayers::*", cleanup);
                    }
                    List<Object> gliding = tempList("BlissPointGlidingPlayers::*");
                    gliding.removeIf(x -> x instanceof Player pl && pl.getUniqueId().equals(id));
                    setTempList("BlissPointGlidingPlayers::*", gliding);
                } else {
                    gp.setGliding(true);
                    if (Boolean.TRUE.equals(Vars.get("BlissFlightAnimation::" + id))) {
                        dust(gp.getLocation(), 255, 255, 255, 1);
                    }
                    Object trailStart = Vars.getTemp("BlissTrailStart::" + id);
                    if (trailStart != null) {
                        long start = trailStart instanceof Number n ? n.longValue() : 0;
                        if (System.currentTimeMillis() - start < 3000) {
                            dust(gp.getLocation(), 255, 255, 255, 1);
                        } else {
                            Vars.deleteTemp("BlissTrailStart::" + id);
                        }
                    }
                }
            } else {
                Vars.deleteTemp("BlissPointGliding::" + id);
                Vars.delete("BlissFlightAnimation::" + id);
                Vars.deleteTemp("BlissFlightLandedAt::" + id);
                Vars.deleteTemp("BlissTrailStart::" + id);
                Vars.delete("noFallDamage::" + id);
                List<Object> gliding = tempList("BlissPointGlidingPlayers::*");
                gliding.removeIf(x -> x instanceof Player pl && pl.getUniqueId().equals(id));
                setTempList("BlissPointGlidingPlayers::*", gliding);
            }
        }
    }

    private static void tickCleanup() {
        for (Object o : tempList("BlissFlightCleanupPlayers::*")) {
            if (!(o instanceof Player cp)) {
                continue;
            }
            UUID id = cp.getUniqueId();
            if (cp.isOnline()) {
                Object landedAt = Vars.getTemp("BlissFlightLandedAt::" + id);
                if (landedAt != null) {
                    long landed = landedAt instanceof Number n ? n.longValue() : 0;
                    if (System.currentTimeMillis() - landed >= 1000) {
                        Vars.set("noFallDamage::" + id, false);
                        Vars.deleteTemp("BlissFlightLandedAt::" + id);
                        List<Object> cleanup = tempList("BlissFlightCleanupPlayers::*");
                        cleanup.removeIf(x -> x instanceof Player pl
                                && pl.getUniqueId().equals(id));
                        setTempList("BlissFlightCleanupPlayers::*", cleanup);
                    }
                }
            } else {
                Vars.delete("noFallDamage::" + id);
                Vars.deleteTemp("BlissFlightLandedAt::" + id);
                List<Object> cleanup = tempList("BlissFlightCleanupPlayers::*");
                cleanup.removeIf(x -> x instanceof Player pl && pl.getUniqueId().equals(id));
                setTempList("BlissFlightCleanupPlayers::*", cleanup);
            }
        }
    }
}
