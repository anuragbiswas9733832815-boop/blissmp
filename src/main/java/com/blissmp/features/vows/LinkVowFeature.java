package com.blissmp.features.vows;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import org.bukkit.Bukkit;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Linked health, shared death and gem synchronization from -linkvow.sk. */
public final class LinkVowFeature implements Feature, Listener {
    private static final double SOLO_HEALTH = 20.0;
    private static final double LINKED_HEALTH = 40.0;
    private final Set<UUID> sharedDeath = new HashSet<>();
    private final Map<UUID, String> lastGem = new HashMap<>();
    private BlissMP plugin;
    private BukkitTask healthTask;
    private BukkitTask gemTask;
    private boolean active;

    @Override
    public String name() { return "Binding Vows/-linkvow.sk"; }

    @Override
    public void enable(BlissMP plugin) {
        this.plugin = plugin;
        active = true;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        healthTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player player : Bukkit.getOnlinePlayers()) updateMaxHealth(player);
        }, 20L, 20L);
        gemTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player player : Bukkit.getOnlinePlayers()) syncGem(player);
        }, 60L, 60L);
    }

    @Override
    public void disable() {
        active = false;
        HandlerList.unregisterAll(this);
        if (healthTask != null) healthTask.cancel();
        if (gemTask != null) gemTask.cancel();
        healthTask = null;
        gemTask = null;
        sharedDeath.clear();
        lastGem.clear();
        plugin = null;
    }

    public static boolean hasLink(UUID id) {
        return "link".equalsIgnoreCase(Vars.getString("vow::of::" + id, ""));
    }

    static UUID parsePartner(Object value) {
        if (value instanceof UUID id) return id;
        if (!(value instanceof String text)) return null;
        try { return UUID.fromString(text); }
        catch (IllegalArgumentException ignored) { return null; }
    }

    private static UUID partnerId(UUID id) {
        return parsePartner(Vars.get("vow::partner::" + id));
    }

    private static Player partner(Player player) {
        UUID id = partnerId(player.getUniqueId());
        return id == null ? null : Bukkit.getPlayer(id);
    }

    /** Refuses to overwrite existing vows; callers can explicitly remove them first. */
    public static boolean link(Player first, Player second) {
        if (first == null || second == null || first.getUniqueId().equals(second.getUniqueId())) return false;
        UUID a = first.getUniqueId();
        UUID b = second.getUniqueId();
        if (Vars.isSet("vow::of::" + a) || Vars.isSet("vow::of::" + b)) return false;
        Vars.set("vow::of::" + a, "link");
        Vars.set("vow::of::" + b, "link");
        Vars.set("vow::partner::" + a, b.toString());
        Vars.set("vow::partner::" + b, a.toString());
        Vars.set("vow::name::" + a, first.getName());
        Vars.set("vow::name::" + b, second.getName());
        Vars.delete("vow::link::restore::" + a);
        Vars.delete("vow::link::restore::" + b);
        updateMaxHealth(first);
        updateMaxHealth(second);
        Text.send(first, "<##7FD3FF>Your linked vow with " + second.getName() + " is active.");
        Text.send(second, "<##7FD3FF>Your linked vow with " + first.getName() + " is active.");
        return true;
    }

    /** Break both ends only when the partner's stored link points back. */
    public static void unlink(Player player) {
        UUID id = player.getUniqueId();
        UUID other = partnerId(id);
        clearLinkData(id);
        setMaxHealth(player, SOLO_HEALTH);
        if (other != null && id.equals(partnerId(other))) {
            clearLinkData(other);
            Player otherPlayer = Bukkit.getPlayer(other);
            if (otherPlayer != null && otherPlayer.isOnline()) {
                setMaxHealth(otherPlayer, SOLO_HEALTH);
                otherPlayer.sendActionBar(Text.mm("<##7FD3FF>ʏᴏᴜʀ ʟɪɴᴋ ᴡᴀꜱ ʙʀᴏᴋᴇɴ"));
            } else {
                Vars.set("vow::link::restore::" + other, true);
            }
        }
    }

    private static void clearLinkData(UUID id) {
        Vars.delete("vow::of::" + id);
        Vars.delete("vow::partner::" + id);
        Vars.delete("vow::name::" + id);
    }

    private static void updateMaxHealth(Player player) {
        if (!hasLink(player.getUniqueId())) return;
        Player other = partner(player);
        setMaxHealth(player, other != null && other.isOnline() ? LINKED_HEALTH : SOLO_HEALTH);
    }

    private static void setMaxHealth(Player player, double maximum) {
        AttributeInstance attribute = player.getAttribute(Attribute.MAX_HEALTH);
        if (attribute == null || Double.compare(attribute.getBaseValue(), maximum) == 0) return;
        // Avoid invalid health when reducing max health, including while a partner leaves.
        if (player.getHealth() > maximum) player.setHealth(maximum);
        attribute.setBaseValue(maximum);
        if (player.getHealth() > attribute.getValue()) player.setHealth(attribute.getValue());
    }

    private void mirrorLater(Player source) {
        UUID id = source.getUniqueId();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!active) return;
            Player current = Bukkit.getPlayer(id);
            if (current == null || !current.isOnline() || current.isDead() || !hasLink(id)) return;
            Player other = partner(current);
            if (other == null || !other.isOnline() || other.isDead()) return;
            AttributeInstance max = other.getAttribute(Attribute.MAX_HEALTH);
            if (max == null) return;
            other.setHealth(Math.max(1.0, Math.min(current.getHealth(), max.getValue())));
        }, 1L);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player player && hasLink(player.getUniqueId())) mirrorLater(player);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHeal(EntityRegainHealthEvent event) {
        if (event.getEntity() instanceof Player player && hasLink(player.getUniqueId())) mirrorLater(player);
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) {
        Player victim = event.getEntity();
        UUID id = victim.getUniqueId();
        if (!hasLink(id) || sharedDeath.contains(id)
                || Boolean.FALSE.equals(Vars.getTemp("-Vows::link::shareddeath"))) return;
        Player other = partner(victim);
        if (other == null || !other.isOnline() || other.isDead()) return;
        sharedDeath.add(other.getUniqueId());
        try { other.setHealth(0.0); }
        finally { sharedDeath.remove(other.getUniqueId()); }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        UUID id = player.getUniqueId();
        if (Boolean.TRUE.equals(Vars.get("vow::link::restore::" + id))) {
            if (!hasLink(id)) setMaxHealth(player, SOLO_HEALTH);
            Vars.delete("vow::link::restore::" + id);
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!active || !player.isOnline() || !hasLink(id)) return;
            updateMaxHealth(player);
            Player other = partner(player);
            if (other == null || !other.isOnline() || other.isDead() || player.isDead()) return;
            updateMaxHealth(other);
            AttributeInstance max = player.getAttribute(Attribute.MAX_HEALTH);
            if (max != null) player.setHealth(Math.max(1.0, Math.min(other.getHealth(), max.getValue())));
        }, 20L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        UUID id = player.getUniqueId();
        lastGem.remove(id);
        if (!hasLink(id)) return;
        Player other = partner(player);
        if (other != null && other.isOnline()) {
            setMaxHealth(other, SOLO_HEALTH);
            other.sendActionBar(Text.mm("<##7FD3FF>ʏᴏᴜʀ ʟɪɴᴋᴇᴅ ᴘᴀʀᴛɴᴇʀ ʟᴇꜰᴛ"));
        }
    }

    private static int gemSlot(Player player) {
        if (Bliss.isGem(player.getInventory().getItemInOffHand())) return 40;
        for (int i = 0; i < 36; i++) {
            if (Bliss.isGem(player.getInventory().getItem(i))) return i;
        }
        return -1;
    }

    private void syncGem(Player player) {
        UUID id = player.getUniqueId();
        if (!hasLink(id)) {
            lastGem.remove(id);
            return;
        }
        Player other = partner(player);
        if (other == null || !other.isOnline()) return;
        int ownSlot = gemSlot(player);
        int otherSlot = gemSlot(other);
        String ownGem = ownSlot < 0 ? "" : Bliss.getGem(player.getInventory().getItem(ownSlot));
        String previous = lastGem.put(id, ownGem);
        if (ownGem.isEmpty() || previous == null || previous.isEmpty() || previous.equals(ownGem) || otherSlot < 0) return;
        ItemStack otherGem = other.getInventory().getItem(otherSlot);
        String otherType = Bliss.getGem(otherGem);
        if (ownGem.equals(otherType)) return;
        Integer energy = Bliss.getEnergy(otherGem);
        if (energy == null) return;
        ItemStack replacement = Bliss.gemTemplate(ownGem, Bliss.getTier(otherGem), energy);
        if (replacement == null) return;
        other.getInventory().setItem(otherSlot, replacement);
        lastGem.put(other.getUniqueId(), ownGem);
        other.sendActionBar(Text.mm("<##7FD3FF>ʏᴏᴜʀ ʟɪɴᴋᴇᴅ ɢᴇᴍ ᴄʜᴀɴɢᴇᴅ ᴛᴏ " + ownGem));
    }
}
