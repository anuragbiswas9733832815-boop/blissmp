package com.blissmp.features.gems.speed;

import com.blissmp.BlissMP;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/** One transient, expiring modifier per target; the latest storm pulse wins. */
final class SpeedStormAttackModifiers implements Listener {
    private static final long DURATION = 6;
    private static final class Entry {
        final Player player;
        long expiry;
        boolean warned;
        Entry(Player player, long expiry) { this.player = player; this.expiry = expiry; }
    }
    private final BlissMP plugin;
    private final NamespacedKey key;
    private final Map<UUID, Entry> tracked = new HashMap<>();
    private BukkitTask task;
    private long tick;

    SpeedStormAttackModifiers(BlissMP plugin) {
        this.plugin = plugin;
        this.key = new NamespacedKey(plugin, "speed_storm_attack");
    }
    void enable() {
        Bukkit.getPluginManager().registerEvents(this, plugin);
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::sweep, 1L, 1L);
    }
    void apply(Player target, int level, boolean friendly) {
        AttributeInstance attribute = target.getAttribute(Attribute.ATTACK_SPEED);
        if (attribute == null) return;
        double delta = SpeedStormAttackRules.delta(attribute.getBaseValue(), level, friendly);
        if (!Double.isFinite(delta)) return;
        UUID id = target.getUniqueId();
        Entry entry = tracked.get(id);
        if (entry != null && entry.player != target) {
            if (!remove(entry)) return;
            tracked.remove(id);
            entry = null;
        }
        if (entry == null) {
            entry = new Entry(target, 0);
            tracked.put(id, entry);
        }
        entry.expiry = tick + DURATION;
        AttributeModifier existing = attribute.getModifier(key);
        if (existing != null && existing.getOperation() == AttributeModifier.Operation.ADD_NUMBER
                && Double.compare(existing.getAmount(), delta) == 0) return;
        if (existing != null) attribute.removeModifier(existing);
        attribute.addTransientModifier(new AttributeModifier(key, delta, AttributeModifier.Operation.ADD_NUMBER));
    }
    private void sweep() {
        tick++;
        for (Iterator<Entry> it = tracked.values().iterator(); it.hasNext();) {
            Entry entry = it.next();
            if (!SpeedStormAttackRules.expired(tick, entry.expiry)) continue;
            if (remove(entry)) it.remove();
        }
    }
    private boolean remove(Entry entry) {
        try {
            AttributeInstance attribute = entry.player.getAttribute(Attribute.ATTACK_SPEED);
            if (attribute != null) {
                AttributeModifier modifier = attribute.getModifier(key);
                if (modifier != null) attribute.removeModifier(modifier);
                if (attribute.getModifier(key) != null) throw new IllegalStateException("modifier remains");
            }
            return true;
        } catch (RuntimeException ex) {
            if (!entry.warned) {
                entry.warned = true;
                plugin.getLogger().warning("Speed Storm attack modifier cleanup failed: " + ex);
            }
            return false;
        }
    }
    @EventHandler public void onQuit(PlayerQuitEvent event) {
        Entry entry = tracked.remove(event.getPlayer().getUniqueId());
        if (entry != null) remove(entry);
    }
    void disable() {
        HandlerList.unregisterAll(this);
        if (task != null) task.cancel();
        for (Entry entry : tracked.values()) remove(entry);
        tracked.clear();
    }
}
