package com.blissmp.features.vows;

import com.blissmp.BlissMP;
import com.blissmp.features.events.AdvancementsFeature;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameEvent;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerInputEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.GenericGameEvent;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Updated Puff vow passive abilities, without claiming ownership of flight. */
final class PuffVowPassives implements Listener {
    private final Set<UUID> jumpHeld = new HashSet<>();
    private final Map<UUID, BukkitTask> trails = new HashMap<>();

    private static boolean hasVow(Player p) {
        return "puff".equalsIgnoreCase(Vars.getString("vow::of::" + p.getUniqueId(), "")) && !Bliss.isDisabled(p);
    }

    void clear() {
        for (UUID id : Set.copyOf(trails.keySet())) stopTrail(id);
        jumpHeld.clear();
    }

    private void stopTrail(UUID id) {
        BukkitTask task = trails.remove(id);
        if (task != null) {
            task.cancel();
            Vars.deleteTemp("-DoubleJumping::" + id);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFall(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player) || !hasVow(player)
                || event.getCause() != EntityDamageEvent.DamageCause.FALL) return;
        int progress = Math.max(1, (int) Math.round(event.getDamage()));
        AdvancementsFeature.addProgress(player, "bliss/puff", progress);
        event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTrample(PlayerInteractEvent event) {
        if (event.getAction() == Action.PHYSICAL && event.getClickedBlock() != null
                && event.getClickedBlock().getType() == Material.FARMLAND && hasVow(event.getPlayer()))
            event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onGameEvent(GenericGameEvent event) {
        if ((event.getEvent() == GameEvent.SCULK_SENSOR_TENDRILS_CLICKING || event.getEvent() == GameEvent.SHRIEK)
                && event.getEntity() instanceof Player player && hasVow(player)) event.setCancelled(true);
    }

    @EventHandler
    public void onInput(PlayerInputEvent event) {
        Player player = event.getPlayer();
        UUID id = player.getUniqueId();
        boolean pressed = event.getInput().isJump();
        boolean rising = pressed && jumpHeld.add(id);
        if (!pressed) jumpHeld.remove(id);
        if (!rising || !hasVow(player) || (player.getGameMode() != GameMode.SURVIVAL
                && player.getGameMode() != GameMode.ADVENTURE) || Bliss.isOnGround(player) || player.isFlying()
                || Vars.getTemp("-DoubleJumping::" + id) != null || !Bliss.canUsePower("DoubleJump::" + id)) return;

        Vector velocity = player.getEyeLocation().getDirection().setY(0);
        if (velocity.lengthSquared() > 1e-6) velocity.normalize();
        velocity.multiply(PuffVowRules.DOUBLE_JUMP_HORIZONTAL).setY(PuffVowRules.DOUBLE_JUMP_VERTICAL);
        player.setVelocity(velocity);
        Bliss.blissSetCooldown("DoubleJump::" + id, PuffVowRules.DOUBLE_JUMP_COOLDOWN_MS, player);
        Vars.setTemp("-DoubleJumping::" + id, true);
        player.getWorld().spawnParticle(Particle.DUST, player.getLocation(), 20, .5, .5, .5, 0,
                new Particle.DustOptions(Color.WHITE, 2));
        player.getWorld().spawnParticle(Particle.GUST, player.getLocation(), 2);
        player.playSound(player.getLocation(), "entity.breeze.jump", 2f, 1f);
        Text.send(player, "<#EFEFEF>🔮 <##B8FFFB>You have used <##EFEFEF>Double Jump!");
        final int[] age = {0};
        BukkitTask trail = Bukkit.getScheduler().runTaskTimer(BlissMP.getInstance(), () -> {
            age[0]++;
            if (!player.isOnline() || age[0] >= PuffVowRules.TRAIL_TICKS || Bliss.isOnGround(player)) { stopTrail(id); return; }
            player.getWorld().spawnParticle(Particle.CLOUD, player.getLocation().add(0, .1, 0), 2, .35, .05, .35, 0);
        }, 2L, 1L);
        trails.put(id, trail);
    }

    @EventHandler public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        jumpHeld.remove(id);
        stopTrail(id);
    }
}
