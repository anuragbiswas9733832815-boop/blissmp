package com.blissmp.features.mythical;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LargeFireball;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityResurrectEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Conversion of {@code Mythical/Fire_BindingVow.sk} — the VowGem fireball:
 * left-click charge (boss-bar meter fed by standing on fire-blocks, with a
 * fire-charge display floating overhead), left-click launch as a
 * {@link LargeFireball} whose impact force scales with the meter, the
 * block-explosion damage table, the "flew too close to the sun" death
 * message, and the {@code vowpurple} purple-ball show (per-tick particle
 * field + expanding shockwave rings, triggered by the80–100 % impact and by
 * totem pops within 8 blocks).
 *
 * <p>Skript quirks kept: the impact handler reads {@code {-Fireball::Bar}}
 * (the fire-sk key — usually unset here, so its damage table rarely fires);
 * the {@code delete {-vowfb…}} line in the shoot flow never parsed in Skript
 * (no {@code event-projectile} on a click) and is omitted; {@code {-vowfb}}
 * is never set anywhere, so the per-tick fireball trail loop stays dormant;
 * {@code vowChargeFlames} is commented out at every call site.</p>
 */
public final class FireBindingVowFeature implements Feature {

    private Listener listener;
    private BukkitTask trailTask;

    @Override
    public String name() {
        return "Mythical/Fire_BindingVow.sk";
    }

    @Override
    public void enable(BlissMP plugin) {
        listener = new VowListener();
        plugin.getServer().getPluginManager().registerEvents(listener, plugin);
        // every tick — dormant trail for tagged fireballs; O(1) skip when none exist
        trailTask = plugin.getServer().getScheduler().runTaskTimer(plugin,
                () -> {
                    if (!Vars.hasTempChildren("-vowfb::")) {
                        return;
                    }
                    for (World world : Bukkit.getWorlds()) {
                        for (LargeFireball fireball
                                : world.getEntitiesByClass(LargeFireball.class)) {
                            if (!Vars.isTempSet(
                                    "-vowfb::" + fireball.getUniqueId())) {
                                continue;
                            }
                            Location loc = fireball.getLocation();
                            fireball.getWorld().spawnParticle(Particle.DUST,
                                    loc, 5, 0.4, 0.4, 0.4, 0,
                                    new Particle.DustOptions(
                                            Color.fromRGB(132, 23, 175), 2f));
                            fireball.getWorld().spawnParticle(Particle.SMOKE,
                                    loc, 8, 0.3, 0.3, 0.3, 0.01);
                        }
                    }
                }, 1L, 1L);
    }

    private static final java.util.Set<UUID> INVULN_PLAYERS =
            java.util.concurrent.ConcurrentHashMap.newKeySet();

    @Override
    public void disable() {
        if (trailTask != null) {
            trailTask.cancel();
            trailTask = null;
        }
        if (listener != null) {
            HandlerList.unregisterAll(listener);
            listener = null;
        }
        for (UUID invId : List.copyOf(INVULN_PLAYERS)) {
            Player invPlayer = Bukkit.getPlayer(invId);
            if (invPlayer != null) {
                invPlayer.setInvulnerable(false);
            }
        }
        INVULN_PLAYERS.clear();
        for (Player p : Bukkit.getOnlinePlayers()) {
            cleanupPlayerVowState(p);
        }
    }

    private static void cleanupPlayerVowState(Player player) {
        UUID uuid = player.getUniqueId();
        if (INVULN_PLAYERS.remove(uuid)) {
            player.setInvulnerable(false);
        }
        Vars.deleteTemp("-ChargingFireballVow::" + uuid);
        Object disp = Vars.getTemp("-fireDisplayVow::" + uuid);
        if (disp instanceof Entity ent && ent.isValid()) {
            ent.remove();
        }
        Vars.deleteTemp("-fireDisplayVow::" + uuid);
    }

    private static void send(Player player, String miniMessage) {
        player.sendMessage(Text.mm(miniMessage));
    }

    // ------------------------------------------------------------------
    // math / particle helpers (Skript semantics)
    // ------------------------------------------------------------------

    /** Skript {@code random number between a and b} — ints inclusive. */
    private static double rnd(double a, double b) {
        if (a == Math.floor(a) && b == Math.floor(b)) {
            return ThreadLocalRandom.current().nextInt((int) a, (int) b + 1);
        }
        return ThreadLocalRandom.current().nextDouble(a, b);
    }

    private static boolean chance(double percent) {
        return ThreadLocalRandom.current().nextDouble() < percent / 100.0;
    }

