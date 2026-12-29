package com.blissmp.features.mythical.auratus;

import com.blissmp.managers.Vars;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static com.blissmp.features.mythical.auratus.AuratusState.*;

/** Partial port of the parry-to-leash shot, using the existing chain charge pool. */
final class AuratusLeash {
    private final AuratusState state;
    private final Map<UUID, Session> sessions = new HashMap<>();

    private static final class Session {
        final ItemDisplay head;
        final Location eye;
        final Vector direction;
        int age;
        LivingEntity target;
        double previousY;

        Session(ItemDisplay head, Location eye, Vector direction) {
            this.head = head;
            this.eye = eye;
            this.direction = direction;
        }
    }

    AuratusLeash(AuratusState state) {
        this.state = state;
    }

    void cast(Player player) {
        var st = state.state(player);
        long now = nowMs();
        Session existing = sessions.get(player.getUniqueId());
        if (existing != null && existing.target == null) return;
        if (AuratusCombatMath.withinGrace(now, st.leashLockAtMs, 15_000)
                || st.activeChain || st.chainReturnActive || st.doubleChainRunning) return;
        int charges = state.getCharges(player);
        if (charges <= 0) return;
        cancel(player.getUniqueId());
        charges--;
        state.setCharges(player, charges);
        state.startChargeRecharge(player);
        if (charges == 0) state.applyChainExhaustionCooldown(player);
        st.branchWindowAtMs = 0;
        st.shieldBranchOrigin = null;
        Location eye = player.getEyeLocation();
        Vector direction = safeDir(eye.getDirection());
        Location start = eye.clone().add(direction.clone().multiply(0.5));
        start.setDirection(direction);
        ItemDisplay head = spawnTaggedDisplay(start);
        ropeDisplay(head, true);
        head.setBrightness(new Display.Brightness(15, 15));
        state.detachedDisplays.add(head);
        sessions.put(player.getUniqueId(), new Session(head, eye.clone(), direction));
        playSound(player.getLocation(), "block.chain.step", 0.5f, 0.75f);
    }

    void tick() {
        // Damage can synchronously kill another player and cancel their leash.
        for (Map.Entry<UUID, Session> entry : new ArrayList<>(sessions.entrySet())) {
            if (sessions.get(entry.getKey()) != entry.getValue()) continue;
            Player owner = Bukkit.getPlayer(entry.getKey());
            Session session = entry.getValue();
            if (owner == null || !owner.isOnline() || owner.isDead() || !alive(session.head)
                    || !owner.getWorld().equals(session.eye.getWorld())
                    || !step(owner, session)) {
                removeHead(session);
                sessions.remove(entry.getKey(), session);
            }
        }
    }

    private boolean step(Player owner, Session session) {
        if (session.target == null) {
            if (++session.age > 20) {
                playSound(owner.getLocation(), "block.chain.break", 0.8f, 1.2f);
                return false;
            }
            Location point = session.eye.clone().add(session.direction.clone().multiply(session.age * 0.5));
            point.setDirection(session.direction);
            session.head.teleport(point);
            playSound(point, "block.chain.step", 0.5f, 1.25f);
            drawLine(session.eye, point);
            if (point.getBlock().getType().isSolid()) return false;
            for (Entity entity : point.getWorld().getNearbyEntities(point, 2, 2, 2)) {
                if (!(entity instanceof LivingEntity target) || target == owner || target instanceof ArmorStand
                        || !alive(target) || isTrusted(owner, target)) continue;
                if (target instanceof Player player && (player.getGameMode() == GameMode.CREATIVE
                        || player.getGameMode() == GameMode.SPECTATOR)) continue;
                Location feet = target.getLocation();
                if (!AuratusCombatMath.inLeashBody(point.getX() - feet.getX(), point.getY() - feet.getY(),
                        point.getZ() - feet.getZ(), target.getHeight())) continue;
                attach(owner, session, target);
                break;
            }
            return true;
        }
        LivingEntity target = session.target;
        if (!alive(target) || !target.getWorld().equals(owner.getWorld()) || ++session.age > 160) return false;
        Location headPos = target.getLocation().clone().add(0, 1, 0);
        headPos.setDirection(session.direction);
        session.head.teleport(headPos);
        if (session.age <= 8) drawLine(owner.getLocation().clone().add(0, .82, 0), headPos);
        double y = target.getVelocity().getY();
        if (!target.isOnGround() && session.previousY > 0.08 && y <= 0.08) {
            target.setVelocity(new Vector(0, 0, 0));
            playSound(target.getLocation(), "block.chain.step", 1f, .6f);
        }
        session.previousY = y;
        return true;
    }

    private void attach(Player owner, Session session, LivingEntity target) {
        state.state(owner).leashLockAtMs = nowMs();
        session.target = target;
        session.age = 0;
        playSound(target.getLocation(), "block.chain.hit", 1f, .8f);
        double damage = setting("dmg-AuratusLeash-1", 3, 0, 100);
        state.slamDamageFlag.add(target.getUniqueId());
        try {
            slamTrueDamage(target, damage);
        } finally {
            state.slamDamageFlag.remove(target.getUniqueId());
        }
        int level = (int) setting("lvl-AuratusLeash-1", 2, 0, 255);
        double seconds = setting("dur-AuratusLeash-1", 3, 0, 60);
        if (level > 0 && seconds > 0 && alive(target)) {
            target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, (int) (seconds * 20), level - 1));
        }
        state.recordChainHit(owner, target);
    }

    private static double setting(String key, double fallback, double min, double max) {
        return AuratusCombatMath.boundedNumber(Vars.get("bcfg::auratus::" + key), fallback, min, max);
    }

    private static void drawLine(Location from, Location to) {
        Vector delta = to.toVector().subtract(from.toVector());
        int points = Math.min(20, (int) (delta.length() / .5));
        if (points <= 0) return;
        Vector step = delta.multiply(1.0 / points);
        Location at = from.clone();
        for (int i = 0; i < points; i++) {
            at.add(step);
            at.getWorld().spawnParticle(Particle.FIREWORK, at, 1, 0, 0, 0, 0, null, true);
        }
    }

    void cancel(UUID owner) {
        Session session = sessions.remove(owner);
        if (session != null) removeHead(session);
    }

    void clear() {
        for (Session session : sessions.values()) removeHead(session);
        sessions.clear();
    }

    private void removeHead(Session session) {
        session.head.remove();
        state.detachedDisplays.remove(session.head);
    }
}
