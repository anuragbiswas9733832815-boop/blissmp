package com.blissmp.features.vows;

import com.blissmp.BlissMP;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/** Passive effects from updated Binding Vows/-VowLife.sk. */
final class LifeVowPassives implements Listener {
    private static boolean hasVow(Player player) {
        return "life".equalsIgnoreCase(Vars.getString("vow::of::" + player.getUniqueId(), ""))
                && !Bliss.isDisabled(player);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBonemeal(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        Block block = event.getClickedBlock();
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getHand() != EquipmentSlot.HAND
                || block == null || !player.isSneaking() || !hasVow(player)
                || !LifeVowPassiveRules.bonemealTarget(block.getType())
                || event.useInteractedBlock() == Event.Result.DENY) return;
        Material original = block.getType();
        // Defer until other interaction listeners have had a chance to deny the action.
        Bukkit.getScheduler().runTask(BlissMP.getInstance(), () -> {
            if (!player.isOnline() || !hasVow(player) || event.isCancelled()
                    || event.useInteractedBlock() == Event.Result.DENY
                    || !block.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4)
                    || block.getType() != original) return;
            block.applyBoneMeal(BlockFace.UP);
        });
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onWitherDamage(EntityDamageEvent event) {
        if (event.getCause() == EntityDamageEvent.DamageCause.WITHER
                && event.getEntity() instanceof Player player && hasVow(player)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onUndeadDamage(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player attacker) || !hasVow(attacker)
                || !LifeVowPassiveRules.undead(event.getEntityType())) return;
        event.getEntity().getWorld().spawnParticle(Particle.DUST, event.getEntity().getLocation().add(0, 1, 0),
                10, .3, .4, .3, 0, new Particle.DustOptions(Color.fromRGB(254, 4, 180), 1));
        event.setDamage(event.getDamage() * 2);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onConsume(PlayerItemConsumeEvent event) {
        Player player = event.getPlayer();
        if (!hasVow(player)) return;
        int amplifier = LifeVowPassiveRules.absorptionAmplifier(event.getItem().getType());
        // Apply after vanilla consumption so the native apple effect cannot overwrite the vow effect.
        Bukkit.getScheduler().runTaskLater(BlissMP.getInstance(), () -> {
            if (!player.isOnline()) return;
            if (amplifier >= 0) {
                player.removePotionEffect(PotionEffectType.ABSORPTION);
                player.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, 60 * 20, amplifier, false, false, true));
                player.setSaturation(20f);
            } else {
                player.setSaturation(LifeVowPassiveRules.doubledSaturation(player.getSaturation()));
            }
        }, 1L);
    }
}
