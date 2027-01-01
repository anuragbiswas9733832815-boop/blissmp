package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Gem melee Bash; the separately dispatched vow retains its legacy implementation. */
final class PuffGemBash {
    private static final class Session { BukkitTask task; }
    private final Map<UUID, Session> sessions = new HashMap<>();

    void start(EntityDamageByEntityEvent event, Player attacker, LivingEntity victim, ItemStack held, int energy) {
        UUID id = attacker.getUniqueId();
        long cooldown = PuffGemBashRules.cooldownMillis(energy);
        if (cooldown == 0 || sessions.containsKey(id)) return;
        World world = attacker.getWorld();
        int slot = attacker.getInventory().getHeldItemSlot();
        ItemStack snapshot = held.clone();
        Session session = new Session();
        sessions.put(id, session);
        try {
            session.task = Bukkit.getScheduler().runTask(BlissMP.getInstance(), () -> {
                if (sessions.get(id) != session) return;
                try {
                    boolean sameItem = attacker.getInventory().getHeldItemSlot() == slot
                            && snapshot.equals(attacker.getInventory().getItemInMainHand());
                    if (!PuffGemBashRules.canStart(event.isCancelled(), valid(attacker, victim, world),
                            Bliss.isDisabled(attacker), sameItem, Bliss.canUsePower("BreezyBash::" + id))) {
                        stopIfCurrent(id, session);
                        return;
                    }
                    if (victim instanceof Player target && Bliss.isTrusted(attacker, target)) {
                        stopIfCurrent(id, session);
                        Text.send(attacker, "<##FFD773>🔮 &fYou cannot cast negative powers on allies!");
                        return;
                    }
                    Bliss.blissSetCooldown("BreezyBash::" + id, cooldown, attacker);
                    if (sessions.get(id) != session || !valid(attacker, victim, world)) {
                        stopIfCurrent(id, session);
                        return;
                    }
                    // Reserve the downstroke before lifting; if scheduling fails, nobody is launched.
                    try {
                        session.task = Bukkit.getScheduler().runTaskLater(BlissMP.getInstance(), () -> finish(id, session, attacker, victim, world), 19L);
                    } catch (RuntimeException ex) {
                        stopIfCurrent(id, session);
                        warn(attacker, "Breezy Bash follow-up could not be scheduled; cooldown retained.", ex);
                        return;
                    }
                    try {
                        victim.setVelocity(victim.getVelocity().add(new Vector(0, 6, 0)));
                    } catch (RuntimeException ex) {
                        stopIfCurrent(id, session);
                        warn(attacker, "Breezy Bash lift could not be confirmed; cooldown retained.", ex);
                        return;
                    }
                    if (sessions.get(id) != session) return;
                    PuffDashEffects.run(List.of(
                            () -> { if (victim instanceof Player target) Text.send(target,
                                    "<#EFEFEF>🔮 <##B8FFFB>You have been affected with &f☁<##EFEFEF>Breazy bash <##B8FFFB>by <##EFEFEF>" + attacker.getName()); },
                            () -> attacker.sendMessage(Text.mm("<#EFEFEF>🔮 <##B8FFFB>You have activated &f☁<##EFEFEF>Breazy bash <##B8FFFB>skill on ")
                                    .append(Component.text(victim.getName())))),
                            ex -> BlissMP.getInstance().getLogger().warning("Puff Bash notice failed: " + ex));
                } catch (RuntimeException ex) {
                    stopIfCurrent(id, session);
                    BlissMP.getInstance().getLogger().warning("Puff Bash failed for " + id + ": " + ex);
                }
            });
        } catch (RuntimeException ex) {
            stopIfCurrent(id, session);
            BlissMP.getInstance().getLogger().warning("Puff Bash could not be scheduled for " + id + ": " + ex);
        }
    }

    private void finish(UUID id, Session session, Player attacker, LivingEntity victim, World world) {
        if (!sessions.remove(id, session)) return;
        try {
            if (valid(attacker, victim, world)
                    && (!(victim instanceof Player target) || !Bliss.isTrusted(attacker, target)))
                victim.setVelocity(victim.getVelocity().add(new Vector(0, -9, 0)));
        } catch (RuntimeException ex) {
            warn(attacker, "Breezy Bash follow-up could not be confirmed.", ex);
        }
    }

    private static void warn(Player attacker, String message, RuntimeException ex) {
        BlissMP.getInstance().getLogger().warning(message + " Player " + attacker.getUniqueId() + ": " + ex);
        try { if (attacker.isOnline()) Text.send(attacker, "&c" + message); }
        catch (RuntimeException ignored) { }
    }
    private static boolean valid(Player attacker, LivingEntity victim, World world) {
        return attacker.isOnline() && attacker.isValid() && !attacker.isDead()
                && Bukkit.getPlayer(attacker.getUniqueId()) == attacker && attacker.getWorld().equals(world)
                && victim.isValid() && !victim.isDead() && victim.getWorld().equals(world);
    }
    private void stopIfCurrent(UUID id, Session session) {
        if (sessions.remove(id, session) && session.task != null) session.task.cancel();
    }
    void stop(UUID id) {
        Session session = sessions.get(id);
        if (session != null) stopIfCurrent(id, session);
    }
    void clear() {
        for (UUID id : Set.copyOf(sessions.keySet())) stop(id);
    }
}
