package com.blissmp.features.vows;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.managers.Vars;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.entity.EntityResurrectEvent;
import org.bukkit.potion.PotionEffect;

import java.time.Duration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Port of updated/Binding Vows/-pinityvow.sk. */
public final class PinityVowFeature implements Feature, Listener {
    private static final long WINDOW_MILLIS = 120_000L;
    private static final Set<String> BLOCKED_EFFECTS = Set.of(
            "slowness", "mining_fatigue", "nausea", "blindness", "hunger", "weakness",
            "poison", "wither", "levitation", "darkness", "glowing", "unluck",
            "instant_damage", "infested", "oozing", "weaving", "wind_charged", "bad_omen");
    private final Map<UUID, Long> poppedUntil = new HashMap<>();
    private final Set<UUID> applyingEffect = new HashSet<>();

    @Override
    public String name() {
        return "Binding Vows/-pinityvow.sk";
    }

    @Override
    public void enable(BlissMP plugin) {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @Override
    public void disable() {
        HandlerList.unregisterAll(this);
        poppedUntil.clear();
        applyingEffect.clear();
    }

    private static boolean hasVow(Player player) {
        return "pinity".equalsIgnoreCase(Vars.getString("vow::of::" + player.getUniqueId(), ""));
    }

    private boolean vulnerable(Player player) {
        UUID id = player.getUniqueId();
        Long until = poppedUntil.get(id);
        if (until == null) return false;
        if (System.currentTimeMillis() >= until) {
            poppedUntil.remove(id);
            return false;
        }
        return true;
    }

    static int scaledAmplifier(int amplifier) {
        return (int) Math.min(254L, ((long) amplifier + 1L) * 3L - 1L);
    }

    static int scaledDuration(int ticks) {
        if (ticks < 0) return ticks; // Paper uses negative duration for infinite effects.
        return (int) Math.min(Integer.MAX_VALUE, (long) ticks * 3L);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onResurrect(EntityResurrectEvent event) {
        if (!(event.getEntity() instanceof Player player) || !hasVow(player)) return;
        poppedUntil.put(player.getUniqueId(), System.currentTimeMillis() + WINDOW_MILLIS);
        player.showTitle(Title.title(Component.empty(),
                Component.text("ᴠᴜʟɴᴇʀᴀʙʟᴇ", NamedTextColor.RED, TextDecoration.BOLD),
                Title.Times.times(Duration.ZERO, Duration.ofSeconds(2), Duration.ZERO)));
        player.sendMessage(Component.text("You popped: gem effects hit you 3x for 2 minutes.", NamedTextColor.RED));
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onPotionEffect(EntityPotionEffectEvent event) {
        if (!(event.getEntity() instanceof Player player) || !hasVow(player)
                || applyingEffect.contains(player.getUniqueId())) return;
        PotionEffect effect = event.getNewEffect();
        if (effect == null || (event.getCause() != EntityPotionEffectEvent.Cause.PLUGIN
                && event.getCause() != EntityPotionEffectEvent.Cause.COMMAND)) return;
        String key = effect.getType().getKey().getKey();
        if (!BLOCKED_EFFECTS.contains(key)) return;
        event.setCancelled(true);
        if (!vulnerable(player)) return;
        PotionEffect scaled = new PotionEffect(effect.getType(), scaledDuration(effect.getDuration()),
                scaledAmplifier(effect.getAmplifier()), effect.isAmbient(), effect.hasParticles(), effect.hasIcon());
        UUID id = player.getUniqueId();
        applyingEffect.add(id);
        try {
            player.addPotionEffect(scaled);
        } finally {
            applyingEffect.remove(id);
        }
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player) || !hasVow(player)) return;
        EntityDamageEvent.DamageCause cause = event.getCause();
        if (cause != EntityDamageEvent.DamageCause.MAGIC
                && cause != EntityDamageEvent.DamageCause.CUSTOM
                && cause != EntityDamageEvent.DamageCause.LIGHTNING) return;
        if (vulnerable(player)) event.setDamage(event.getDamage() * 3.0);
        else event.setCancelled(true);
    }
}