    /**
     * Skript {@code spherical vector with radius, yaw, pitch} —
     * {@code ExprVectorSpherical.fromSphericalCoordinates} with
     * {@code fromSkriptYaw(yaw)} and {@code pitch + 90}.
     */
    private static Vector spherical(double radius, double yaw, double pitch) {
        double r = Math.abs(radius);
        double theta = (yaw > 270 ? yaw - 270 : yaw + 90) * Math.PI / 180.0;
        double phi = (pitch + 90) * Math.PI / 180.0;
        double sinp = Math.sin(phi);
        return new Vector(r * sinp * Math.cos(theta),
                r * Math.cos(phi),
                r * sinp * Math.sin(theta));
    }

    private static double sind(double deg) {
        return Math.sin(Math.toRadians(deg));
    }

    private static double cosd(double deg) {
        return Math.cos(Math.toRadians(deg));
    }

    private static double asind(double v) {
        return Math.toDegrees(Math.asin(v));
    }

    /** Skript {@code draw N of P at L with delta V with extra E [for players]}. */
    private static void draw(Particle particle, Location loc, int count,
                             double dx, double dy, double dz, double extra,
                             Object data, List<Player> receivers) {
        if (receivers != null) {
            for (Player viewer : receivers) {
                if (viewer.isOnline()) {
                    viewer.spawnParticle(particle, loc, count,
                            dx, dy, dz, extra, data);
                }
            }
            return;
        }
        loc.getWorld().spawnParticle(particle, loc, count,
                dx, dy, dz, extra, data);
    }

    // ------------------------------------------------------------------
    // boss bar helpers (Skript bar progress is 0–100, adventure 0–1)
    // ------------------------------------------------------------------

    private static double barPercent(Object barObj) {
        return barObj instanceof BossBar bar ? bar.progress() * 100.0 : 0;
    }

    private static void addToBar(Object barObj, double delta) {
        if (!(barObj instanceof BossBar bar)) {
            return;
        }
        double pct = Math.max(0, Math.min(100, barPercent(bar) + delta));
        bar.progress((float) (pct / 100.0));
    }

    // ------------------------------------------------------------------
    // charge flow
    // ------------------------------------------------------------------

    private boolean startCharge(Player player) {
        UUID uuid = player.getUniqueId();
        if (Bliss.isDisabled(player)) {
            return false;
        }
        if (!"VowGem".equals(Bliss.getGem(player.getInventory().getItemInMainHand()))) {
            return false;
        }
        if (!Bliss.canUsePower("Fireball::" + uuid)) {
            String fb = Bliss.getActionBarCooldown("Fireball::" + uuid);
            send(player, "<##FE8120>🔮 <##FF686F>Your &f🧨 &cFireball "
                    + "&bis on cooldown for &e" + fb);
            return true;
        }
        if (Boolean.TRUE.equals(Vars.getTemp("-ChargingFireballVow::" + uuid))) {
            return false;
        }
        send(player, "<##FE8120>🔮 <##B8FFFB>Charging &f🧨 &cfireball");
        Bukkit.getScheduler().runTaskLater(BlissMP.getInstance(), () -> {
            Vars.setTemp("-ChargingFireballVow::" + uuid, true);
            // Skript builds it red then recolors it purple → final purple
            BossBar bar = BossBar.bossBar(
                    Component.text("Fireball Power"), 0f,
                    net.kyori.adventure.bossbar.BossBar.Color.PURPLE,
                    net.kyori.adventure.bossbar.BossBar.Overlay.PROGRESS);
            Vars.setTemp("-Fireball::BarVow::" + uuid, bar);
            player.showBossBar(bar);
            Vars.deleteTemp("-firecd::" + uuid);
            Location above = player.getLocation().add(0, 3, 0);
            ItemDisplay display = player.getWorld().spawn(above,
                    ItemDisplay.class, d -> {
                        ItemStack charge = new ItemStack(Material.FIRE_CHARGE);
                        ItemMeta meta = charge.getItemMeta();
                        if (meta != null) {
                            Bliss.setCustomModelData(meta, 1);
                            charge.setItemMeta(meta);
                        }
                        d.setItemStack(charge);
                        d.setTransformation(
                                new org.bukkit.util.Transformation(
                                        new org.joml.Vector3f(0, 0, 0),
                                        new org.joml.Quaternionf(0, 0, 0, 1),
                                        new org.joml.Vector3f(1, 1, 1),
                                        new org.joml.Quaternionf(0, 0, 0, 1)));
                    });
            Vars.setTemp("-fireDisplayVow::" + uuid, display);

            // Skript: loop 6000 times (1 tick apart, ~5 minutes max)
            final int[] ticks = {0};
            final BukkitTask[] loop = new BukkitTask[1];
            loop[0] = Bukkit.getScheduler().runTaskTimer(BlissMP.getInstance(),
                    () -> {
                        if (!Boolean.TRUE.equals(Vars.getTemp(
                                "-ChargingFireballVow::" + uuid))) {
                            Vars.deleteTemp("-firecd::" + uuid);
                            loop[0].cancel();
                            return;
                        }
                        chargeStep(player, uuid);
                        teleportDisplay(player, uuid);
                        if (++ticks[0] >= 6000) {
                            loop[0].cancel();
                        }
                    }, 0L, 1L);
        }, 1L);
        return true;
    }

