package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import com.blissmp.features.events.AdvancementsFeature;
import com.blissmp.features.particles.LineParticlesFeature;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.GameEvent;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityInteractEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerToggleFlightEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Conversion of {@code Gems/puff.sk} — the Puff gem: the tier2 Dash
 * (velocity launch, spiral dust, landing {@code PuffDashImpact} with the
 * {@code PuffBlockWave} ground ripple), Breezy Bash (melee lift + group
 * circle bash with per-player {@code particlelvl} dust), the Double Jump
 * flight-toggle skill, sculk/fall/trample guards, and the
 * {@code doublejumpfix} fly-mode enabler called from {@code bliss.sk}.
 *
 * <p>Skript quirks kept: the dash chain's two {@code wait}s in the airborne
 * branch make that path tick slower (recursive1/2-tick scheduling);
 * {@code loop-value-2} inside the nested wave loops is the inner index
 * (1-based), so the first entry resolves to {@code -1} and is skipped;
 * {@code sin/cos} take degrees; spherical yaw is Skript's wrapped yaw;
 * fall-damage advancement progress truncates the damage to int.</p>
 */
public final class PuffFeature implements Feature {

    private Listener listener;
    private final PuffGemDash gemDash = new PuffGemDash();
    private final PuffGemBash gemBash = new PuffGemBash();
    private final Set<BukkitTask> gemGroupBashTasks = new HashSet<>();

    @Override
    public String name() {
        return "Gems/puff.sk";
    }

    @Override
    public void enable(BlissMP plugin) {
        listener = new PuffListener();
        plugin.getServer().getPluginManager().registerEvents(listener, plugin);
        com.blissmp.features.BlissCoreFeature.registerDoubleJumpFix(
                PuffFeature::doubleJumpFix);
    }

    /** Vow abilities use the same skill and cooldown state as the Puff gem. */
    public void castVowDash(Player player) {
        if (!(listener instanceof PuffListener puff)) return;
        String key = "Dash::" + player.getUniqueId();
        if (!Bliss.canUsePower(key)) {
            send(player, "<#EFEFEF>🔮 &cDash is on cooldown for " + Bliss.getActionBarCooldown(key));
            return;
        }
        Bliss.blissSetCooldown(key, 45_000L, player);
        puff.startDashAbility(player);
    }

    public void castVowBash(Player player, Entity target) {
        if (!(listener instanceof PuffListener puff)) return;
        if (!(target instanceof Player victim) || victim.equals(player)) {
            send(player, "<#EFEFEF>🔮 &cLook at a player or bind Breezy Bash to a hit.");
            return;
        }
        String key = "BreezyBash::" + player.getUniqueId();
        if (!Bliss.canUsePower(key)) {
            send(player, "<#EFEFEF>🔮 &cBreezy Bash is on cooldown for " + Bliss.getActionBarCooldown(key));
            return;
        }
        puff.applyBash(player, victim, 10);
    }

    public void castVowGroupBash(Player player) {
        if (!(listener instanceof PuffListener puff)) return;
        String key = "BreezyBash::" + player.getUniqueId();
        if (!Bliss.canUsePower(key)) {
            send(player, "<#EFEFEF>🔮 &cBreezy Bash is on cooldown for " + Bliss.getActionBarCooldown(key));
            return;
        }
        Bliss.blissSetCooldown(key, 75_000L, player);
        puff.startGroupBash(player, 4);
    }

    private static final java.util.Set<BlockDisplay> ACTIVE_WAVE_DISPLAYS =
            java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static final java.util.Set<BukkitTask> ACTIVE_WAVE_TASKS =
            java.util.concurrent.ConcurrentHashMap.newKeySet();

    @Override
    public void disable() {
        com.blissmp.features.BlissCoreFeature.registerDoubleJumpFix(null);
        gemDash.clear();
        gemBash.clear();
        for (BukkitTask task : gemGroupBashTasks) task.cancel();
        gemGroupBashTasks.clear();
        for (BukkitTask t : ACTIVE_WAVE_TASKS) {
            if (!t.isCancelled()) {
                t.cancel();
            }
        }
        ACTIVE_WAVE_TASKS.clear();
        for (BlockDisplay bd : ACTIVE_WAVE_DISPLAYS) {
            if (bd != null && bd.isValid()) {
                bd.remove();
            }
        }
        ACTIVE_WAVE_DISPLAYS.clear();
        for (Player player : Bukkit.getOnlinePlayers()) {
            resetDoubleJumpFlight(player);
        }
        if (listener instanceof PuffListener puff) {
            puff.active = false;
            puff.pendingDashClicks.clear();
            puff.stopAllGemJumps();
        }
        if (listener != null) {
            HandlerList.unregisterAll(listener);
            listener = null;
        }
    }

    private static void resetDoubleJumpFlight(Player player) {
        if (player == null) {
            return;
        }
        UUID uuid = player.getUniqueId();
        boolean hadJump = isTrue(Vars.getTemp("-dj::" + uuid));
        Vars.deleteTemp("-dj::" + uuid);
        Vars.deleteTemp("-djArm::" + uuid);
        if (hadJump
                && player.getGameMode() != GameMode.CREATIVE
                && player.getGameMode() != GameMode.SPECTATOR) {
            player.setAllowFlight(false);
            player.setFlying(false);
        }
    }

    // ------------------------------------------------------------------
    // helpers (Bliss bridges)
    // ------------------------------------------------------------------

    private static int energyOf(ItemStack item) {
        Integer value = Bliss.getEnergy(item);
        return value == null ? 0 : value;
    }

    private static boolean isTrue(Object v) {
        return Boolean.TRUE.equals(v);
    }

    private static void send(Player player, String legacy) {
        player.sendMessage(Text.mm(legacy));
    }

    private static double degSin(double degrees) {
        return Math.sin(Math.toRadians(degrees));
    }

    private static double degCos(double degrees) {
        return Math.cos(Math.toRadians(degrees));
    }

    /**
     * Skript {@code spherical vector with radius, yaw, pitch} —
     * {@code fromSphericalCoordinates(r, fromSkriptYaw(yaw), pitch+90)}.
     */
    private static Vector spherical(double radius, double yawDeg,
                                    double pitchDeg) {
        double theta = Math.toRadians(yawDeg > 270
                ? yawDeg - 270 : yawDeg + 90);
        double phi = Math.toRadians(pitchDeg + 90);
        double sinPhi = Math.sin(phi);
        return new Vector(radius * sinPhi * Math.cos(theta),
                radius * Math.cos(phi),
                radius * sinPhi * Math.sin(theta));
    }

    /** {@code IsTrusted(attacker, entity)} — non-players are never trusted. */
    private static boolean isTrusted(Player attacker, Entity entity) {
        return entity instanceof Player victim
                && Bliss.isTrusted(attacker, victim);
    }

