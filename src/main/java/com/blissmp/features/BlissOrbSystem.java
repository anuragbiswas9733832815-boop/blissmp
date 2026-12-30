package com.blissmp.features;

import com.blissmp.BlissMP;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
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

    private static final BlissOrbRecovery RECOVERY = new BlissOrbRecovery();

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

    // ------------------------------------------------------------------
    // Config + state helpers
    // ------------------------------------------------------------------

    public static boolean useResourcePackModel(FileConfiguration cfg) {
        return cfg != null && cfg.getBoolean("bliss-point.use-resource-pack-model", false);
    }

    public static double detectionRadius(FileConfiguration cfg) {
        if (cfg == null) {
            return 2.5d;
        }
        return Math.max(0.5d, cfg.getDouble("bliss-point.detection-radius", 2.5d));
    }

    public static double launchHeight(FileConfiguration cfg) {
        if (cfg == null) {
            return 250.0d;
        }
        return Math.max(10.0d, cfg.getDouble("bliss-point.launch-height", 250.0d));
    }

    private static FileConfiguration currentConfig() {
        BlissMP plugin = BlissMP.getInstance();
        return plugin != null ? plugin.getConfig() : null;
    }

    public static boolean isActive() {
        return Boolean.TRUE.equals(Vars.get("BlissPointActive"));
    }

    public static Location activeLocation() {
        return Vars.getLocation("BlissPointLoc");
    }

    public static boolean isGliding(Player player) {
        return player != null
                && Boolean.TRUE.equals(Vars.getTemp("BlissPointGliding::" + player.getUniqueId()));
    }

    public static boolean hasNoFallDamage(Player player) {
        if (player == null) {
            return false;
        }
        return isGliding(player)
                || Boolean.TRUE.equals(Vars.get("noFallDamage::" + player.getUniqueId()));
    }

    private static void removeTaggedOrbs() {
        for (World w : Bukkit.getWorlds()) {
            for (Entity e : w.getEntities()) {
                if (e.getType() != EntityType.ITEM_DISPLAY) {
                    continue;
                }
                if (e.getScoreboardTags().contains("bliss_orb")
                        || e.getScoreboardTags().contains("blisspoint")) {
                    e.remove();
                }
            }
        }
    }

    private static void initOrbitState() {
        Vars.setTemp("-BlissPointBobPhase", 0d);
        Vars.set("BlissPointBobHeight", 0.22d);
        Vars.set("BlissPointBobSpeed", 1.5d);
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
    }

    private static ItemDisplay spawnOrbEntity(Location orbLoc) {
        World world = orbLoc.getWorld();
        if (world == null) {
            return null;
        }
        if (!orbLoc.getChunk().isLoaded()) {
            orbLoc.getChunk().load();
        }
        FileConfiguration config = currentConfig();
        BlissOrbVisual.Style style = BlissOrbVisual.select(useResourcePackModel(config),
                config != null ? config.getString("bliss-point.resource-pack-style", "legacy") : "legacy");
        ItemStack stack;
        float scale;
        if (style == BlissOrbVisual.Style.VANILLA) {
            stack = new ItemStack(Material.NETHER_STAR);
            scale = 2.0f;
        } else {
            stack = new ItemStack(Material.PAPER);
            ItemMeta meta = stack.getItemMeta();
            if (meta != null) {
                if (style == BlissOrbVisual.Style.UPDATED_PACK) {
                    Bliss.setCustomModelData(meta, 571);
                } else {
                    meta.setItemModel(new NamespacedKey("skyboxes", "sky_2"));
                }
                stack.setItemMeta(meta);
            }
            scale = style == BlissOrbVisual.Style.UPDATED_PACK ? 8.0f : 3.0f;
        }
        ItemDisplay display = world.spawn(orbLoc, ItemDisplay.class, e -> {
            e.addScoreboardTag("bliss_orb");
            e.addScoreboardTag("blisspoint");
            if (style == BlissOrbVisual.Style.UPDATED_PACK) e.addScoreboardTag("orbtest");
            e.setBillboard(Display.Billboard.CENTER);
            e.setBrightness(new Display.Brightness(15, 15));
            e.setItemStack(stack);
            e.setTransformation(new Transformation(
                    new Vector3f(0f, 0f, 0f),
                    new Quaternionf(0f, 0f, 0f, 1f),
                    new Vector3f(scale, scale, scale),
                    new Quaternionf(0f, 0f, 0f, 1f)));
            e.setViewRange(18.0f);
            e.setTeleportDuration(style == BlissOrbVisual.Style.UPDATED_PACK ? 1 : 2);
            e.setInterpolationDuration(style == BlissOrbVisual.Style.UPDATED_PACK ? 2 : 3);
            e.setPersistent(true);
        });
        if (!display.isValid() || display.isDead()) return null;
        setOrb(display);
        return display;
    }

    private static ItemDisplay trySpawnOrb(Location location) {
        try {
            return spawnOrbEntity(location);
        } catch (RuntimeException ex) {
            Bukkit.getLogger().warning("[BlissMP] Could not spawn Bliss Point display: " + ex.getMessage());
            return null;
        }
    }

    /** Skript: {@code activateBlissPoint()} — spawns the launch orb above {@code PedestalLoc}. */
    public static boolean activate() {
        return activate(Vars.getLocation("PedestalLoc"));
    }

    /** Spawns and activates the Bliss Point launch orb 5.5 blocks above {@code baseLocation}. */
    public static boolean activate(Location baseLocation) {
        if (baseLocation == null || baseLocation.getWorld() == null) {
            return false;
        }
        RECOVERY.reset();
        Vars.set("BlissPointActive", false);
        Entity old = resolveOrb();
        if (old != null && old.isValid()) {
            old.remove();
        }
        Vars.delete("BlissPointEntity");
        removeTaggedOrbs();

        Location center = baseLocation.clone();
        center.setX(Math.floor(center.getX()) + 0.5);
        center.setZ(Math.floor(center.getZ()) + 0.5);
        center.setYaw(0f);
        center.setPitch(0f);
        Location orbLoc = center.clone().add(0, 5.5, 0);

        double radius = detectionRadius(currentConfig());
        Vars.set("BlissPointBaseLoc", center);
        Vars.set("BlissPointLoc", orbLoc);
        Vars.set("BlissPointCurrentLoc", orbLoc);
        Vars.set("BlissPointDetectionRadius", radius);
        Vars.set("BlissPointDetectionRadiusSquared", radius * radius);
        initOrbitState();

        ItemDisplay spawned = trySpawnOrb(orbLoc);
        if (spawned == null) {
            return false;
        }
        Vars.set("BlissPointActive", true);
        soundAt(orbLoc, "minecraft:block.beacon.activate", 1.2f, 1.2f);
        World world = orbLoc.getWorld();
        if (world != null) {
            world.spawnParticle(Particle.END_ROD, orbLoc, 30, 0.7, 0.7, 0.7, 0.12);
        }
        return true;
    }

    /** Skript: {@code deactivateBlissPoint()}. */
    public static void deactivate() {
        RECOVERY.reset();
        Location oldLoc = Vars.getLocation("BlissPointLoc");
        Entity orb = resolveOrb();
        if (orb != null && orb.isValid()) {
            orb.remove();
        }
        removeTaggedOrbs();
        if (oldLoc != null && oldLoc.getWorld() != null) {
            soundAt(oldLoc, "minecraft:block.beacon.deactivate", 1.0f, 1.0f);
        }
        Vars.delete("BlissPointEntity");
        Vars.delete("BlissPointBaseLoc");
        Vars.delete("BlissPointLoc");
        Vars.delete("BlissPointCurrentLoc");
        Vars.delete("BlissPointBobPhase");
        Vars.deleteTemp("-BlissPointBobPhase");
        Vars.delete("BlissPointBobHeight");
        Vars.delete("BlissPointBobSpeed");
        Vars.delete("BlissPointDetectionRadius");
        Vars.delete("BlissPointDetectionRadiusSquared");
        Vars.delete("BlissPointActive");
        Vars.delete("BlissOrbitSpeed");
        for (int i = 1; i <= 8; i++) {
            Vars.delete("BlissOrbitPhase::" + i);
            Vars.deleteTemp("-BlissOrbitPhase::" + i);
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
            Vars.deleteTemp("BlissPointGlidingStart::" + id);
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
        Entity orb = resolveOrb();
        if (orb == null || !orb.isValid() || orb.isDead()) return;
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
        double radius = detectionRadius(currentConfig());
        double radiusSq = radius * radius;
        double dx = p.getLocation().getX() - pointLoc.getX();
        double dz = p.getLocation().getZ() - pointLoc.getZ();
        double distanceSquared = dx * dx + dz * dz;
        double baseY = pointLoc.getY() - 5.5d;
        if (distanceSquared > radiusSq || Math.abs(p.getLocation().getY() - baseY) > 10.0d) {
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
        Vars.deleteTemp("BlissPointGlidingStart::" + id);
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
            if (orbLoc != null && orbLoc.getWorld() != null) {
                World world = orbLoc.getWorld();
                int chunkX = orbLoc.getBlockX() >> 4;
                int chunkZ = orbLoc.getBlockZ() >> 4;
                // Location#getChunk may load an absent chunk; query the world first.
                boolean ready = BlissOrbChunkRules.entitiesReady(world.isChunkLoaded(chunkX, chunkZ),
                        () -> world.getChunkAt(chunkX, chunkZ).isEntitiesLoaded());
                if (!ready) {
                    clearPendingJumps();
                    tickGliding();
                    tickCleanup();
                    return;
                }
                if (!Vars.isSet("BlissOrbitSpeed") || !Vars.isSet("BlissPointBobSpeed")) {
                    initOrbitState();
                }
                int phase = BlissOrbMotion.nextPhase((int) num(Vars.getTemp("-BlissPointBobPhase")));
                Vars.setTemp("-BlissPointBobPhase", phase);
                Location bobLoc = orbLoc.clone();
                bobLoc.setY(bobLoc.getY() + BlissOrbMotion.offset(phase));
                Entity orb = resolveOrb();
                if (orb == null || !orb.isValid() || orb.isDead()) {
                    if (RECOVERY.shouldAttempt()) orb = trySpawnOrb(bobLoc);
                }
                if (orb == null || !orb.isValid() || orb.isDead()) {
                    clearPendingJumps();
                    tickGliding();
                    tickCleanup();
                    return;
                }
                RECOVERY.reset();
                orb.teleport(bobLoc);
                orbit(bobLoc);
                // Core orb aura so the Bliss Point is vividly visible on all clients
                dust(bobLoc.clone().add(rand(-0.45, 0.45), rand(-0.45, 0.45), rand(-0.45, 0.45)),
                        128, 255, 255, 1.8);
                dust(bobLoc.clone().add(rand(-0.35, 0.35), rand(-0.35, 0.35), rand(-0.35, 0.35)),
                        255, 215, 115, 1.5);
                Location endLoc = bobLoc.clone().add(
                        rand(-0.6, 0.6), rand(-0.6, 0.6), rand(-0.6, 0.6));
                world.spawnParticle(Particle.END_ROD, endLoc, 1, 0, 0, 0, 0.12, null);

                // Subtle ground jump-pad ring directly underneath the orb
                double ringAngle = phase * 4.5;
                double ringR = Math.min(2.2, detectionRadius(currentConfig()));
                Location padPoint = orbLoc.clone().add(
                        cosDeg(ringAngle) * ringR, -5.35, sinDeg(ringAngle) * ringR);
                dust(padPoint, 255, 224, 97, 1.2);

                tickPending(orbLoc);
                tickGliding();
            }
        } else if (Vars.isSet("BlissPointCurrentLoc")) {
            Vars.delete("BlissPointCurrentLoc");
        }
        tickCleanup();
    }

    private static void clearPendingJumps() {
        Vars.deleteTemp("BlissPointJumpPending::*");
        Vars.deleteTemp("BlissPointJumpPendingPlayers::*");
    }

    private static void tickPending(Location orbLoc) {
        double radius = detectionRadius(currentConfig());
        double radiusSq = radius * radius;
        double lift = launchHeight(currentConfig());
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
                if (distanceSquared <= radiusSq
                        && !Vars.isTempSet("BlissPointGliding::" + jumpId)) {
                    tryLaunch(candidate, jumpId, lift);
                }
            }
            // Every branch of the original ends with these two statements.
            Vars.deleteTemp("BlissPointJumpPending::" + jumpId);
            List<Object> pending = tempList("BlissPointJumpPendingPlayers::*");
            pending.removeIf(x -> x instanceof Player pl && pl.getUniqueId().equals(jumpId));
            setTempList("BlissPointJumpPendingPlayers::*", pending);
        }
    }

    /** Begin flight only when a teleport reaches the requested destination. */
    private static void tryLaunch(Player candidate, UUID id, double lift) {
        Location origin = candidate.getLocation();
        Location launch = origin.clone();
        double maxY = candidate.getWorld().getMaxHeight() + 80.0d;
        launch.setY(Math.min(maxY, origin.getY() + lift));
        if (!BlissOrbLaunchRules.attemptedLift(origin.getY(), launch.getY())) return;
        boolean teleported = candidate.teleport(launch);
        Location actual = candidate.getLocation();
        boolean sameWorld = actual.getWorld() != null && actual.getWorld().equals(launch.getWorld());
        double error = sameWorld ? actual.distanceSquared(launch) : Double.NaN;
        if (!BlissOrbLaunchRules.accepted(teleported, candidate.isOnline(), !candidate.isDead(), sameWorld, error)) return;
        Vars.set("noFallDamage::" + id, true);
        Vars.setTemp("BlissPointGliding::" + id, true);
        Vars.setTemp("BlissPointGlidingStart::" + id, System.currentTimeMillis());
        soundAt(actual, "entity.firework_rocket.large_blast", 1f, 1f);
        candidate.setVelocity(new Vector(0, -0.1, 0));
        candidate.setGliding(true);
        List<Object> gliding = tempList("BlissPointGlidingPlayers::*");
        if (!gliding.contains(candidate)) gliding.add(candidate);
        setTempList("BlissPointGlidingPlayers::*", gliding);
        Vars.setTemp("BlissTrailStart::" + id, System.currentTimeMillis());
        soundAt(actual, "block.respawn_anchor.deplete", 0.8f, 2f);
        teleportAnimation(candidate);
    }

    private static void tickGliding() {
        long now = System.currentTimeMillis();
        for (Object o : tempList("BlissPointGlidingPlayers::*")) {
            if (!(o instanceof Player gp)) {
                continue;
            }
            UUID id = gp.getUniqueId();
            if (gp.isOnline()) {
                Object startObj = Vars.getTemp("BlissPointGlidingStart::" + id);
                long started = startObj instanceof Number n ? n.longValue() : 0L;
                boolean pastGrace = (now - started) >= 300L;
                if (pastGrace && (Bliss.isOnGround(gp) || gp.isInWater())) {
                    gp.setGliding(false);
                    Vars.deleteTemp("BlissPointGliding::" + id);
                    Vars.deleteTemp("BlissPointGlidingStart::" + id);
                    if (Boolean.TRUE.equals(Vars.get("BlissFlightAnimation::" + id))) {
                        Vars.delete("BlissFlightAnimation::" + id);
                        gp.showTitle(Title.title(Component.text(" "), Component.empty(),
                                Title.Times.times(Duration.ofMillis(100),
                                        Duration.ofMillis(100), Duration.ofMillis(500))));
                        Vars.setTemp("BlissFlightLandedAt::" + id, now);
                        List<Object> cleanup = tempList("BlissFlightCleanupPlayers::*");
                        cleanup.add(gp);
                        setTempList("BlissFlightCleanupPlayers::*", cleanup);
                    }
                    List<Object> gliding = tempList("BlissPointGlidingPlayers::*");
                    gliding.removeIf(x -> x instanceof Player pl && pl.getUniqueId().equals(id));
                    setTempList("BlissPointGlidingPlayers::*", gliding);
                } else {
                    if (!gp.isGliding()) {
                        gp.setGliding(true);
                    }
                    if (Boolean.TRUE.equals(Vars.get("BlissFlightAnimation::" + id))) {
                        dust(gp.getLocation(), 255, 255, 255, 1);
                    }
                    Object trailStart = Vars.getTemp("BlissTrailStart::" + id);
                    if (trailStart != null) {
                        long start = trailStart instanceof Number n ? n.longValue() : 0;
                        if (now - start < 3000) {
                            dust(gp.getLocation(), 255, 255, 255, 1);
                        } else {
                            Vars.deleteTemp("BlissTrailStart::" + id);
                        }
                    }
                }
            } else {
                Vars.deleteTemp("BlissPointGliding::" + id);
                Vars.deleteTemp("BlissPointGlidingStart::" + id);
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