    /** Skript {@code fireaballChargeVOW(p)} — one tick of meter arithmetic. */
    private static void chargeStep(Player p, UUID uuid) {
        if (Bliss.isDisabled(p)) {
            return;
        }
        if (!Boolean.TRUE.equals(Vars.getTemp("-ChargingFireballVow::" + uuid))) {
            return;
        }
        Object barObj = Vars.getTemp("-Fireball::BarVow::" + uuid);
        double pct = barPercent(barObj);
        Integer firecd = fireCd(uuid);
        boolean onFireBlock = isFireBlock(below(p));

        if (pct < 99) {
            if (!isEight(firecd)) {
                if (onFireBlock) {
                    addToBar(barObj, 0.24);
                    chargeParticles(p);
                } else {
                    addToBar(barObj, 0.12);
                    chargeParticles(p);
                }
            } else {
                if (onFireBlock) {
                    addToBar(barObj, 0.24);
                    chargeParticles(p);
                    if (firecd != null && firecd > 0) {
                        Vars.setTemp("-firecd::" + uuid, firecd - 1);
                    }
                } else {
                    addToBar(barObj, -2.77);
                    Vars.setTemp("-firecd::" + uuid, 8);
                }
            }
        }
        pct = barPercent(barObj);
        if (pct > 99) {
            if (!Vars.isTempSet("-firecd::" + uuid)) {
                Vars.setTemp("-firecd::" + uuid, 1);
                firecd = 1;
            }
            firecd = fireCd(uuid);
            if (!isEight(firecd)) {
                Vars.setTemp("-firecd::" + uuid,
                        (firecd == null ? 0 : firecd) + 1);
            } else {
                if (onFireBlock) {
                    addToBar(barObj, 2.77);
                    chargeParticles(p);
                    if (firecd != null && firecd > 0) {
                        Vars.setTemp("-firecd::" + uuid, firecd - 1);
                    }
                } else {
                    addToBar(barObj, -2.77);
                    Vars.setTemp("-firecd::" + uuid, 8);
                }
            }
        }
        if (barPercent(barObj) < 1) {
            if (isEight(fireCd(uuid))) {
                send(p, "<##FE8120>🔮 <##B8FFFB>Your &f🧨<##FE8120>Fireball "
                        + "&cran out!");
                Vars.deleteTemp("-firecd::" + uuid);
                Object display = Vars.getTemp("-fireDisplayVow::" + uuid);
                if (display instanceof Entity entity && !entity.isDead()) {
                    entity.remove();
                }
                Vars.setTemp("-ChargingFireballVow::" + uuid, false);
                Object bar = Vars.getTemp("-Fireball::BarVow::" + uuid);
                if (bar instanceof BossBar b) {
                    p.hideBossBar(b);
                }
                Bliss.blissSetCooldown(
                        "Fireball::" + uuid, 60_000L, p);
            }
        }
    }

    private static Integer fireCd(UUID uuid) {
        Object v = Vars.getTemp("-firecd::" + uuid);
        return v instanceof Number n ? n.intValue() : null;
    }

    /** Skript: {@code {-firecd} is not 8} — unset counts as "not 8". */
    private static boolean isEight(Integer firecd) {
        return firecd != null && firecd == 8;
    }

    private static Block below(Player p) {
        return p.getLocation().subtract(0, 1, 0).getBlock();
    }

    private static boolean isFireBlock(Block block) {
        Material type = block.getType();
        return type == Material.OBSIDIAN || type == Material.FIRE
                || type == Material.LAVA || type == Material.NETHERRACK
                || type == Material.MAGMA_BLOCK;
    }

    private static void chargeParticles(Player p) {
        Location above = p.getLocation().add(0, 1, 0);
        p.getWorld().spawnParticle(Particle.DUST, above, 10,
                0.4, 0.4, 0.4, 0,
                new Particle.DustOptions(Color.fromRGB(132, 23, 175), 1f));
        p.getWorld().spawnParticle(Particle.SMOKE, above, 4,
                0.5, 0.5, 0.5, 0);
    }

