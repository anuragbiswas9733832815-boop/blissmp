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
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Gem melee Bash; the separately dispatched vow retains its legacy implementation. */
final class PuffGemBash {
    private final Map<UUID, BukkitTask> tasks = new HashMap<>();

    void start(EntityDamageByEntityEvent event, Player attacker, LivingEntity victim, int energy) {
        UUID id = attacker.getUniqueId();
        long cooldown = PuffGemBashRules.cooldownMillis(energy);
        if (cooldown == 0 || tasks.containsKey(id)) return;
        World world = attacker.getWorld();
        BukkitTask task = Bukkit.getScheduler().runTaskLater(BlissMP.getInstance(), () -> {
            tasks.remove(id);
            if (event.isCancelled() || !valid(attacker, victim, world) || Bliss.isDisabled(attacker)
                    || !Bliss.canUsePower("BreezyBash::" + id)) return;
            if (victim instanceof Player target && Bliss.isTrusted(attacker, target)) {
                Text.send(attacker, "<##FFD773>🔮 &fYou cannot cast negative powers on allies!");
                return;
            }
            Bliss.blissSetCooldown("BreezyBash::" + id, cooldown, attacker);
            if (victim instanceof Player target)
                Text.send(target, "<#EFEFEF>🔮 <##B8FFFB>You have been affected with &f☁<##EFEFEF>Breazy bash <##B8FFFB>by <##EFEFEF>" + attacker.getName());
            attacker.sendMessage(Text.mm("<#EFEFEF>🔮 <##B8FFFB>You have activated &f☁<##EFEFEF>Breazy bash <##B8FFFB>skill on ")
                    .append(Component.text(victim.getName())));
            victim.setVelocity(victim.getVelocity().add(new Vector(0, 6, 0)));
            BukkitTask down = Bukkit.getScheduler().runTaskLater(BlissMP.getInstance(), () -> {
                tasks.remove(id);
                if (valid(attacker, victim, world)
                        && (!(victim instanceof Player target) || !Bliss.isTrusted(attacker, target))) {
                    victim.setVelocity(victim.getVelocity().add(new Vector(0, -9, 0)));
                }
            }, 19L);
            tasks.put(id, down);
        }, 1L);
        tasks.put(id, task);
    }

    private static boolean valid(Player attacker, LivingEntity victim, World world) {
        return attacker.isOnline() && !attacker.isDead() && attacker.getWorld().equals(world)
                && victim.isValid() && !victim.isDead() && victim.getWorld().equals(world);
    }
    void stop(UUID id) {
        BukkitTask task = tasks.remove(id);
        if (task != null) task.cancel();
    }
    void clear() {
        for (UUID id : Set.copyOf(tasks.keySet())) stop(id);
    }
}