    private static void drawDust(Location at, org.bukkit.Color color,
                                 double ox, double oy,
                                 double oz, double extra, int count,
                                 double size, Player forWhom) {
        Particle.DustOptions dust = new Particle.DustOptions(
                color, (float) size);
        if (forWhom != null) {
            forWhom.spawnParticle(Particle.DUST, at, count, ox, oy, oz,
                    extra, dust);
        } else {
            at.getWorld().spawnParticle(Particle.DUST, at, count,
                    ox, oy, oz, extra, dust);
        }
    }

    private static void drawParticle(Particle particle, Location at,
                                     int count, double ox, double oy,
                                     double oz, double extra) {
        at.getWorld().spawnParticle(particle, at, count, ox, oy, oz, extra);
    }

    // ------------------------------------------------------------------
    // shared skill functions
    // ------------------------------------------------------------------

    /** {@code puffLine(attacker, victim)} — lives in line_particles. */
    public static void puffLine(Player attacker, Entity victim) {
        LineParticlesFeature.puffLine(attacker, victim);
    }

    /** {@code haspuff(p)} */
    private static boolean hasPuff(Player player) {
        return Bliss.isWieldingGemOrGold(
                player.getInventory().getItemInMainHand(), "puff")
                || Bliss.isWieldingGemOrGold(
                player.getInventory().getItemInOffHand(), "puff");
    }

    /** {@code setjumpstrength(player, item)} — gold and puff energy table. */
    private static Double setJumpStrength(Player player, ItemStack gem) {
        if (Bliss.isGoldGem(gem)) {
            return 1.0;
        }
        if ("puff".equals(Bliss.getGem(gem))) {
            return PuffDoubleJumpRules.strength(energyOf(gem));
        }
        return null;
    }

    /** Airborne arming with a bounded flight window; never take existing flight. */
    public static void doubleJumpFix(Player player) {
        if (!player.isOnline()) return;
        UUID id = player.getUniqueId();
        boolean armed = isTrue(Vars.getTemp("-dj::" + id));
        if (player.getGameMode() != GameMode.SURVIVAL || Bliss.isDisabled(player)
                || !hasPuff(player) || isTrue(Vars.getTemp("-DoubleJumping::" + id))) {
            if (armed) resetDoubleJumpFlight(player);
            return;
        }
        ItemStack gem = Bliss.isWieldingGemOrGold(player.getInventory().getItemInMainHand(), "puff")
                ? player.getInventory().getItemInMainHand() : player.getInventory().getItemInOffHand();
        if (!Bliss.gemNotBroken(gem) || energyOf(gem) == 0 || !Bliss.canUsePower("DoubleJump::" + id)) {
            if (armed) resetDoubleJumpFlight(player);
            return;
        }
        Object timestamp = Vars.getTemp("-djArm::" + id);
        if (armed && timestamp instanceof Number n && PuffDoubleJumpRules.expired(n.longValue(), System.currentTimeMillis())) {
            resetDoubleJumpFlight(player);
            Bliss.blissSetCooldown("DoubleJump::" + id, 5_000L, player);
            return;
        }
        if (Bliss.isOnGround(player)) {
            if (armed) resetDoubleJumpFlight(player);
            return;
        }
        if (armed || player.isInWater() || player.isFlying() || player.getAllowFlight()) return;
        player.setAllowFlight(true);
        Vars.setTemp("-dj::" + id, true);
        Vars.setTemp("-djArm::" + id, System.currentTimeMillis());
    }

    /** {@code PuffDashImpact(puffholder)} */
    private static void puffDashImpact(Player puffholder) {
        Vars.delete("dashattack::" + puffholder.getUniqueId());
        Vars.delete("dashairborne::" + puffholder.getUniqueId());
        Location land = puffholder.getLocation();
        expandHorizontalSlam(land);
        puffBlockWave(land);
        Location dirtAt = land.clone();
        dirtAt.getWorld().spawnParticle(Particle.BLOCK, dirtAt, 100,
                1.5, 10, 1.5, 0,
                org.bukkit.Material.DIRT.createBlockData());
        Location cloudAt = land.clone().add(0, 0.3, 0);
        drawParticle(Particle.CLOUD, cloudAt, 60, 1.2, 0.3, 1.2, 0.15);
        Location boomAt = land.clone().add(0, 0.5, 0);
        drawParticle(Particle.EXPLOSION, boomAt, 2, 1, 0.4, 1, 0);
        puffholder.playSound(puffholder.getLocation(),
                Sound.ENTITY_WITHER_BREAK_BLOCK, 1.0f, 1.0f);
        for (Entity loop : puffholder.getNearbyEntities(2.5, 2.5, 2.5)) {
            if (loop.equals(puffholder)) {
                continue;
            }
            if (isTrusted(puffholder, loop)) {
                send(puffholder,
                        "<##FFD773>🔮 &fYou cannot cast negative skills "
                                + "on allies!");
                continue;
            }
            loop.setVelocity(loop.getVelocity().add(
                    new Vector(0, 0.5, 0)));
            Vector direction = loop.getLocation().toVector()
                    .subtract(puffholder.getLocation().toVector());
            if (direction.lengthSquared() > 1.0e-6) {
                loop.setVelocity(loop.getVelocity().add(
                        direction.normalize().multiply(1)));
            }
            double randomDamage = ThreadLocalRandom.current()
                    .nextInt(2, 3 + 1);
            Bliss.tDamage(puffholder, loop, randomDamage, "bypass", 60);
        }
    }