    /** Skript {@code teleportVowFireball(p)} — follow or cancel the charge. */
    private static void teleportDisplay(Player p, UUID uuid) {
        if (!Boolean.TRUE.equals(
                Vars.getTemp("-ChargingFireballVow::" + uuid))) {
            return;
        }
        boolean holding = "VowGem".equals(Bliss.getGem(
                        p.getInventory().getItemInOffHand()))
                || "VowGem".equals(Bliss.getGem(
                        p.getInventory().getItemInMainHand()));
        if (!holding) {
            Object display = Vars.getTemp("-fireDisplayVow::" + uuid);
            if (display instanceof Entity entity && !entity.isDead()) {
                entity.remove();
            }
            Vars.setTemp("-ChargingFireballVow::" + uuid, false);
            Object bar = Vars.getTemp("-Fireball::BarVow::" + uuid);
            if (bar instanceof BossBar b) {
                p.hideBossBar(b);
            }
        } else {
            Object display = Vars.getTemp("-fireDisplayVow::" + uuid);
            if (display instanceof Entity entity && !entity.isDead()) {
                entity.teleport(p.getLocation().add(0, 3, 0));
            }
        }
    }

    // ------------------------------------------------------------------
    // shoot
    // ------------------------------------------------------------------

    private boolean shoot(Player player) {
        UUID uuid = player.getUniqueId();
        if (Bliss.isDisabled(player)) {
            return false;
        }
        if (!"VowGem".equals(Bliss.getGem(player.getInventory().getItemInMainHand()))) {
            return false;
        }
        if (!Bliss.canUsePower("Fireball::" + uuid)) {
            return false;
        }
        if (!Boolean.TRUE.equals(Vars.getTemp("-ChargingFireballVow::" + uuid))) {
            return false;
        }
        Bliss.blissSetCooldown("Fireball::" + uuid, 60_000L, player);
        send(player, "<##FE8120>🔮 <##B8FFFB>You have launched a &f🧨 "
                + "&cFireball!");
        Vars.setTemp("-ChargingFireballVow::" + uuid, false);
        Object bar = Vars.getTemp("-Fireball::BarVow::" + uuid);
        if (bar instanceof BossBar b) {
            player.hideBossBar(b);
        }
        player.setInvulnerable(true);
        INVULN_PLAYERS.add(uuid);
        // Skript `make player shoot a fireball at speed 4`
        LargeFireball fireball =
                player.launchProjectile(LargeFireball.class);
        if (fireball != null) {
            fireball.setVelocity(
                    player.getEyeLocation().getDirection().normalize()
                            .multiply(4));
            UUID fbId = fireball.getUniqueId();
            Vars.setTemp("-vowfb::" + fbId, true);
            Bukkit.getScheduler().runTaskLater(BlissMP.getInstance(),
                    () -> Vars.deleteTemp("-vowfb::" + fbId), 200L);
        }
        Object display = Vars.getTemp("-fireDisplayVow::" + uuid);
        if (display instanceof Entity entity && !entity.isDead()) {
            entity.remove();
        }
        // NOTE: the original's `delete {-vowfb::%uuid of event-projectile%}`
        // never parsed in Skript (no event-projectile on a click) — omitted.
        Vars.setTemp("-Sun", player);
        Bukkit.getScheduler().runTaskLater(BlissMP.getInstance(), () -> {
            INVULN_PLAYERS.remove(uuid);
            if (player.isOnline()) {
                player.setInvulnerable(false);
            }
        }, 2L);
        Bukkit.getScheduler().runTaskLater(BlissMP.getInstance(), () -> {
            Vars.deleteTemp("-Sun");
        }, 7L * 20L);
        return true;
    }

    // ------------------------------------------------------------------
    // vowpurple show
    // ------------------------------------------------------------------

