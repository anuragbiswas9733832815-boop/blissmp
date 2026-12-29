package com.blissmp.features.mythical.prismatic;

import com.blissmp.BlissMP;
import com.blissmp.features.dev.HonoredControlRoom;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerInputEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.util.Vector;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.HashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.Map;
import java.util.UUID;

/** Initial updated Prismatic Edge mana and combo implementation. */
public final class PrismaticEdge implements Listener {
    private static final String PREFIX = "bcfg::prismaticedge::";
    private static final NamespacedKey REACH = new NamespacedKey("blissmp", "prismatic_edge_reach");
    private final Map<UUID, EdgeState> players = new HashMap<>();
    private final List<Trail> trails = new ArrayList<>();
    private final PrismaticEdgeHud hud = new PrismaticEdgeHud();
    private final PrismaticEdgeStarVisuals starVisuals = new PrismaticEdgeStarVisuals();
    private BlissMP plugin;
    private PrismaticEdgeDisplays displays;
    private PrismaticCarveRecovery carveRecovery;
    private PrismaticCarving carving;
    private final PrismaticCarveWorld carveWorld = new PrismaticCarveWorld();
    private boolean recoveringCarve;
    private boolean carveWarningLogged;
    private boolean enabled;
    private static final Color[] COLORS = {
            Color.fromRGB(241, 1, 3), Color.fromRGB(254, 253, 23),
            Color.fromRGB(254, 129, 32), Color.fromRGB(254, 4, 180),
            Color.fromRGB(239, 239, 239), Color.fromRGB(14, 201, 18),
            Color.fromRGB(160, 31, 255), Color.fromRGB(94, 215, 255)
    };

    private static final class Trail {
        final LivingEntity target;
        int remaining;
        Trail(LivingEntity target, int remaining) { this.target = target; this.remaining = remaining; }
    }

    private static final class EdgeState {
        double charge;
        int decay;
        int combo;
        int lastHitTick;
        int parryAtTick = -1;
        int lastRightClickTick = -1;
        long parryCooldownUntil;
        int riposteAtTick = -1;
        boolean ownDamage;
        boolean forwardHeld;
        int forwardTapTick = -1;
        int lastDashTick = -1;
        int dashCount;
        int dashBreakRemaining;
        int spinArmedTick = -1;
        long spinCooldownUntil;
        int spinAge;
        double spinX, spinZ;
        Location spinOrigin;
        double spinProgress;
        boolean debugSpin;
        int lastLongClick = -1;
        long longCooldownUntil;
        int lastMiniTick = -1;
    }