    /**
     * {@code PuffBlockWave(center)} — up to80 surface blocks become display
     * entities that ripple outward in a sine wave, then pop.
     */
    private static void puffBlockWave(Location center) {
        double radius = 6;
        double waveSpeed = 0.6;
        double jumpHeight = 0.7;
        double waveWidth = 3.5;
        // ray trace straight down, ignoring passable blocks
        var ray = center.getWorld().rayTraceBlocks(center,
                new Vector(0, -1, 0), 3, FluidCollisionMode.NEVER, true);
        if (ray != null && ray.getHitBlock() != null) {
            center = ray.getHitBlock().getLocation();
        }
        Location centerFinal = center;
        List<BlockDisplay> ents = new ArrayList<>();
        List<Location> orig = new ArrayList<>();
        List<Double> dst = new ArrayList<>();
        int[] i = {0};
        int radiusInt = (int) radius;
        for (Block block : sphereBlocks(centerFinal, radiusInt)) {
            if (i[0] >= 80) {
                break;
            }
            Location bl = block.getLocation();
            double dy = bl.getY() - centerFinal.getY();
            if (dy < -2 || dy > 1) {
                continue;
            }
            if (!block.getType().isSolid()) {
                continue;
            }
            if (block.getRelative(0, 1, 0).getType().isSolid()) {
                continue;
            }
            i[0]++;
            final int idx = i[0];
            BlockDisplay be = bl.getWorld().spawn(bl, BlockDisplay.class,
                    display -> {
                        display.setPersistent(false);
                        display.setBlock(block.getBlockData());
                        display.setTransformation(new Transformation(
                                new org.joml.Vector3f(-0.5f, -0.5f,
                                        -0.5f),
                                new org.joml.AxisAngle4f(),
                                new org.joml.Vector3f(1, 1, 1),
                                new org.joml.AxisAngle4f()));
                        display.setTeleportDuration(0);
                        display.setInterpolationDuration(4);
                    });
            ents.add(be);
            ACTIVE_WAVE_DISPLAYS.add(be);
            orig.add(bl);
            dst.add(bl.distance(centerFinal));
        }
        centerFinal.getWorld().playSound(centerFinal,
                Sound.BLOCK_GRAVEL_BREAK, 2.0f, 0.5f);
        double[] t = {0};
        int steps = (int) Math.ceil(
                (radius + waveWidth) / waveSpeed) + 1;
        final int[] stepIndex = {0};
        final BukkitTask[] task = new BukkitTask[1];
        task[0] = Bukkit.getScheduler().runTaskTimer(BlissMP.getInstance(),
                () -> {
                    if (stepIndex[0] >= steps) {
                        task[0].cancel();
                        ACTIVE_WAVE_TASKS.remove(task[0]);
                        for (BlockDisplay display : ents) {
                            if (display != null && display.isValid()) {
                                display.remove();
                            }
                            if (display != null) {
                                ACTIVE_WAVE_DISPLAYS.remove(display);
                            }
                        }
                        return;
                    }
                    stepIndex[0]++;
                    t[0] += waveSpeed;
                    for (int idx = 0; idx < ents.size(); idx++) {
                        BlockDisplay be = ents.get(idx);
                        if (be == null || !be.isValid()) {
                            continue;
                        }
                        double d = dst.get(idx);
                        double diff = t[0] - d;
                        if (diff > 0) {
                            if (diff < waveWidth) {
                                double percent = diff / waveWidth;
                                double distFalloff = 1 - (d / radius);
                                double bounce = degSin(percent * 180)
                                        * jumpHeight * distFalloff;
                                Location o = orig.get(idx);
                                Location wl = new Location(o.getWorld(),
                                        o.getX(), o.getY() + bounce,
                                        o.getZ());
                                be.teleport(wl);
                            } else {
                                be.remove();
                                ACTIVE_WAVE_DISPLAYS.remove(be);
                                ents.set(idx, null);
                            }
                        }
                    }
                }, 1L, 1L);
        ACTIVE_WAVE_TASKS.add(task[0]);
    }

    /** Blocks in a cube filtered to a sphere of {@code radius}. */
    private static List<Block> sphereBlocks(Location center, int radius) {
        List<Block> blocks = new ArrayList<>();
        int cx = center.getBlockX();
        int cy = center.getBlockY();
        int cz = center.getBlockZ();
        double r2 = radius * (double) radius;
        for (int x = cx - radius; x <= cx + radius; x++) {
            for (int y = cy - radius; y <= cy + radius; y++) {
                for (int z = cz - radius; z <= cz + radius; z++) {
                    double dx = x + 0.5 - (cx + 0.5);
                    double dy = y + 0.5 - (cy + 0.5);
                    double dz = z + 0.5 - (cz + 0.5);
                    if (dx * dx + dy * dy + dz * dz <= r2) {
                        blocks.add(center.getWorld().getBlockAt(x, y, z));
                    }
                }
            }
        }
        return blocks;
    }

    /** {@code ExpandHorizontal(player)} — cloud ring at foot level. */
    private static void expandHorizontal(Player player) {
        Location l = player.getLocation().clone().add(0, -0.6, 0);
        double angle = 0;
        double step = 1;
        while (angle < 360) {
            angle += step;
            Vector v = spherical(0.1, angle, 0);
            Vector v2 = spherical(2.5, angle, 0);
            drawParticle(Particle.CLOUD, l, 0, v2.getX(), v2.getY(),
                    v2.getZ(), 0.1);
        }
    }

    /** {@code ExpandHorizontalSlam(l)} — identical ring, one at a time. */
    private static void expandHorizontalSlam(Location l) {
        Location loc = l.clone().add(0, -0.6, 0);
        double angle = 0;
        double step = 1;
        while (angle < 360) {
            angle += step;
            Vector v = spherical(0.1, angle, 0);
            Vector v2 = spherical(2.5, angle, 0);
            drawParticle(Particle.CLOUD, loc, 0, v2.getX(), v2.getY(),
                    v2.getZ(), 0.1);
        }
    }

    /** {@code ExpandVertical(player)} — kept for parity (unused here). */
    @SuppressWarnings("unused")
    private static void expandVertical(Player player) {
        Location l = player.getLocation().clone().add(0, 1, 0);
        double yaw = player.getYaw() - 90;
        double pitch = player.getPitch();
        double angle = 0;
        double step = 2;
        while (angle < 360) {
            angle += step;
            Vector v = spherical(0.1, yaw, pitch);
            Vector v2 = spherical(2.5, yaw, angle);
            // rotate both around x and z by pitch (Skript order)
            rotateAroundX(v2, pitch);
            rotateAroundZ(v2, pitch);
            rotateAroundX(v, pitch);
            rotateAroundZ(v, pitch);
            drawParticle(Particle.CLOUD, l, 0, v2.getX(), v2.getY(),
                    v2.getZ(), 0.1);
        }
    }

    private static void rotateAroundX(Vector vector, double degrees) {
        double rad = Math.toRadians(degrees);
        double y = vector.getY() * Math.cos(rad) - vector.getZ()
                * Math.sin(rad);
        double z = vector.getY() * Math.sin(rad) + vector.getZ()
                * Math.cos(rad);
        vector.setY(y);
        vector.setZ(z);
    }

    private static void rotateAroundZ(Vector vector, double degrees) {
        double rad = Math.toRadians(degrees);
        double x = vector.getX() * Math.cos(rad) - vector.getY()
                * Math.sin(rad);
        double y = vector.getX() * Math.sin(rad) + vector.getY()
                * Math.cos(rad);
        vector.setX(x);
        vector.setY(y);
    }

    /** {@code PuffCircle(s, p)} — the group-bash ring, per particle level. */
    private static void puffCircle(double s, Location p) {
        for (Player loop : Bukkit.getOnlinePlayers()) {
            Object level = Vars.get("particlelvl::"
                    + loop.getUniqueId());
            String lvl = level == null ? "" : String.valueOf(level);
            double spacing;
            boolean withSmoke;
            switch (lvl) {
                case "default" -> {
                    spacing = 0.1;
                    withSmoke = true;
                }
                case "less" -> {
                    spacing = 0.15;
                    withSmoke = false;
                }
                case "none" -> {
                    spacing = 0.5;
                    withSmoke = false;
                }
                default -> {
                    continue; // unset level draws nothing
                }
            }
            double circumference = 2 * Math.PI * s;
            int numParticles = (int) Math.floor(circumference / spacing);
            if (numParticles <= 0) {
                continue;
            }
            for (int value = 1; value <= numParticles; value++) {
                double angle = value * 360.0 / numParticles;
                Vector v = spherical(s, angle, 0);
                Location at = p.clone().add(v);
                drawDust(at, org.bukkit.Color.fromRGB(239, 239, 239),
                        0, 0, 0, 0, 1, 1, loop);
                if (withSmoke) {
                    loop.spawnParticle(Particle.SMOKE, at, 1, 0, 0, 0, 0);
                }
            }
        }
    }