    /** Skript {@code vowpurple(loc, duration = 140)}. */
    public static void vowpurple(Location loc, double duration) {
        playAt(loc, "entity.blaze.shoot", 3f, 0.6f);
        playAt(loc, "item.firecharge.use", 3f, 0.5f);

        int id = 1;
        Object counter = Vars.getTemp("-vowpurple::id");
        if (counter instanceof Number n) {
            id = n.intValue() + 1;
        }
        Vars.setTemp("-vowpurple::id", id);

        // the trail lines get picked once so they stay the same the whole time
        for (int i = 1; i <= 30; i++) {
            double tilt = rnd(0, 20);
            double length = rnd(6, 8.5);
            if (chance(45)) {
                tilt = rnd(20, 45);
                length = rnd(4, 6);
                if (chance(40)) {
                    tilt = rnd(45, 70);
                    length = rnd(2, 3.5);
                }
            }
            Vars.setTemp("-vowpurple::" + id + "::yaw::" + i, rnd(0, 360));
            Vars.setTemp("-vowpurple::" + id + "::tilt::" + i, tilt);
            Vars.setTemp("-vowpurple::" + id + "::length::" + i, length);
            Vars.setTemp("-vowpurple::" + id + "::spread::" + i,
                    rnd(0, 0.35));
        }
        Vars.setTemp("-vowpurple::active::" + id, loc);

        final int showId = id;
        final long[] tick = {0};
        final long maxTicks = (long) duration;
        final BukkitTask[] loop = new BukkitTask[1];
        loop[0] = Bukkit.getScheduler().runTaskTimer(BlissMP.getInstance(),
                () -> {
                    if (tick[0] >= maxTicks) {
                        loop[0].cancel();
                        Vars.deleteTemp("-vowpurple::" + showId + "::*");
                        Vars.deleteTemp("-vowpurple::active::" + showId);
                        // "for testing so you can see it … only happens on a
                        // totem pop" — kept, as the comment says it should go
                        vowpurpleend(loc);
                        return;
                    }
                    vowpurpleTick(loc, tick[0], showId);
                    if (tick[0] % 10 == 0) {
                        playAt(loc, "block.fire.ambient", 2.5f, 0.7f);
                    }
                    tick[0]++;
                }, 0L, 1L);
    }

    private static void playAt(Location loc, String key, float volume,
                               float pitch) {
        if (loc == null || loc.getWorld() == null) {
            return;
        }
        Sound sound = Sound.sound(
                Bliss.soundKey(key),
                Sound.Source.MASTER, volume, pitch);
        for (Player viewer : loc.getWorld().getPlayers()) {
            viewer.playSound(sound, loc.getX(), loc.getY(), loc.getZ());
        }
    }

    /** Skript {@code vowpurpleend(loc)} — expanding shockwave rings. */
    public static void vowpurpleend(Location loc) {
        List<Player> players = playersWithin(loc, 120);
        double s = 2;

        Location ground = loc.clone();
        for (int i = 0; i < 64; i++) {
            if (ground.getBlock().getType().isSolid()) {
                break; // Skript `stop loop`
            }
            ground = ground.clone().subtract(0, 1, 0);
        }
        ground = new Location(loc.getWorld(),
                loc.getX(),
                Math.floor(ground.getY()) + 1.1,
                loc.getZ());
        final Location groundFinal = ground;

        final double[] radiusBox = {1.2 * s};
        final int[] ring = {0};
        final BukkitTask[] task = new BukkitTask[1];
        task[0] = Bukkit.getScheduler().runTaskTimer(BlissMP.getInstance(),
                () -> {
                    if (ring[0] >= 9) {
                        task[0].cancel();
                        return;
                    }
                    double radius = radiusBox[0];
                    int numParticles = (int) Math.floor(
                            (2 * Math.PI * radius) / 1.3);
                    for (int i = 1; i <= numParticles; i++) {
                        double angle = i * 360.0 / numParticles;
                        Vector v = spherical(radius, angle, 0);
                        draw(Particle.SONIC_BOOM, groundFinal.clone().add(v), 1,
                                0, 0, 0, 0, null, players);
                        // dark smoke and purple sparkles in the wave
                        Location at = groundFinal.clone().add(v);
                        at.setY(at.getY() + rnd(0, 1.2));
                        double size = rnd(2.5, 4);
                        draw(Particle.DUST_COLOR_TRANSITION, at, 1,
                                0, 0, 0, 0,
                                new Particle.DustTransition(
                                        Color.fromRGB(30, 28, 32),
                                        Color.fromRGB(60, 58, 62),
                                        (float) size),
                                players);
                        if (chance(40)) {
                            draw(Particle.WITCH, at, 1, 0, 0, 0, 0, null,
                                    players);
                        }
                    }
                    for (int i = 0; i < 12; i++) {
                        Vector up = spherical(rnd(0, radius), rnd(0, 360), 0);
                        Location at = groundFinal.clone().add(up);
                        at.setY(at.getY() + rnd(3, 6));
                        draw(Particle.CHERRY_LEAVES, at, 0, 0, 0, 0, 0, null,
                                players);
                    }
                    radiusBox[0] += 0.9 * s;
                    ring[0]++;
                }, 0L, 1L);
    }