    public void enable(BlissMP plugin) {
        this.plugin = plugin;
        this.displays = new PrismaticEdgeDisplays(plugin);
        this.enabled = true;
        try {
            carveRecovery = new PrismaticCarveRecovery(new PrismaticCarveJournal(
                    plugin.getDataFolder().toPath().resolve("prismatic-carve-journal.dat")));
            recoveringCarve = !carveRecovery.pending().isEmpty();
            recoverCarve(true);
            carving = new PrismaticCarving(plugin, carveRecovery, () -> !recoveringCarve);
            plugin.getServer().getPluginManager().registerEvents(carving, plugin);
        } catch (java.io.IOException ex) {
            plugin.getLogger().severe("Cannot load Prismatic carving journal; terrain carving remains disabled: " + ex.getMessage());
            carveRecovery = null;
        }
        defaultValue("reachEnabled", true);
        defaultValue("reachBase", 3);
        defaultValue("reachStep", .25);
        defaultValue("reachMax", 5);
        defaultValue("comboWindow", 40);
        defaultValue("manaPerHit", 1);
        defaultValue("decayTicks", 40);
        defaultValue("parryItemCd", 15);
        defaultValue("parryPerfect", 8);
        defaultValue("parryWindow", 18);
        defaultValue("parryWeakMult", .5);
        defaultValue("parryCost", 1);
        defaultValue("cdMult", 1);
        defaultValue("riposteTicks", 40);
        defaultValue("slashRange", 16);
        defaultValue("slashDamage", 6);
        defaultValue("riposteLaunch", 1.6);
        defaultValue("riposteTrailTicks", 30);
        defaultValue("dashTapTicks", 7);
        defaultValue("dashCharge", .25);
        defaultValue("dashSpeed", 1.25);
        defaultValue("dashUp", .22);
        defaultValue("dashChainTicks", 50);
        defaultValue("dashesForSpin", 3);
        defaultValue("spinWindow", 30);
        defaultValue("spinCharge", 1);
        defaultValue("spinCd", 0);
        defaultValue("spinSpeed", 2);
        defaultValue("spinTicks", 12);
        defaultValue("longDamage", 3.5);
        defaultValue("longRadius", 7);
        defaultValue("longDblWindow", 12);
        defaultValue("longCd", 0);
        defaultValue("en-PEdgeLong", true);
        defaultValue("hudBar", true);
        defaultValue("hudCrosshair", true);
        defaultValue("hudDisplays", false);
        defaultValue("hudPrivate", true);
        defaultValue("sparkModel", "");
        defaultValue("carve", true);
        defaultValue("carvelen", 6);
        defaultValue("regen", 200);
        defaultValue("hitSlashCd", .4);
        defaultValue("hitSlashPlayersOnly", true);
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    private void carve(Player player, boolean worldSlash) {
        if (carving == null || Boolean.FALSE.equals(Vars.get(PREFIX + "carve"))) return;
        int length = (int) setting("carvelen", 6, 0, 32);
        long regen = (long) setting("regen", 200, 0, 12000);
        carving.carve(player, worldSlash, length, regen);
    }

    private void recoverCarve(boolean force) {
        if (carveRecovery == null) return;
        try {
            carveRecovery.recover(carveWorld, System.currentTimeMillis(), force);
            if (carveRecovery.pending().isEmpty()) recoveringCarve = false;
            carveWarningLogged = false;
        } catch (java.io.IOException ex) {
            if (!carveWarningLogged) {
                plugin.getLogger().severe("Prismatic terrain recovery deferred; journal retained: " + ex.getMessage());
                carveWarningLogged = true;
            }
        }
    }

    private static void defaultValue(String key, Object value) {
        if (!Vars.isSet(PREFIX + key)) Vars.set(PREFIX + key, value);
    }

    private static double setting(String key, double fallback, double min, double max) {
        return PrismaticEdgeMath.config(Vars.get(PREFIX + key), fallback, min, max);
    }

    private static boolean holding(Player player) {
        ItemStack item = player.getInventory().getItemInMainHand();
        return item.getType() == Material.NETHERITE_SWORD && Bliss.hasCustomModelData(item.getItemMeta(), 13);
    }

    private static boolean allowed(Player player) {
        return player.isOnline() && !player.isDead() && holding(player) && HonoredControlRoom.pEdgeAllowed(player);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player player) || !allowed(player)) return;
        EdgeState st = players.computeIfAbsent(player.getUniqueId(), ignored -> new EdgeState());
        if (st.ownDamage) return;
        st.charge = PrismaticEdgeMath.charge(st.charge, setting("manaPerHit", 1, 0, 9));
        st.decay = 0;
        Vars.setTemp("-pedge::charge::" + player.getUniqueId(), st.charge);
        if (event.getEntity() instanceof LivingEntity && !Boolean.FALSE.equals(Vars.get(PREFIX + "reachEnabled"))) {
            int now = Bukkit.getCurrentTick();
            int window = (int) setting("comboWindow", 40, 0, 1200);
            st.combo = st.combo == 0 ? 1 : PrismaticEdgeMath.nextCombo(st.combo, now - st.lastHitTick, window);
            st.lastHitTick = now;
            applyReach(player, st.combo);
        }
        boolean hadRiposte = st.riposteAtTick >= 0;
        triggerRiposte(player, st);
        if (!hadRiposte && (event.getCause() == org.bukkit.event.entity.EntityDamageEvent.DamageCause.ENTITY_ATTACK
                || event.getCause() == org.bukkit.event.entity.EntityDamageEvent.DamageCause.ENTITY_SWEEP_ATTACK)
                && (event.getEntity() instanceof Player || Boolean.FALSE.equals(Vars.get(PREFIX + "hitSlashPlayersOnly")))) {
            int now = Bukkit.getCurrentTick();
            if (PrismaticEdgeMath.miniReady(st.lastMiniTick, now, setting("hitSlashCd", .4, 0, 60) * 20)) {
                st.lastMiniTick = now;
                miniSlash(player);
            }
        }
    }

    private void miniSlash(Player player) {
        Location eye = player.getEyeLocation();
        Vector[] axes = viewAxes(player);
        Entity target = player.getTargetEntity(8);
        double radius = target == null ? 3 : Math.max(.5, Math.min(8, eye.distance(target.getLocation())));
        int points = (int) Math.floor(32 * radius);
        ThreadLocalRandom random = ThreadLocalRandom.current();
        double roll = Math.toRadians((random.nextDouble() < .58 ? 0 : 180)
                + (random.nextDouble() - random.nextDouble()) * 80);
        Vector axis = axes[1].clone().multiply(Math.cos(roll)).add(axes[2].clone().multiply(Math.sin(roll)));
        player.playSound(eye, "prismatic:prismaticblade.slash", 1f, 1f);
        for (int i = 0; i < points; i++) {
            double angle = Math.PI * i / points;
            Location point = eye.clone().add(axis.clone().multiply(radius * Math.cos(angle)))
                    .add(axes[0].clone().multiply(radius * Math.sin(angle)));
            float size = (float) (.2 + 1.8 * Math.min(i, points - i) / Math.max(1, points / 2));
            Particle.DustOptions dust = new Particle.DustOptions(Color.fromRGB(100, 100, 100), size);
            point.getWorld().spawnParticle(Particle.DUST, point, 1, 0, 0, 0, 0, dust, true);
            if (size > .7) point.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, point, 1,
                    size * .05, size * .05, size * .05, 0);
        }
    }

    @EventHandler
    public void onRightClick(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || (event.getAction() != Action.RIGHT_CLICK_AIR
                && event.getAction() != Action.RIGHT_CLICK_BLOCK)) return;
        Player player = event.getPlayer();
        if (!allowed(player)) return;
        EdgeState st = players.get(player.getUniqueId());
        if (st == null) return;
        int now = Bukkit.getCurrentTick();
        if (st.lastRightClickTick == now) return;
        st.lastRightClickTick = now;
        if (st.charge <= 0 || now < st.parryCooldownUntil) return;
        double seconds = setting("parryItemCd", 15, 0, 600);
        double mult = setting("cdMult", 1, 0, 10);
        long ticks = PrismaticEdgeMath.cooldownTicks(seconds, mult);
        st.parryCooldownUntil = now + ticks;
        if (seconds > 0) {
            Vars.setTemp("-pedge::cd::" + player.getUniqueId() + "::Parry", st.parryCooldownUntil);
            Bliss.setDCooldown("PEdgeParry::" + player.getUniqueId(), (long) (seconds * mult * 1000));
        }
        st.parryAtTick = now;
        player.playSound(player.getLocation(), "prismatic:prismaticblade.unsheathe", .6f, 1f);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onParry(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        EdgeState st = players.get(player.getUniqueId());
        if (st == null || st.parryAtTick < 0) return;
        int elapsed = Bukkit.getCurrentTick() - st.parryAtTick;
        st.parryAtTick = -1; // A hit consumes the window, including late hits.
        if (!holding(player)) return;
        int perfect = (int) setting("parryPerfect", 8, 0, 1200);
        int window = (int) setting("parryWindow", 18, 0, 1200);
        switch (PrismaticEdgeMath.parryResult(elapsed, perfect, window)) {
            case PERFECT -> {
                event.setCancelled(true);
                st.charge = PrismaticEdgeMath.charge(st.charge, -setting("parryCost", 1, 0, 9));
                st.decay = 0;
                st.riposteAtTick = Bukkit.getCurrentTick();
                Vars.setTemp("-pedge::charge::" + player.getUniqueId(), st.charge);
                player.playSound(player.getLocation(), "prismatic:prismaticblade.parry.perfect", 1f, 1f);
                flash(player);
                parryStar(player, true);
            }
            case WEAK -> {
                event.setDamage(event.getDamage() * setting("parryWeakMult", .5, 0, 10));
                player.playSound(player.getLocation(), "prismatic:prismaticblade.parry", 1f, 1f);
                parryStar(player, false);
            }
            case NONE -> { }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onSwing(PlayerAnimationEvent event) {
        Player player = event.getPlayer();
        if (!allowed(player)) return;
        EdgeState st = players.get(player.getUniqueId());
        if (st == null) return;
        if (st.riposteAtTick >= 0) {
            triggerRiposte(player, st);
            return;
        }
        if (!triggerSpin(player, st)) longClick(player, st);
    }

    private void longClick(Player player, EdgeState st) {
        if (Boolean.FALSE.equals(Vars.get(PREFIX + "en-PEdgeLong")) || st.charge < 9) {
            st.lastLongClick = -1;
            return;
        }
        int now = Bukkit.getCurrentTick();
        int window = (int) setting("longDblWindow", 12, 0, 1200);
        if (!PrismaticEdgeMath.longDoubleClick(st.lastLongClick, now, window)) {
            st.lastLongClick = now;
            return;
        }
        st.lastLongClick = -1;
        if (now < st.longCooldownUntil) return;
        double seconds = setting("longCd", 0, 0, 600);
        double mult = setting("cdMult", 1, 0, 10);
        st.longCooldownUntil = now + PrismaticEdgeMath.cooldownTicks(seconds, mult);
        if (seconds > 0) {
            Vars.setTemp("-pedge::cd::" + player.getUniqueId() + "::Long", st.longCooldownUntil);
            Bliss.setDCooldown("PEdgeLong::" + player.getUniqueId(), (long) (seconds * mult * 1000));
        }
        st.charge = 0;
        st.decay = 0;
        Vars.setTemp("-pedge::charge::" + player.getUniqueId(), 0);
        longHit(player, st);
    }

    private void longHit(Player player, EdgeState st) {
        Location origin = player.getLocation();
        double yaw = Math.toRadians(origin.getYaw());
        double fx = -Math.sin(yaw), fz = Math.cos(yaw);
        double radius = setting("longRadius", 7, 0, 32);
        double damage = setting("longDamage", 3.5, 0, 100);
        st.ownDamage = true;
        try {
            for (Entity entity : player.getNearbyEntities(radius, radius, radius)) {
                if (!(entity instanceof LivingEntity target) || target == player || target instanceof ArmorStand
                        || !target.isValid() || target.isDead()) continue;
                if (target instanceof Player other && (other.getGameMode() == GameMode.CREATIVE
                        || other.getGameMode() == GameMode.SPECTATOR || Bliss.isTrusted(player, other))) continue;
                Location at = target.getLocation();
                double x = at.getX() - origin.getX(), y = at.getY() - origin.getY(), z = at.getZ() - origin.getZ();
                if (origin.distanceSquared(at) <= radius * radius && PrismaticEdgeMath.inLongCone(fx, fz, x, y, z)) {
                    Bliss.tDamage(player, target, damage, "bypass", 60);
                }
            }
        } finally {
            st.ownDamage = false;
        }
        player.playSound(origin, "prismatic:prismaticblade.slash", 1f, 1f);
        carve(player, false);
        slashArc(player, false);
    }

    @EventHandler
    public void onInput(PlayerInputEvent event) {
        Player player = event.getPlayer();
        EdgeState st = players.get(player.getUniqueId());
        if (!allowed(player)) {
            if (st != null) st.forwardHeld = false;
            return;
        }
        if (st == null) st = players.computeIfAbsent(player.getUniqueId(), ignored -> new EdgeState());
        boolean forward = event.getInput().isForward();
        boolean pressed = forward && !st.forwardHeld;
        st.forwardHeld = forward;
        if (!pressed) return;
        int now = Bukkit.getCurrentTick();
        int tapWindow = (int) setting("dashTapTicks", 7, 0, 200);
        if (PrismaticEdgeMath.doubleTap(st.forwardTapTick, now, tapWindow)) {
            st.forwardTapTick = -1;
            dash(player, st, now);
        } else {
            st.forwardTapTick = now;
        }
    }

    private void dash(Player player, EdgeState st, int now) {
        double cost = setting("dashCharge", .25, 0, 9);
        if (st.charge < cost) return;
        st.charge = PrismaticEdgeMath.charge(st.charge, -cost);
        st.decay = 0;
        Vars.setTemp("-pedge::charge::" + player.getUniqueId(), st.charge);
        Vector direction = player.getEyeLocation().getDirection();
        double speed = setting("dashSpeed", 1.25, 0, 8);
        double hop = setting("dashUp", .22, 0, 4);
        player.setVelocity(new Vector(direction.getX() * speed,
                PrismaticEdgeMath.dashVertical(direction.getY(), speed, hop), direction.getZ() * speed));
        int chainWindow = (int) setting("dashChainTicks", 50, 0, 1200);
        st.dashCount = PrismaticEdgeMath.nextDashCount(st.dashCount, st.lastDashTick, now, chainWindow);
        st.lastDashTick = now;
        st.dashBreakRemaining = 6;
        if (st.dashCount >= (int) setting("dashesForSpin", 3, 1, 100)) st.spinArmedTick = now;
        player.playSound(player.getLocation(), "block.amethyst_block.step", 1f, 1f);
        player.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, player.getLocation().add(0, .4, 0),
                12, .35, .25, .35, .02);
    }

    private boolean triggerSpin(Player player, EdgeState st) {
        if (st.spinArmedTick < 0) return false;
        int now = Bukkit.getCurrentTick();
        int window = (int) setting("spinWindow", 30, 0, 1200);
        if (!PrismaticEdgeMath.riposteAvailable(now - st.spinArmedTick, window)) {
            st.spinArmedTick = -1;
            return false;
        }
        double cost = setting("spinCharge", 1, 0, 9);
        if (st.charge < cost || now < st.spinCooldownUntil) return false;
        double seconds = setting("spinCd", 0, 0, 600);
        double mult = setting("cdMult", 1, 0, 10);
        st.spinCooldownUntil = now + PrismaticEdgeMath.cooldownTicks(seconds, mult);
        if (seconds > 0) {
            Vars.setTemp("-pedge::cd::" + player.getUniqueId() + "::Spin", st.spinCooldownUntil);
            Bliss.setDCooldown("PEdgeSpin::" + player.getUniqueId(), (long) (seconds * mult * 1000));
        }
        st.spinArmedTick = -1;
        st.dashCount = 0;
        st.lastDashTick = -1;
        st.charge = PrismaticEdgeMath.charge(st.charge, -cost);
        st.decay = 0;
        Vars.setTemp("-pedge::charge::" + player.getUniqueId(), st.charge);
        st.debugSpin = false;
        startSpin(player, st);
        return true;
    }

    private void startSpin(Player player, EdgeState st) {
        double yaw = Math.toRadians(player.getLocation().getYaw());
        st.spinX = -Math.sin(yaw);
        st.spinZ = Math.cos(yaw);
        st.spinAge = 1;
        st.spinOrigin = player.getLocation().add(0, 1, 0);
        st.spinProgress = 0;
        player.startRiptideAttack(16, 0f, null);
        player.playSound(player.getLocation(), "item.trident.riptide_3", 1f, 1f);
    }

    private void tickSpin(Player player, EdgeState st) {
        if (st.spinAge <= 0) return;
        if (st.spinAge <= (int) setting("spinTicks", 12, 0, 40)) {
            double speed = setting("spinSpeed", 2, 0, 8);
            player.setVelocity(new Vector(st.spinX * speed, .12, st.spinZ * speed));
        }
        if (st.spinOrigin != null && st.spinOrigin.getWorld().equals(player.getWorld())) {
            Location current = player.getLocation();
            double progress = (current.getX() - st.spinOrigin.getX()) * st.spinX
                    + (current.getZ() - st.spinOrigin.getZ()) * st.spinZ;
            st.spinProgress = Math.max(st.spinProgress, Math.min(20, progress));
            spinSpiral(st);
        }
        if (++st.spinAge > 40) {
            st.spinAge = 0;
            st.spinOrigin = null;
            st.debugSpin = false;
        }
    }

    private void flash(Player source) {
        Component glyph = Component.text("").font(Key.key("skyboxes:fullscreen_title"))
                .color(TextColor.color(0xff8ae6));
        Title title = Title.title(glyph, Component.empty(), Title.Times.times(
                Duration.ZERO, Duration.ofMillis(100), Duration.ofMillis(450)));
        Location origin = source.getLocation();
        for (Player viewer : origin.getWorld().getPlayers()) {
            if (viewer.getLocation().distanceSquared(origin) <= 24 * 24) viewer.showTitle(title);
        }
    }

    /** Effects command deliberately does not apply charge or damage. Spin retains its scripted movement. */
    public boolean effect(Player player, String effect) {
        switch (effect.toLowerCase(java.util.Locale.ROOT)) {
            case "star" -> parryStar(player, true);
            case "spark" -> parryStar(player, false);
            case "mini" -> miniSlash(player);
            case "slash", "long" -> {
                player.playSound(player.getLocation(), "prismatic:prismaticblade.slash", 1f, 1f);
                carve(player, false);
                slashArc(player, false);
            }
            case "world" -> {
                player.playSound(player.getLocation(), "prismatic:prismaticblade.slash", 1f, .8f);
                flash(player);
                carve(player, true);
                slashArc(player, true);
            }
            case "spin" -> {
                EdgeState state = players.computeIfAbsent(player.getUniqueId(), ignored -> new EdgeState());
                state.debugSpin = true;
                startSpin(player, state);
            }
            default -> { return false; }
        }
        return true;
    }

    public void clearVisuals() {
        recoverCarve(true);
        trails.clear();
        starVisuals.clear();
        for (Player player : Bukkit.getOnlinePlayers()) {
            hud.hide(player);
            displays.hide(player);
        }
    }

    private void spinSpiral(EdgeState st) {
        for (double distance = 0; distance <= st.spinProgress; distance += .5) {
            double radius = 1.6 * (1 - distance / 20);
            double angle = distance * Math.PI * 12 / 20;
            for (int ribbon = 0; ribbon < 2; ribbon++) {
                double theta = angle + ribbon * Math.PI;
                double side = radius * Math.cos(theta);
                Location point = st.spinOrigin.clone().add(st.spinX * distance - st.spinZ * side,
                        radius * Math.sin(theta), st.spinZ * distance + st.spinX * side);
                point.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, point, 1, .03, .03, .03, 0);
            }
        }
    }

    private static Vector[] viewAxes(Player player) {
        Vector forward = player.getEyeLocation().getDirection().normalize();
        Vector right = forward.clone().crossProduct(new Vector(0, 1, 0));
        if (right.lengthSquared() < .000001) right = new Vector(1, 0, 0);
        right.normalize();
        return new Vector[]{forward, right, right.clone().crossProduct(forward).normalize()};
    }

    private void slashArc(Player player, boolean worldSlash) {
        Location eye = player.getEyeLocation();
        Vector[] axes = viewAxes(player);
        double roll = Math.toRadians(worldSlash ? 83.75 : 180 + ThreadLocalRandom.current().nextDouble(-28, 28));
        Vector axis = axes[1].clone().multiply(Math.cos(roll)).add(axes[2].clone().multiply(Math.sin(roll)));
        double[] layers = worldSlash ? new double[]{8, 7.2, 6.4} : new double[]{4, 3.6, 3.2};
        int steps = 80;
        for (double layer : layers) {
            for (int i = 0; i < steps; i++) {
                double width = .5 + 1.5 * Math.min(i, steps - i) / (steps / 2.0);
                double angle = Math.PI * i / steps;
                Location point = eye.clone().add(axis.clone().multiply(layer * width * Math.cos(angle)))
                        .add(axes[0].clone().multiply(layer * width * Math.sin(angle)));
                Color color = COLORS[ThreadLocalRandom.current().nextInt(COLORS.length)];
                Particle.DustTransition dust = new Particle.DustTransition(Color.fromRGB(233, 240, 234), color,
                        (float) Math.min(4, width));
                point.getWorld().spawnParticle(Particle.DUST_COLOR_TRANSITION, point, 1, 0, 0, 0, 0, dust, true);
                point.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, point, 1, 0, 0, 0, 0);
                point.getWorld().spawnParticle(Particle.WAX_OFF, point, 1, 0, 0, 0, 0);
            }
        }
    }

    private void parryStar(Player player, boolean perfect) {
        Vector[] axes = viewAxes(player);
        Location center = player.getEyeLocation().add(axes[0]);
        if (perfect) {
            Object configuredModel = Vars.get(PREFIX + "sparkModel");
            starVisuals.create(center, axes[1], axes[2], configuredModel instanceof String s ? s : "");
            player.playSound(center, "block.amethyst_block.chime", 3f, .6f);
            player.playSound(center, "block.amethyst_block.chime", 3f, .9f);
        }
        for (int i = 0; i < 64; i++) {
            double theta = 2 * Math.PI * i / 64;
            double x = PrismaticEdgeMath.starCoordinate(Math.cos(theta));
            double y = PrismaticEdgeMath.starCoordinate(Math.sin(theta));
            Location point = center.clone().add(axes[1].clone().multiply(2 * x))
                    .add(axes[2].clone().multiply(2 * y));
            point.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, point, 1, 0, 0, 0, 0);
            if (perfect && i % 4 == 0) {
                Particle.DustOptions dust = new Particle.DustOptions(COLORS[i % COLORS.length], 1.2f);
                point.getWorld().spawnParticle(Particle.DUST, point, 1, 0, 0, 0, 0, dust);
            }
        }
    }

    /** Use the server's player break pipeline so protection plugins can cancel each break. */
    private void breakFragile(Player player) {
        Location center = player.getLocation().add(0, 1, 0);
        int bx = center.getBlockX(), by = center.getBlockY(), bz = center.getBlockZ();
        for (int x = bx - 2; x <= bx + 2; x++) {
            for (int y = by - 2; y <= by + 2; y++) {
                if (y < player.getWorld().getMinHeight() || y >= player.getWorld().getMaxHeight()) continue;
                for (int z = bz - 2; z <= bz + 2; z++) {
                    if (!player.getWorld().isChunkLoaded(x >> 4, z >> 4)) continue;
                    double dx = x + .5 - center.getX(), dy = y + .5 - center.getY(), dz = z + .5 - center.getZ();
                    if (dx * dx + dy * dy + dz * dz > 1.6 * 1.6) continue;
                    Block block = player.getWorld().getBlockAt(x, y, z);
                    if (PrismaticEdgeMath.fragile(block.getType().name())) player.breakBlock(block);
                }
            }
        }
    }

    private void triggerRiposte(Player player, EdgeState st) {
        if (st.riposteAtTick < 0) return;
        int elapsed = Bukkit.getCurrentTick() - st.riposteAtTick;
        st.riposteAtTick = -1;
        int window = (int) setting("riposteTicks", 40, 0, 1200);
        if (!PrismaticEdgeMath.riposteAvailable(elapsed, window)) return;
        player.playSound(player.getLocation(), "prismatic:prismaticblade.slash.scraping", 10f, .1f);
        flash(player);
        player.playSound(player.getLocation(), "prismatic:prismaticblade.slash", 1f, .8f);
        carve(player, true);
        slashArc(player, true);
        // The Skript applies the hit one tick after the input.
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!enabled || !player.isOnline() || player.isDead() || players.get(player.getUniqueId()) != st) return;
            riposteHit(player, st);
        });
    }

    private void riposteHit(Player player, EdgeState st) {
        Location origin = player.getLocation();
        double yaw = Math.toRadians(origin.getYaw());
        double fx = -Math.sin(yaw), fz = Math.cos(yaw);
        double range = setting("slashRange", 16, 0, 32);
        double damage = setting("slashDamage", 6, 0, 100);
        double launch = setting("riposteLaunch", 1.6, 0, 10);
        int trailTicks = (int) setting("riposteTrailTicks", 30, 0, 200);
        st.ownDamage = true;
        try {
            for (Entity entity : player.getNearbyEntities(range, range, range)) {
                if (!(entity instanceof LivingEntity target) || target == player || target instanceof ArmorStand
                        || !target.isValid() || target.isDead()) continue;
                if (target instanceof Player other && (other.getGameMode() == GameMode.CREATIVE
                        || other.getGameMode() == GameMode.SPECTATOR || Bliss.isTrusted(player, other))) continue;
                Location at = target.getLocation();
                if (origin.distanceSquared(at) > range * range || !PrismaticEdgeMath.inRiposteCone(
                        fx, fz, at.getX() - origin.getX(), at.getZ() - origin.getZ())) continue;
                target.setNoDamageTicks(0);
                Vars.deleteTemp("iframeDmg::" + target.getUniqueId());
                Bliss.tDamage(player, target, damage, "bypass", 60);
                if (target.isValid() && !target.isDead()) {
                    target.setVelocity(new Vector(fx * 1.3, launch, fz * 1.3));
                    if (trailTicks > 0) trails.add(new Trail(target, trailTicks));
                }
            }
        } finally {
            st.ownDamage = false;
        }
    }

    private void tickTrails() {
        trails.removeIf(trail -> {
            if (!trail.target.isValid() || trail.target.isDead() || trail.remaining-- <= 0) return true;
            Location loc = trail.target.getLocation().add(0, 1, 0);
            Color color = COLORS[ThreadLocalRandom.current().nextInt(COLORS.length)];
            loc.getWorld().spawnParticle(Particle.DUST, loc, 14, .45, .9, .45, 0,
                    new Particle.DustOptions(color, 1.2f), true);
            loc.getWorld().spawnParticle(Particle.DUST, loc, 3, .6, .9, .6, 0,
                    new Particle.DustOptions(Color.fromRGB(215, 215, 222), 1.3f), true);
            return false;
        });
    }

    /** Admin controls shared with the existing /pedge handler. */
    public void setCharge(Player player, double charge) {
        EdgeState st = players.computeIfAbsent(player.getUniqueId(), ignored -> new EdgeState());
        st.charge = PrismaticEdgeMath.charge(0, charge);
        st.decay = 0;
        Vars.setTemp("-pedge::charge::" + player.getUniqueId(), st.charge);
    }

    public void clearCooldown(Player player) {
        EdgeState st = players.get(player.getUniqueId());
        if (st != null) {
            st.parryCooldownUntil = 0;
            st.spinCooldownUntil = 0;
            st.longCooldownUntil = 0;
            st.parryAtTick = -1;
        }
        Vars.deleteTemp("-pedge::cd::" + player.getUniqueId() + "::Spin");
        Vars.deleteTemp("Cooldown::PEdgeSpin::" + player.getUniqueId());
        Vars.deleteTemp("-pedge::cd::" + player.getUniqueId() + "::Long");
        Vars.deleteTemp("Cooldown::PEdgeLong::" + player.getUniqueId());
        Vars.deleteTemp("-pedge::cd::" + player.getUniqueId() + "::Parry");
        Vars.deleteTemp("Cooldown::PEdgeParry::" + player.getUniqueId());
    }

    public void tick() {
        if (Bukkit.getCurrentTick() % 20 == 0) recoverCarve(recoveringCarve);
        starVisuals.tick();
        tickTrails();
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (allowed(player)) players.computeIfAbsent(player.getUniqueId(), ignored -> new EdgeState());
        }
        for (var entry : players.entrySet()) {
            Player player = Bukkit.getPlayer(entry.getKey());
            EdgeState st = entry.getValue();
            if (player == null || !player.isOnline()) continue;
            if (!allowed(player)) {
                if (st.debugSpin && !player.isDead()) {
                    if (st.spinAge <= (int) setting("spinTicks", 12, 0, 40)) breakFragile(player);
                    tickSpin(player, st);
                } else {
                    st.spinAge = 0;
                    st.spinOrigin = null;
                    st.debugSpin = false;
                }
                hud.hide(player);
                displays.hide(player);
                resetCombo(player, st);
                st.parryAtTick = -1;
                st.riposteAtTick = -1;
                st.forwardHeld = false;
                st.forwardTapTick = -1;
                st.lastDashTick = -1;
                st.dashCount = 0;
                st.dashBreakRemaining = 0;
                st.spinArmedTick = -1;
                st.lastLongClick = -1;
                continue;
            }
            boolean breaking = st.dashBreakRemaining > 0 || (st.spinAge > 0
                    && st.spinAge <= (int) setting("spinTicks", 12, 0, 40));
            if (st.dashBreakRemaining > 0) st.dashBreakRemaining--;
            if (breaking && !player.isDead()) breakFragile(player);
            tickSpin(player, st);
            int now = Bukkit.getCurrentTick();
            if (st.parryAtTick >= 0 && now - st.parryAtTick > (int) setting("parryWindow", 18, 0, 1200)) {
                st.parryAtTick = -1;
            }
            if (st.parryCooldownUntil > 0 && now >= st.parryCooldownUntil) {
                st.parryCooldownUntil = 0;
                Vars.deleteTemp("-pedge::cd::" + entry.getKey() + "::Parry");
            }
            if (st.spinCooldownUntil > 0 && now >= st.spinCooldownUntil) {
                st.spinCooldownUntil = 0;
                Vars.deleteTemp("-pedge::cd::" + entry.getKey() + "::Spin");
            }
            if (st.longCooldownUntil > 0 && now >= st.longCooldownUntil) {
                st.longCooldownUntil = 0;
                Vars.deleteTemp("-pedge::cd::" + entry.getKey() + "::Long");
            }
            int window = (int) setting("comboWindow", 40, 0, 1200);
            if (st.combo > 0 && (Boolean.FALSE.equals(Vars.get(PREFIX + "reachEnabled"))
                    || Bukkit.getCurrentTick() - st.lastHitTick > window)) resetCombo(player, st);
            int decayTicks = (int) setting("decayTicks", 40, 0, 12000);
            if (st.charge > 0 && decayTicks > 0 && ++st.decay >= decayTicks) {
                st.decay = 0;
                st.charge = PrismaticEdgeMath.charge(st.charge, -1);
                Vars.setTemp("-pedge::charge::" + entry.getKey(), st.charge);
            }
            if (Boolean.TRUE.equals(Vars.get(PREFIX + "hudDisplays"))) {
                displays.update(player, st.charge, !Boolean.FALSE.equals(Vars.get(PREFIX + "hudPrivate")));
            } else displays.hide(player);
            hud.update(player, st.charge, Boolean.TRUE.equals(Vars.get(PREFIX + "hudBar")),
                    Boolean.TRUE.equals(Vars.get(PREFIX + "hudCrosshair")),
                    st.charge >= 9 && now >= st.longCooldownUntil);
        }
    }

    private void applyReach(Player player, int combo) {
        AttributeInstance attribute = player.getAttribute(Attribute.ENTITY_INTERACTION_RANGE);
        if (attribute == null) return;
        removeReach(attribute);
        double base = setting("reachBase", 3, 0, 16);
        double step = setting("reachStep", .25, 0, 4);
        double max = setting("reachMax", 5, 0, 16);
        double bonus = PrismaticEdgeMath.reachBonus(combo, base, step, max);
        if (bonus > 0) attribute.addTransientModifier(new AttributeModifier(REACH, bonus, AttributeModifier.Operation.ADD_NUMBER));
    }

    private static void removeReach(AttributeInstance attribute) {
        for (AttributeModifier modifier : attribute.getModifiers()) {
            if (REACH.equals(modifier.getKey())) attribute.removeModifier(modifier);
        }
    }

    private static void resetCombo(Player player, EdgeState st) {
        if (st.combo == 0) return;
        st.combo = 0;
        AttributeInstance attribute = player.getAttribute(Attribute.ENTITY_INTERACTION_RANGE);
        if (attribute != null) removeReach(attribute);
    }

    @EventHandler public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        hud.hide(player);
        displays.hide(player);
        EdgeState st = players.remove(player.getUniqueId());
        if (st != null) resetCombo(player, st);
        Vars.deleteTemp("-pedge::charge::" + player.getUniqueId());
        Vars.deleteTemp("-pedge::cd::" + player.getUniqueId() + "::Parry");
        Vars.deleteTemp("Cooldown::PEdgeParry::" + player.getUniqueId());
        Vars.deleteTemp("-pedge::cd::" + player.getUniqueId() + "::Spin");
        Vars.deleteTemp("Cooldown::PEdgeSpin::" + player.getUniqueId());
        Vars.deleteTemp("-pedge::cd::" + player.getUniqueId() + "::Long");
        Vars.deleteTemp("Cooldown::PEdgeLong::" + player.getUniqueId());
    }

    @EventHandler public void onDeath(PlayerDeathEvent event) {
        hud.hide(event.getEntity());
        displays.hide(event.getEntity());
        EdgeState st = players.get(event.getEntity().getUniqueId());
        if (st != null) {
            resetCombo(event.getEntity(), st);
            st.parryAtTick = -1;
            st.riposteAtTick = -1;
            st.spinArmedTick = -1;
            st.forwardHeld = false;
            st.forwardTapTick = -1;
            st.lastDashTick = -1;
            st.dashCount = 0;
            st.dashBreakRemaining = 0;
            st.spinAge = 0;
            st.spinOrigin = null;
            st.debugSpin = false;
            st.lastLongClick = -1;
        }
    }

    public void disable() {
        recoverCarve(true);
        enabled = false;
        trails.clear();
        starVisuals.clear();
        HandlerList.unregisterAll(this);
        if (carving != null) HandlerList.unregisterAll(carving);
        for (var entry : players.entrySet()) {
            Player player = Bukkit.getPlayer(entry.getKey());
            if (player != null) {
                hud.hide(player);
                displays.hide(player);
                resetCombo(player, entry.getValue());
            }
            Vars.deleteTemp("-pedge::charge::" + entry.getKey());
            Vars.deleteTemp("-pedge::cd::" + entry.getKey() + "::Parry");
            Vars.deleteTemp("Cooldown::PEdgeParry::" + entry.getKey());
            Vars.deleteTemp("-pedge::cd::" + entry.getKey() + "::Spin");
            Vars.deleteTemp("Cooldown::PEdgeSpin::" + entry.getKey());
            Vars.deleteTemp("-pedge::cd::" + entry.getKey() + "::Long");
            Vars.deleteTemp("Cooldown::PEdgeLong::" + entry.getKey());
        }
        players.clear();
    }

    /** Updated item; kept separate from the legacy diamond Prismatic Blade. */
    public static ItemStack createItem() {
        ItemStack item = new ItemStack(Material.NETHERITE_SWORD);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Text.mm("<##EFB7EF>ᴘʀɪꜱᴍᴀᴛɪᴄ <##75FAC6>ᴇᴅɢᴇ"));
        meta.setUnbreakable(true);
        Bliss.setCustomModelData(meta, 13);
        meta.setItemModel(new NamespacedKey("prismatic", "weapons/prismatic_edge"));
        meta.setTooltipStyle(new NamespacedKey("prismatic", "prismatic"));
        item.setItemMeta(meta);
        item.addUnsafeEnchantment(Enchantment.SHARPNESS, 4);
        item.addUnsafeEnchantment(Enchantment.KNOCKBACK, 1);
        item.addUnsafeEnchantment(Enchantment.UNBREAKING, 3);
        item.addUnsafeEnchantment(Enchantment.LOOTING, 3);
        item.addUnsafeEnchantment(Enchantment.MENDING, 1);
        return item;
    }
}