    /** Gem rings use per-viewer density and isolate a failing viewer for this cast. */
    private static void puffGemCircle(double radius, Location center, Set<UUID> failedViewers) {
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            if (!viewer.getWorld().equals(center.getWorld()) || failedViewers.contains(viewer.getUniqueId())) continue;
            try {
                Object setting = Vars.get("particlelvl::" + viewer.getUniqueId());
                String level = setting == null ? "" : String.valueOf(setting);
                int count = PuffGroupParticleRules.count(radius, level);
                for (int i = 1; i <= count; i++) {
                    Location at = center.clone().add(spherical(radius, i * 360.0 / count, 0));
                    drawDust(at, org.bukkit.Color.fromRGB(239, 239, 239), 0, 0, 0, 0, 1, 1, viewer);
                    if (PuffGroupParticleRules.smoke(level)) {
                        viewer.spawnParticle(Particle.SMOKE, at, 1, 0, 0, 0, 0, null, true);
                    }
                }
            } catch (RuntimeException ex) {
                failedViewers.add(viewer.getUniqueId());
                BlissMP.getInstance().getLogger().warning("Puff group Bash particles stopped for viewer "
                        + viewer.getUniqueId() + ": " + ex.getMessage());
            }
        }
    }

    /** {@code PuffCirclelast(s, p)} — seven rings,0.3s apart. */
    private static void puffCircleLast(double s, Location p, PuffVisualGuard visuals, Set<UUID> failedViewers) {
        final int[] round = {0};
        final BukkitTask[] task = new BukkitTask[1];
        task[0] = Bukkit.getScheduler().runTaskTimer(BlissMP.getInstance(),
                () -> {
                    if (round[0] >= 7) {
                        task[0].cancel();
                        return;
                    }
                    round[0]++;
                    if (visuals == null) puffCircle(s, p);
                    else visuals.run(() -> puffGemCircle(s, p, failedViewers));
                }, 0L, 6L); //0.3 seconds
    }

    // ------------------------------------------------------------------
    // events
    // ------------------------------------------------------------------

    private final class PuffListener implements Listener {
        private final java.util.Map<UUID, Object> pendingDashClicks = new java.util.HashMap<>();
        private boolean active = true;
        private final java.util.Map<UUID, BukkitTask> gemJumpTrails = new java.util.HashMap<>();
        private final java.util.Map<UUID, BukkitTask> gemJumpArms = new java.util.HashMap<>();

        private void cancelJumpArm(UUID id) {
            BukkitTask task = gemJumpArms.remove(id);
            if (task != null) task.cancel();
        }

        @EventHandler(priority = org.bukkit.event.EventPriority.MONITOR, ignoreCancelled = true)
        public void onGemJump(com.destroystokyo.paper.event.player.PlayerJumpEvent event) {
            Player player = event.getPlayer();
            if (!hasPuff(player)) return;
            UUID id = player.getUniqueId();
            org.bukkit.World world = player.getWorld();
            cancelJumpArm(id);
            gemJumpArms.put(id, Bukkit.getScheduler().runTaskLater(BlissMP.getInstance(), () -> {
                gemJumpArms.remove(id);
                if (PuffDoubleJumpRules.shouldRecheckJump(player.isOnline(), !player.isDead(),
                        player.getWorld().equals(world))) doubleJumpFix(player);
            }, 1L));
        }

        private void finishGemJump(Player player) {
            UUID id = player.getUniqueId();
            BukkitTask task = gemJumpTrails.remove(id);
            if (task == null) return;
            task.cancel();
            Vars.deleteTemp("-DoubleJumping::" + id);
            String key = "DoubleJump::" + id;
            // Do not shorten a cooldown imposed by another ability or plugin.
            if (Bliss.isCooldownReady(key)) Bliss.blissSetCooldown(key, 5_000L, player);
        }

        private void stopAllGemJumps() {
            for (UUID id : Set.copyOf(gemJumpArms.keySet())) cancelJumpArm(id);
            for (UUID id : Set.copyOf(gemJumpTrails.keySet())) {
                Player player = Bukkit.getPlayer(id);
                if (player != null) finishGemJump(player);
                else {
                    BukkitTask task = gemJumpTrails.remove(id);
                    if (task != null) task.cancel();
                    Vars.deleteTemp("-DoubleJumping::" + id);
                }
            }
        }

        /** Sculk sensor tendrils / shriek cannot trigger with a puff gem. */
        @EventHandler
        public void onGameEvent(org.bukkit.event.world.GenericGameEvent
                                        event) {
            GameEvent type = event.getEvent();
            if (type != GameEvent.SCULK_SENSOR_TENDRILS_CLICKING
                    && type != GameEvent.SHRIEK) {
                return;
            }
            if (!(event.getEntity() instanceof Player player)) {
                return;
            }
            ItemStack held = player.getInventory().getItemInMainHand();
            ItemStack offhand = player.getInventory().getItemInOffHand();
            if (!Bliss.isWieldingGemOrGold(held, "puff")
                    && !Bliss.isWieldingGemOrGold(offhand, "puff")) {
                return;
            }
            if (energyOf(held) > 1 || energyOf(offhand) > 1) {
                event.setCancelled(true);
            }
        }

        /** Wait for other listeners before interpreting a gem Dash click. */
        @EventHandler
        public void onRightClick(PlayerInteractEvent event) {
            if (event.getHand() != org.bukkit.inventory.EquipmentSlot.HAND
                    || (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK)) return;
            Player player = event.getPlayer();
            if (Bliss.isDisabled(player)) return;
            ItemStack held = player.getInventory().getItemInMainHand();
            if (!Bliss.isWieldingGemOrGold(held, "puff")) return;
            UUID id = player.getUniqueId();
            Object token = new Object();
            if (pendingDashClicks.putIfAbsent(id, token) != null) return;
            try {
                UUID world = player.getWorld().getUID();
                int slot = player.getInventory().getHeldItemSlot();
                ItemStack snapshot = held.clone();
                boolean block = event.getAction() == Action.RIGHT_CLICK_BLOCK;
                boolean initiallyItemDenied = event.useItemInHand() == org.bukkit.event.Event.Result.DENY;
                Bukkit.getScheduler().runTask(BlissMP.getInstance(), () -> {
                    if (!pendingDashClicks.remove(id, token)) return;
                    try {
                        if (!PuffDashClickRules.playerReady(active, player.isOnline(), !player.isDead(),
                                Bukkit.getPlayer(id) == player, player.getWorld().getUID().equals(world),
                                player.getInventory().getHeldItemSlot() == slot,
                                snapshot.equals(player.getInventory().getItemInMainHand()), Bliss.isDisabled(player))
                                || !PuffDashClickRules.clickAllowed(block, initiallyItemDenied,
                                event.useItemInHand() == org.bukkit.event.Event.Result.DENY,
                                event.useInteractedBlock() == org.bukkit.event.Event.Result.DENY)) return;
                        castGemDash(player, snapshot);
                    } catch (RuntimeException ex) {
                        BlissMP.getInstance().getLogger().warning("Puff Dash deferred click failed: " + ex);
                    }
                });
            } catch (RuntimeException ex) {
                pendingDashClicks.remove(id, token);
                BlissMP.getInstance().getLogger().warning("Puff Dash click could not be scheduled: " + ex);
            }
        }

        private void castGemDash(Player player, ItemStack held) {
            // Updated Skript checks this before sending tier/cooldown messages.
            if (!Bliss.gemNotBroken(held)) return;
            if (Bliss.getTier(held) != 2) {
                send(player, "<#EFEFEF>🔺 <#ff8a8a>You need tier 2 gem "
                        + "to cast this skill!");
                return;
            }
            if (!Bliss.canUsePower("Dash::" + player.getUniqueId())) {
                String dash = Bliss.getActionBarCooldown(
                        "Dash::" + player.getUniqueId());
                send(player, "<#EFEFEF>🔮 &cYour &f⏫<##EFEFEF>Dash "
                        + "&cskill is on cooldown for <##EFEFEF>" + dash);
                return;
            }
            long cooldown = PuffGemDashRules.cooldownMillis(Bliss.getEnergy(held));
            if (cooldown == 0) return;
            Bliss.blissSetCooldown("Dash::" + player.getUniqueId(), cooldown, player);
            startDashAbility(player, true);
        }

        private void startDashAbility(Player player) { startDashAbility(player, false); }

        private void startDashAbility(Player player, boolean gem) {
            Vector vector = player.getEyeLocation().getDirection()
                    .multiply(1.8);
            Location blockAt = player.getLocation();
            if (player.getPitch() > -15 && blockAt.clone().add(0, -1, 0)
                    .getBlock().getType().isSolid()) {
                vector.setY(0.15);
            }
            player.setVelocity(vector);
            Vector facing = player.getLocation().getDirection();
            Vector horizontal = new Vector(facing.getX(), 0,
                    facing.getZ());
            if (horizontal.lengthSquared() > 0) {
                horizontal.normalize().multiply(1.48);
            }
            player.setVelocity(player.getVelocity().add(
                    new Vector(horizontal.getX(), 0.18,
                            horizontal.getZ())));
            if (gem) {
                try {
                    // Start the gameplay timer before optional sounds and chat.
                    gemDash.start(player, vector);
                } catch (RuntimeException ex) {
                    BlissMP.getInstance().getLogger().warning("Puff Dash timer failed for "
                            + player.getUniqueId() + ": " + ex);
                    try { send(player, "&cDash movement occurred, but its follow-up could not start."); }
                    catch (RuntimeException ignored) { }
                    return;
                }
                PuffDashEffects.run(List.of(
                        () -> player.playSound(player.getLocation(), "entity.happy_ghast.ridingambient", 1f, 1f),
                        () -> player.playSound(player.getLocation(), Sound.ENTITY_BREEZE_IDLE_AIR, 1f, 1f),
                        () -> player.playSound(player.getLocation(), "entity.happy_ghast.ridingambient", 1f, 1f),
                        () -> send(player, "<#EFEFEF>🔮 <##B8FFFB>You have activated &f⏫<##EFEFEF>Dash <##B8FFFB>skill")),
                        ex -> BlissMP.getInstance().getLogger().warning("Puff Dash launch effect failed: " + ex));
                return;
            }
            player.playSound(player.getLocation(), "entity.happy_ghast.ridingambient", 1f, 1f);
            player.playSound(player.getLocation(), Sound.ENTITY_BREEZE_IDLE_AIR, 1f, 1f);
            player.playSound(player.getLocation(), "entity.happy_ghast.ridingambient", 1f, 1f);
            send(player, "<#EFEFEF>🔮 <##B8FFFB>You have activated &f⏫<##EFEFEF>Dash <##B8FFFB>skill");
            UUID uuid = player.getUniqueId();
            Vars.set("dashattack::" + uuid, true);
            Vars.delete("dashairborne::" + uuid);
            startDash(player, vector);
        }

        /**
         * The dash attack chain — Skript's {@code while dashattack is set}
         * with embedded waits, as a recursive task chain (the airborne
         * branch waits twice, so its period is2 ticks there).
         */
        private void startDash(Player player, Vector vector) {
            Bukkit.getScheduler().runTaskLater(BlissMP.getInstance(), () -> {
                Vector dir = Bliss.safeNormalize(vector);
                if (dir.lengthSquared() <= 1.0e-12) {
                    dir = Bliss.safeUnit(player.getLocation().getDirection(), new Vector(0, 0, 1));
                }
                Vector side;
                if (Math.abs(dir.getY()) > 0.95) {
                    side = new Vector(1, 0, 0);
                } else {
                    side = Bliss.safeUnit(
                            dir.clone().getCrossProduct(new Vector(0, 1, 0)),
                            new Vector(1, 0, 0));
                }
                Vector upv = Bliss.safeUnit(
                        side.clone().getCrossProduct(dir),
                        new Vector(0, 1, 0));
                DashContext ctx = new DashContext(player, side, upv);
                stepDash(ctx, 1, 1L);
            }, 1L);
        }

        private void stepDash(DashContext ctx, int tick, long delay) {
            Bukkit.getScheduler().runTaskLater(BlissMP.getInstance(), () -> {
                Player player = ctx.player;
                if (!Vars.isSet("dashattack::" + player.getUniqueId())) {
                    return;
                }
                if (!player.isOnline()) {
                    Vars.delete("dashattack::" + player.getUniqueId());
                    return;
                }
                if (tick > 100) {
                    Vars.delete("dashattack::" + player.getUniqueId());
                    return;
                }
                long nextDelay = 1L;
                if (tick <= 1) {
                    double a = tick * 55;
                    for (int i = 1; i <= 10; i++) {
                        double ang = a + (i * 180);
                        Vector off = ctx.side.clone()
                                .multiply(degCos(ang) * 2.6)
                                .add(ctx.upv.clone()
                                        .multiply(degSin(ang) * 2.6));
                        Location at = player.getLocation().clone()
                                .add(0, 1, 0).add(off);
                        drawDust(at, org.bukkit.Color.WHITE,
                                0.1, 0.1, 0.1, 0, 2, 2, null);
                    }
                }
                boolean airborne = ctx.airborne;
                if (!Bliss.isOnGround(player)) {
                    ctx.airborne = true;
                    airborne = true;
                    Vars.set("dashairborne::" + player.getUniqueId(),
                            true);
                    Location at = player.getLocation().clone()
                            .add(0, 0.5, 0);
                    drawParticle(Particle.CLOUD, at, 3, 0.1, 0.8, 0.1, 0);
                    Location at2 = player.getLocation().clone()
                            .add(0, 1.8, 0);
                    drawParticle(Particle.CLOUD, at2, 2, 0.1, 0.6, 0.1, 0);
                    if (tick % 5 == 0) {
                        expandHorizontal(player);
                    }
                    // the Skript `wait 1 tick` inside this branch
                    nextDelay = 1L;
                    if (Vars.isSet("dashattack::"
                            + player.getUniqueId())) {
                        if (Bliss.isOnGround(player)
                                && Vars.isSet("dashairborne::"
                                + player.getUniqueId())) {
                            puffDashImpact(player);
                        }
                    }
                    if (Vars.isSet("dashattack::"
                            + player.getUniqueId())) {
                        if (tick % 3 == 0) {
                            Location snow = player.getLocation().clone()
                                    .add(0, 1, 0);
                            drawParticle(Particle.SNOWFLAKE, snow, 2,
                                    0.5, 1, 0.5, 0);
                            for (Entity loop : player.getNearbyEntities(
                                    2.5, 2.5, 2.5)) {
                                if (loop.equals(player)) {
                                    continue;
                                }
                                if (isTrusted(player, loop)) {
                                    continue;
                                }
                                if (ctx.dashHit.contains(loop)) {
                                    continue;
                                }
                                if (ctx.airDamaged
                                        .contains(loop.getUniqueId())) {
                                    continue;
                                }
                                ctx.dashHit.add(loop);
                                ctx.airDamaged.add(loop.getUniqueId());
                                Bliss.tDamage(player, loop, 1,
                                        "bypass", 60);
                            }
                        }
                    }
                    // second wait of the airborne branch
                    nextDelay = 2L;
                } else {
                    if (airborne) {
                        puffDashImpact(player);
                    } else if (tick >= 8) {
                        puffDashImpact(player);
                    }
                }
                if (Vars.isSet("dashattack::" + player.getUniqueId())) {
                    stepDash(ctx, tick + 1, nextDelay);
                }
            }, delay);
        }

        /** Grounded landing while the dash flag is up. */
        @EventHandler
        public void onMove(PlayerMoveEvent event) {
            Player player = event.getPlayer();
            if (!Vars.isSet("dashattack::" + player.getUniqueId())) {
                return;
            }
            if (Vars.isSet("dashairborne::" + player.getUniqueId())
                    && Bliss.isOnGround(player)) {
                puffDashImpact(player);
            }
        }

        /** Melee hit — Breezy Bash lift. */
        @EventHandler(ignoreCancelled = true)
        public void onDamage(EntityDamageByEntityEvent event) {
            if (!(event.getDamager() instanceof Player attacker)
                    || gemDash.isDamaging(attacker)
                    || !(event.getEntity() instanceof org.bukkit.entity.LivingEntity victim)
                    || victim.equals(attacker)
                    || (event.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK
                        && event.getCause() != EntityDamageEvent.DamageCause.ENTITY_SWEEP_ATTACK)) return;
            if (Bliss.isDisabled(attacker)) {
                return;
            }
            ItemStack held = attacker.getInventory().getItemInMainHand();
            if (!Bliss.isWieldingGemOrGold(held, "puff")) {
                return;
            }
            if (!Bliss.gemNotBroken(held)) {
                return;
            }
            if (Bliss.getTier(held) != 2) {
                return;
            }
            if (!Bliss.canUsePower(
                    "BreezyBash::" + attacker.getUniqueId())) {
                String bb = Bliss.getActionBarCooldown(
                        "BreezyBash::" + attacker.getUniqueId());
                send(attacker, "<#EFEFEF>🔮 &cYour &f☁<##EFEFEF>Breazy "
                        + "bash &cskill is on cooldown for "
                        + "<##EFEFEF>" + bb);
                return;
            }
            gemBash.start(event, attacker, victim, held, energyOf(held));
        }

        private void applyBash(Player attacker, Player victim, int energy) {
            puffLine(attacker, victim);
            Vars.setTemp("-puffline::" + victim.getUniqueId(), true);
            if (!Bliss.isTrusted(attacker, victim)) {
                long ms;
                if (energy > 4) {
                    ms = 75_000;
                } else if (energy == 4) {
                    ms = 80_000;
                } else if (energy == 3) {
                    ms = 85_000;
                } else if (energy == 2) {
                    ms = 90_000;
                } else {
                    ms = 95_000;
                }
                Bliss.blissSetCooldown(
                        "BreezyBash::" + attacker.getUniqueId(), ms,
                        attacker);
                send(victim, "<#EFEFEF>🔮 <##B8FFFB>You have been "
                        + "affected with &f☁<##EFEFEF>Breazy bash "
                        + "<##B8FFFB>by <##EFEFEF>" + attacker.getName());
                send(attacker, "<#EFEFEF>🔮 <##B8FFFB>You have activated "
                        + "&f☁<##EFEFEF>Breazy bash <##B8FFFB>skill on "
                        + "<##EFEFEF>" + victim.getName());
                Bukkit.getScheduler().runTaskLater(BlissMP.getInstance(),
                        () -> {
                            if (victim.isOnline()) {
                                victim.setVelocity(victim.getVelocity()
                                        .add(new Vector(0, 6, 0)));
                            }
                            Bukkit.getScheduler().runTaskLater(
                                    BlissMP.getInstance(), () -> {
                                        if (victim.isOnline()) {
                                            victim.setVelocity(victim
                                                    .getVelocity()
                                                    .add(new Vector(0,
                                                            -9, 0)));
                                        }
                                    }, 19L); //0.95 seconds
                        }, 1L);
            } else {
                send(attacker, "<##FFD773>🔮 &fYou cannot cast negative "
                        + "powers on allies!");
            }
        }

        /** Left click — group Breezy Bash circle. */
        @EventHandler
        public void onLeftClick(PlayerInteractEvent event) {
            if (event.getHand() != org.bukkit.inventory.EquipmentSlot.HAND) {
                return;
            }
            if (event.getAction() != Action.LEFT_CLICK_AIR
                    && event.getAction() != Action.LEFT_CLICK_BLOCK) {
                return;
            }
            Player player = event.getPlayer();
            if (Bliss.isDisabled(player)) {
                return;
            }
            ItemStack held = player.getInventory().getItemInMainHand();
            if (held.getType() != Material.PRISMARINE_SHARD
                    && held.getType() != Material.AMETHYST_SHARD && !Bliss.isGoldGem(held)) return;
            if (!Bliss.gemNotBroken(held)) {
                return;
            }
            if (!Bliss.isWieldingGemOrGold(held, "puff")) {
                return;
            }
            if (Bliss.getTier(held) != 2) {
                send(player, "<#EFEFEF>🔺 <#ff8a8a>You need tier 2 gem "
                        + "to cast this skill!");
                return;
            }
            if (!Bliss.canUsePower(
                    "BreezyBash::" + player.getUniqueId())) {
                String bb = Bliss.getActionBarCooldown(
                        "BreezyBash::" + player.getUniqueId());
                send(player, "<#EFEFEF>🔮 &cYour &f☁<##EFEFEF>Breazy "
                        + "bash &cskill is on cooldown for "
                        + "<##EFEFEF>" + bb);
                return;
            }
            int energy = energyOf(held);
            double radius = PuffGemBashRules.groupRadius(energy);
            long cooldown = PuffGemBashRules.cooldownMillis(energy);
            if (radius == 0 || cooldown == 0) return;
            event.setCancelled(true);
            Bliss.blissSetCooldown("BreezyBash::" + player.getUniqueId(), cooldown, player);
            try { startGroupBash(player, radius, true); }
            catch (RuntimeException ex) {
                BlissMP.getInstance().getLogger().warning("Puff Group Bash could not start for "
                        + player.getUniqueId() + ": " + ex);
                try { send(player, "&cGroup Bash could not start; cooldown retained."); }
                catch (RuntimeException ignored) { }
            }
        }

        private void startGroupBash(Player player, double num) {
            startGroupBash(player, num, false);
        }

        private void startGroupBash(Player player, double num, boolean gem) {
            Runnable notice = () -> send(player, "<#EFEFEF>🔮 <##B8FFFB>You have activated group "
                    + "&f☁<##EFEFEF>Breazy Bash <##B8FFFB>skill "
                    + "&7(radius " + num + ")");
            if (gem) {
                try { notice.run(); }
                catch (RuntimeException ex) { BlissMP.getInstance().getLogger().warning("Puff Group Bash notice failed: " + ex); }
            } else notice.run();
            Location loc = player.getLocation();
            double[] s = {0.5};
            PuffVisualGuard visuals = gem ? new PuffVisualGuard(ex ->
                    BlissMP.getInstance().getLogger().warning("Puff group Bash visuals stopped for "
                            + player.getUniqueId() + ": " + ex.getMessage())) : null;
            Set<UUID> failedViewers = gem ? new HashSet<>() : null;
            PuffDashCycle groupCycle = gem ? new PuffDashCycle((stage, ex) -> BlissMP.getInstance().getLogger().warning(
                    "Puff Group Bash " + stage + " failed for " + player.getUniqueId() + ": " + ex)) : null;
            int rounds = (int) (num + num);
            final int[] round = {0};
            final BukkitTask[] task = new BukkitTask[1];
            task[0] = Bukkit.getScheduler().runTaskTimer(
                    BlissMP.getInstance(), () -> {
                        try {
                            if (gem && (!player.isOnline() || player.isDead()
                                    || !player.getWorld().equals(loc.getWorld()))) {
                                task[0].cancel();
                                gemGroupBashTasks.remove(task[0]);
                                return;
                            }
                            if (round[0] >= rounds) {
                                task[0].cancel();
                                if (gem) gemGroupBashTasks.remove(task[0]);
                                if (gem) {
                                    visuals.run(() -> puffCircleLast(s[0], loc, visuals, failedViewers));
                                    applyGemGroupTargets(player, loc, num, groupCycle);
                                    return;
                                }
                                puffCircleLast(s[0], loc, null, null);
                                for (Entity loop : player.getNearbyEntities(
                                        num, num, num)) {
                                    if (loop.equals(player)) {
                                        continue;
                                    }
                                    if (!isTrusted(player, loop)) {
                                        if (loop instanceof Player other) {
                                            send(other, "<#EFEFEF>🔮 "
                                                    + "<##B8FFFB>You have been "
                                                    + "affected with "
                                                    + "&f☁<##EFEFEF>Breazy "
                                                    + "Bash <##B8FFFB>by "
                                                    + "<##EFEFEF>"
                                                    + player.getName());
                                        }
                                        loop.setVelocity(loop.getVelocity()
                                                .add(new Vector(0, 1, 0)));
                                        Vector direction = loop.getLocation()
                                                .toVector()
                                                .subtract(player.getLocation()
                                                        .toVector());
                                        if (direction.lengthSquared() > 1.0e-6) {
                                            loop.setVelocity(loop.getVelocity()
                                                    .add(direction.normalize()
                                                            .multiply(3)));
                                        }
                                    } else {
                                        send(player, "<##FFD773>🔮 &fYou "
                                                + "cannout cast negative "
                                                + "skills on allies!");
                                    }
                                }
                                return;
                            }
                            round[0]++;
                            if (gem) visuals.run(() -> puffGemCircle(s[0], loc, failedViewers));
                            else puffCircle(s[0], loc);
                            s[0] += 0.5;
                        } catch (RuntimeException ex) {
                            if (!gem) throw ex;
                            if (task[0] != null) {
                                task[0].cancel();
                                gemGroupBashTasks.remove(task[0]);
                            }
                            BlissMP.getInstance().getLogger().warning("Puff Group Bash timer stopped for "
                                    + player.getUniqueId() + ": " + ex);
                        }
                    }, 0L, 1L);
            if (gem) gemGroupBashTasks.add(task[0]);
        }

        private void applyGemGroupTargets(Player player, Location origin, double radius, PuffDashCycle cycle) {
            cycle.attempt("target scan", () -> {
                for (Entity target : player.getNearbyEntities(radius, radius, radius)) {
                    if (!player.isOnline() || player.isDead() || !player.isValid()
                            || Bukkit.getPlayer(player.getUniqueId()) != player
                            || !player.getWorld().equals(origin.getWorld())) break;
                    cycle.attempt("target", () -> {
                        boolean same = target.equals(player), valid = target.isValid(), dead = target.isDead();
                        boolean sameWorld = target.getWorld().equals(origin.getWorld());
                        if (same || !valid || dead || !sameWorld) return;
                        Location current = player.getLocation();
                        Vector delta = target.getLocation().toVector().subtract(current.toVector());
                        if (!PuffGemBashRules.groupTarget(same, valid, dead, sameWorld,
                                delta.getX(), delta.getY(), delta.getZ(), radius)) return;
                        if (isTrusted(player, target)) {
                            cycle.attempt("ally notice", () -> send(player, "<##FFD773>🔮 &fYou cannot cast negative skills on allies!"));
                            return;
                        }
                        if (target instanceof Player other) cycle.attempt("target notice", () -> send(other,
                                "<#EFEFEF>🔮 <##B8FFFB>You have been affected with &f☁<##EFEFEF>Breazy Bash <##B8FFFB>by <##EFEFEF>" + player.getName()));
                        target.setVelocity(target.getVelocity().add(new Vector(0, 1, 0)));
                        if (!target.isValid() || target.isDead() || !target.getWorld().equals(origin.getWorld())
                                || !player.isOnline() || player.isDead() || !player.getWorld().equals(origin.getWorld())) return;
                        Vector direction = target.getLocation().toVector().subtract(player.getLocation().toVector());
                        if (direction.lengthSquared() > 1.0e-6)
                            target.setVelocity(target.getVelocity().add(direction.normalize().multiply(3)));
                    });
                }
            });
        }

        /** Double jump (flight toggle). */
        @EventHandler(ignoreCancelled = true)
        public void onFlight(PlayerToggleFlightEvent event) {
            Player player = event.getPlayer();
            if (!event.isFlying()) {
                return;
            }
            if (!isTrue(Vars.getTemp(
                    "-dj::" + player.getUniqueId()))) {
                return;
            }
            if (Bliss.isDisabled(player) || isTrue(Vars.getTemp("-DoubleJumping::" + player.getUniqueId()))) {
                event.setCancelled(true);
                resetDoubleJumpFlight(player);
                return;
            }
            if (player.getGameMode() != GameMode.SURVIVAL) {
                return;
            }
            if (!hasPuff(player)) {
                event.setCancelled(true);
                resetDoubleJumpFlight(player);
                return;
            }
            if (!Bliss.canUsePower(
                    "DoubleJump::" + player.getUniqueId())) {
                event.setCancelled(true);
                resetDoubleJumpFlight(player);
                return;
            }
            ItemStack gem = null;
            if (Bliss.isWieldingGemOrGold(
                    player.getInventory().getItemInMainHand(), "puff")) {
                gem = player.getInventory().getItemInMainHand();
            } else if (Bliss.isWieldingGemOrGold(
                    player.getInventory().getItemInOffHand(), "puff")) {
                gem = player.getInventory().getItemInOffHand();
            }
            if (gem == null || !Bliss.gemNotBroken(gem)
                    || energyOf(gem) == 0) {
                event.setCancelled(true);
                resetDoubleJumpFlight(player);
                return;
            }
            event.setCancelled(true);
            resetDoubleJumpFlight(player);
            finishFlight(player, gem);
        }

        private void finishFlight(Player player, ItemStack gem) {
            Double power = setJumpStrength(player, gem);
            if (power == null) {
                return;
            }
            Vector direction = player.getEyeLocation().getDirection();
            Vector velocity = PuffDoubleJumpRules.velocity(direction, power, player.isGliding());
            player.setVelocity(velocity);
            drawDust(player.getLocation(), org.bukkit.Color.WHITE,
                    0.5, 0.5, 0.5, 0, 20, 2, null);
            drawParticle(Particle.GUST, player.getLocation(), 2,
                    0, 0, 0, 0);
            Vars.setTemp("-DoubleJumping::" + player.getUniqueId(),
                    true);
            player.playSound(player.getLocation(),
                    "minecraft:entity.breeze.jump", 2.0f, 1.0f);
            send(player, "<#EFEFEF>🔮 <##B8FFFB>You have used "
                    + "<##EFEFEF>Double Jump&f! <##B8FFFB>Now on "
                    + "cooldown for <##EFEFEF>5 seconds");
            final int[] tick = {0};
            BukkitTask task = Bukkit.getScheduler().runTaskTimer(BlissMP.getInstance(), () -> {
                tick[0]++;
                if (PuffDoubleJumpRules.endTrail(player.isOnline(), Bliss.isOnGround(player), tick[0])) {
                    finishGemJump(player);
                    return;
                }
                Location at = player.getLocation().clone().add(0, 0.1, 0);
                drawParticle(Particle.CLOUD, at, 2, 0.35, 0.05, 0.35, 0);
            }, 2L, 1L);
            gemJumpTrails.put(player.getUniqueId(), task);
        }

        /** Fall damage cancel + advancement progress (puff in hand). */
        @EventHandler(ignoreCancelled = true)
        public void onFallDamage(EntityDamageEvent event) {
            if (!(event.getEntity() instanceof Player victim)) {
                return;
            }
            if (Bliss.isDisabled(victim)) {
                return;
            }
            if (event.getCause() != EntityDamageEvent.DamageCause.FALL) {
                return;
            }
            ItemStack offhand =
                    victim.getInventory().getItemInOffHand();
            int dmg = PuffFallRules.progress(event.getDamage());
            if (Bliss.isWieldingGemOrGold(offhand, "puff")
                    && energyOf(offhand) > 1) {
                if (dmg > 0) AdvancementsFeature.addProgress(victim, "bliss/puff", dmg);
                event.setCancelled(true);
                return;
            }
            ItemStack held = victim.getInventory().getItemInMainHand();
            if (Bliss.isWieldingGemOrGold(held, "puff")
                    && energyOf(held) > 1) {
                if (dmg > 0) AdvancementsFeature.addProgress(victim, "bliss/puff", dmg);
                event.setCancelled(true);
            }
        }

        /** Player farmland trampling is a physical interaction on Paper. */
        @EventHandler(ignoreCancelled = true)
        public void onPlayerTrample(PlayerInteractEvent event) {
            if (event.getAction() != Action.PHYSICAL || event.getClickedBlock() == null
                    || event.getClickedBlock().getType() != org.bukkit.Material.FARMLAND) return;
            if (hasTrampleGuard(event.getPlayer())) event.setCancelled(true);
        }

        /** Also cover entity-interaction implementations without cancelling unrelated blocks. */
        @EventHandler(ignoreCancelled = true)
        public void onTrample(EntityInteractEvent event) {
            if (!(event.getEntity() instanceof Player player)
                    || event.getBlock().getType() != org.bukkit.Material.FARMLAND) return;
            if (hasTrampleGuard(player)) event.setCancelled(true);
        }

        private boolean hasTrampleGuard(Player player) {
            if (Bliss.isDisabled(player)) return false;
            ItemStack held = player.getInventory().getItemInMainHand();
            ItemStack offhand = player.getInventory().getItemInOffHand();
            return PuffTrampleRules.guards(
                    Bliss.isWieldingGemOrGold(held, "puff"), energyOf(held),
                    Bliss.isWieldingGemOrGold(offhand, "puff"), energyOf(offhand));
        }

        @EventHandler
        public void onQuit(org.bukkit.event.player.PlayerQuitEvent event) {
            pendingDashClicks.remove(event.getPlayer().getUniqueId());
            cancelJumpArm(event.getPlayer().getUniqueId());
            gemDash.stop(event.getPlayer().getUniqueId());
            gemBash.stop(event.getPlayer().getUniqueId());
            finishGemJump(event.getPlayer());
            resetDoubleJumpFlight(event.getPlayer());
        }

        @EventHandler
        public void onJumpDeath(org.bukkit.event.entity.PlayerDeathEvent event) {
            pendingDashClicks.remove(event.getEntity().getUniqueId());
            cancelJumpArm(event.getEntity().getUniqueId());
            gemDash.stop(event.getEntity().getUniqueId());
            gemBash.stop(event.getEntity().getUniqueId());
            finishGemJump(event.getEntity());
            resetDoubleJumpFlight(event.getEntity());
        }

        @EventHandler
        public void onJumpWorldChange(org.bukkit.event.player.PlayerChangedWorldEvent event) {
            pendingDashClicks.remove(event.getPlayer().getUniqueId());
            cancelJumpArm(event.getPlayer().getUniqueId());
            gemDash.stop(event.getPlayer().getUniqueId());
            gemBash.stop(event.getPlayer().getUniqueId());
            finishGemJump(event.getPlayer());
            resetDoubleJumpFlight(event.getPlayer());
        }
    }

    /** Per-dash state for the recursive chain. */
    private static final class DashContext {
        final Player player;
        final Vector side;
        final Vector upv;
        final List<Entity> dashHit = new ArrayList<>();
        final Set<UUID> airDamaged = new HashSet<>();
        boolean airborne;

        DashContext(Player player, Vector side, Vector upv) {
            this.player = player;
            this.side = side;
            this.upv = upv;
        }
    }
}