    /** Skript {@code vowpurpletick(loc, tick, id)} — one frame of the ball. */
    private static void vowpurpleTick(Location loc, long tick, int id) {
        List<Player> players = playersWithin(loc, 120);
        if (players.isEmpty()) {
            return;
        }
        double s = 2;

        // ball
        double radius = 1.65 * s;
        Location center = loc.clone().subtract(0, 0.27 * s, 0);
        for (int i = 0; i < 55 * s; i++) {
            double dist = radius * Math.cbrt(rnd(0, 1)) * rnd(0.9, 1.12);
            double size = rnd(0.8, 1.3);
            double yaw = rnd(0, 360);
            double pitch = asind(rnd(-1, 1));
            Vector v = spherical(dist, yaw, pitch);
            Color color = Color.fromRGB(255, 0, 255);
            if (chance(30)) {
                color = Color.fromRGB(170, 0, 255);
            }
            draw(Particle.DUST_COLOR_TRANSITION, center.clone().add(v), 1,
                    0, 0, 0, 0,
                    new Particle.DustTransition(color, color,
                            (float) (size * s)),
                    players);
        }
        for (int i = 0; i < 2 * s; i++) {
            double dist = radius * rnd(0, 0.85);
            double yaw = rnd(0, 360);
            double pitch = asind(rnd(-1, 1));
            Vector v = spherical(dist, yaw, pitch);
            double size = rnd(0.5, 1.5);
            if (chance(20)) {
                size = rnd(1.8, 2.6);
            }
            Color bk = Color.fromRGB(0, 0, 0);
            if (chance(25)) {
                bk = Color.fromRGB(62, 59, 66);
            }
            draw(Particle.DUST_COLOR_TRANSITION, center.clone().add(v), 1,
                    0, 0, 0, 0,
                    new Particle.DustTransition(bk, bk, (float) (size * s)),
                    players);
        }
        for (int i = 0; i < s; i++) {
            double dist = radius * rnd(0.7, 1);
            double yaw = rnd(0, 360);
            double pitch = asind(rnd(-1, 1));
            Location at = center.clone().add(spherical(dist, yaw, pitch));
            draw(Particle.CHERRY_LEAVES, at, 0, 0, 0, 0, 0, null, players);
        }
        if (tick % 2 == 0) {
            for (int i = 0; i < s; i++) {
                double dist = radius * rnd(0.7, 1);
                double yaw = rnd(0, 360);
                double pitch = asind(rnd(-1, 1));
                Location at = center.clone().add(spherical(dist, yaw, pitch));
                draw(Particle.EXPLOSION, at, 0, 1, 0, 0, 1, null, players);
            }
        }

        // black ring
        int numParticles = (int) Math.floor(9 * s);
        for (int i = 1; i <= numParticles; i++) {
            double angle = i * 360.0 / numParticles;
            angle += tick * 3;
            double r = rnd(3.95, 4.05) * s;
            Vector v = spherical(r, angle, 0);
            double size = rnd(0.3, 0.6);
            if (chance(5)) {
                size = rnd(0.8, 1);
            }
            Color bk = Color.fromRGB(0, 0, 0);
            if (chance(25)) {
                bk = Color.fromRGB(62, 59, 66);
            }
            draw(Particle.DUST_COLOR_TRANSITION, loc.clone().add(v), 1,
                    0, 0, 0, 0,
                    new Particle.DustTransition(bk, bk, (float) (size * s)),
                    players);
        }

        // petal ring
        numParticles = (int) Math.floor(3 * s);
        for (int i = 1; i <= numParticles; i++) {
            double angle = i * 360.0 / numParticles;
            angle -= tick * 4;
            double r = rnd(2.75, 2.85) * s;
            Location at = loc.clone().add(spherical(r, angle, 0));
            draw(Particle.CHERRY_LEAVES, at, 0, 0, 0, 0, 0, null, players);
        }

        // trails
        double up = 1.2 * s;
        Location top = loc.clone().add(0, up, 0);
        for (int i = 1; i <= 30; i++) {
            Object yawObj = Vars.getTemp(
                    "-vowpurple::" + id + "::yaw::" + i);
            if (!(yawObj instanceof Number)) {
                continue;
            }
            double yaw = ((Number) yawObj).doubleValue();
            double tilt = number(Vars.getTemp(
                    "-vowpurple::" + id + "::tilt::" + i));
            double spread = radius * number(Vars.getTemp(
                    "-vowpurple::" + id + "::spread::" + i));
            double len = number(Vars.getTemp(
                    "-vowpurple::" + id + "::length::" + i)) * s;
            Vector base = spherical(spread, yaw, 0);
            Location start = top.clone().add(base);
            for (int j = 0; j < 4; j++) {
                double d = rnd(0, len);
                if (chance(50)) {
                    d = rnd(0, len / 2);
                }
                double out = sind(tilt) * d;
                double h = cosd(tilt) * d;
                Vector v = spherical(out, yaw, 0);
                Location at = start.clone().add(0, h, 0).add(v);
                if (chance(15)) {
                    draw(Particle.CHERRY_LEAVES, at, 0, 0, 0, 0, 0, null,
                            players);
                } else if (chance(8)) {
                    draw(Particle.WAX_OFF, at, 1, 0, 0, 0, 0, null, players);
                } else {
                    double size = rnd(0.4, 1.2);
                    Color bk = Color.fromRGB(0, 0, 0);
                    if (chance(25)) {
                        bk = Color.fromRGB(62, 59, 66);
                    }
                    if (chance(30)) {
                        bk = Color.fromRGB(255, 0, 255);
                    }
                    draw(Particle.DUST_COLOR_TRANSITION, at, 1, 0, 0, 0, 0,
                            new Particle.DustTransition(bk, bk,
                                    (float) (size * s)),
                            players);
                }
            }
        }

        // loose petals
        for (int i = 0; i < 6 * s; i++) {
            Vector v = new Vector(rnd(-17, 17) * s, rnd(-11, 4) * s,
                    rnd(-17, 17) * s);
            Location at = loc.clone().add(v);
            draw(Particle.CHERRY_LEAVES, at, 0, 0, 0, 0, 0, null, players);
        }
    }

    private static double number(Object v) {
        return v instanceof Number n ? n.doubleValue() : 0;
    }

    private static List<Player> playersWithin(Location center, double radius) {
        List<Player> result = new ArrayList<>();
        double r2 = radius * radius;
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getWorld().equals(center.getWorld())
                    && player.getLocation().distanceSquared(center) <= r2) {
                result.add(player);
            }
        }
        return result;
    }

    // ------------------------------------------------------------------
    // events
    // ------------------------------------------------------------------

    private final class VowListener implements Listener {

        /** Left click — start the charge, or launch when already charging. */
        @EventHandler
        public void onLeftClick(PlayerInteractEvent event) {
            if (event.getHand() != EquipmentSlot.HAND) {
                return;
            }
            Action action = event.getAction();
            if (action != Action.LEFT_CLICK_AIR
                    && action != Action.LEFT_CLICK_BLOCK) {
                return;
            }
            Player player = event.getPlayer();
            // file order: charge handler first, shoot handler second
            if (startCharge(player)) {
                return;
            }
            shoot(player);
        }

        /** {@code on death} — the sun's victim. */
        @EventHandler
        public void onSunKill(EntityDeathEvent event) {
            if (!(event instanceof org.bukkit.event.entity.PlayerDeathEvent pd)) {
                return;
            }
            Object sun = Vars.getTemp("-Sun");
            if (sun instanceof Player killer
                    && killer.equals(event.getEntity().getKiller())) {
                pd.deathMessage(Component.text(
                        event.getEntity().getName()
                                + " flew too close to the sun"));
            }
        }

        /** {@code on death} — tear down the victim's charging state. */
        @EventHandler
        public void onVictimDeath(EntityDeathEvent event) {
            if (!(event.getEntity() instanceof Player victim)) {
                return;
            }
            UUID uuid = victim.getUniqueId();
            Object bar = Vars.getTemp("-Fireball::BarVow::" + uuid);
            if (bar instanceof BossBar b) {
                victim.hideBossBar(b);
            }
            Vars.setTemp("-ChargingFireballVow::" + uuid, false);
            Object display = Vars.getTemp("-fireDisplayVow::" + uuid);
            if (display instanceof Entity entity && !entity.isDead()) {
                entity.remove();
            }
        }

        /** {@code on projectile hit} — impact force from the meter (tracked Vow LargeFireballs only). */
        @EventHandler
        public void onProjectileHit(ProjectileHitEvent event) {
            if (!(event.getEntity() instanceof LargeFireball fireball)) {
                return;
            }
            UUID fbId = fireball.getUniqueId();
            if (!Boolean.TRUE.equals(Vars.getTemp("-vowfb::" + fbId))) {
                return;
            }
            Vars.deleteTemp("-vowfb::" + fbId);
            if (!(fireball.getShooter() instanceof Player shooter)) {
                return;
            }
            // bare Skript line `shooter is {-Sun}` guards the rest
            Object sun = Vars.getTemp("-Sun");
            if (sun == null || !sun.equals(shooter)) {
                return;
            }
            double vowBar = barPercent(
                    Vars.getTemp("-Fireball::BarVow::"
                            + shooter.getUniqueId()));
            float power = 0f;
            if (vowBar >= 0 && vowBar <= 10) power = 3.5f;
            else if (vowBar > 10 && vowBar <= 20) power = 4f;
            else if (vowBar > 20 && vowBar <= 30) power = 4.5f;
            else if (vowBar > 30 && vowBar <= 40) power = 5f;
            else if (vowBar > 40 && vowBar <= 50) power = 6.5f;
            else if (vowBar > 50 && vowBar <= 60) power = 7f;
            else if (vowBar > 60 && vowBar <= 70) power = 7.5f;
            else if (vowBar > 70 && vowBar <= 80) power = 8f;
            else if (vowBar > 80 && vowBar <= 100) power = 8.5f;
            if (power <= 0f) {
                return;
            }
            Location impact = fireball.getLocation();
            boolean breakBlocks = !Boolean.FALSE.equals(Vars.getTemp("-Options::Fireball::BreakBlocks"));
            Vars.setTemp("-vowfb::exploding", true);
            try {
                impact.getWorld().createExplosion(impact, power, breakBlocks, breakBlocks);
            } finally {
                Vars.deleteTemp("-vowfb::exploding");
            }
            if (vowBar > 80 && vowBar <= 100) {
                vowpurple(impact, 30);
            }
        }

        /** {@code on damage} — block-explosion damage table (scoped to active Vow explosion). */
        @EventHandler
        public void onBlockExplosionDamage(EntityDamageEvent event) {
            if (event.getCause() != EntityDamageEvent.DamageCause.BLOCK_EXPLOSION) {
                return;
            }
            if (!Boolean.TRUE.equals(Vars.getTemp("-vowfb::exploding"))) {
                return;
            }
            Object sunObj = Vars.getTemp("-Sun");
            if (!(sunObj instanceof Player sun)) {
                return;
            }
            event.setCancelled(true);
            if (!(event.getEntity() instanceof Player victim)
                    || victim.equals(sun)) {
                return;
            }
            if (Bliss.isTrusted(sun, victim)) {
                return;
            }
            UUID victimUuid = victim.getUniqueId();
            if (Vars.isTempSet("-Fireball::HitCooldown::" + victimUuid)) {
                return;
            }
            Object fireBar = Vars.getTemp(
                    "-Fireball::BarVow::" + sun.getUniqueId());
            if (fireBar instanceof BossBar) {
                double vowBar = barPercent(fireBar);
                if (vowBar >= 0 && vowBar <= 10) {
                    Bliss.tDamage(sun, victim, 0.5, "normal", 60);
                } else if (vowBar > 10 && vowBar <= 20) {
                    Bliss.tDamage(sun, victim, 1, "normal", 60);
                } else if (vowBar > 20 && vowBar <= 30) {
                    Bliss.tDamage(sun, victim, 1.5, "normal", 60);
                } else if (vowBar > 30 && vowBar <= 40) {
                    Bliss.tDamage(sun, victim, 2, "normal", 60);
                } else if (vowBar > 40 && vowBar <= 50) {
                    Bliss.tDamage(sun, victim, 2.5, "normal", 60);
                } else if (vowBar > 50 && vowBar <= 60) {
                    Bliss.tDamage(sun, victim, 2.75, "normal", 60);
                } else if (vowBar > 60 && vowBar <= 70) {
                    Bliss.tDamage(sun, victim, 3, "normal", 60);
                } else if (vowBar > 70 && vowBar <= 80) {
                    Bliss.tDamage(sun, victim, 3.5, "normal", 60);
                } else if (vowBar > 80 && vowBar <= 90) {
                    Bliss.tDamage(sun, victim, 4, "normal", 60);
                } else if (vowBar > 90 && vowBar <= 100) {
                    Bliss.tDamage(sun, victim, 4.5, "normal", 60);
                }
            }
            Vars.setTemp("-Fireball::HitCooldown::" + victimUuid, true);
            Bukkit.getScheduler().runTaskLater(BlissMP.getInstance(), () ->
                    Vars.deleteTemp(
                            "-Fireball::HitCooldown::" + victimUuid),
                    2L * 20L);
        }

        /** {@code on resurrect attempt} — totem pop pops the purple ball. */
        @EventHandler
        public void onResurrect(EntityResurrectEvent event) {
            if (event.isCancelled()) {
                return;
            }
            if (!(event.getEntity() instanceof Player player)) {
                return;
            }
            List<Object> active = Vars.getTempList("-vowpurple::active::*");
            if (active == null) {
                return;
            }
            for (Object entry : active) {
                if (!(entry instanceof Location purpleLoc)) {
                    continue;
                }
                if (!Bliss.sameWorld(purpleLoc, player.getLocation())) {
                    continue;
                }
                if (purpleLoc.distance(player.getLocation()) <= 8) {
                    vowpurpleend(player.getLocation());
                    return; // Skript `stop`
                }
            }
        }

        @EventHandler
        public void onQuit(org.bukkit.event.player.PlayerQuitEvent event) {
            cleanupPlayerVowState(event.getPlayer());
        }
    }
}
