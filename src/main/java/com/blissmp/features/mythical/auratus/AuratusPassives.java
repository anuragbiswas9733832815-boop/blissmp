package com.blissmp.features.mythical.auratus;

import com.blissmp.BlissMP;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerItemDamageEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** Updated Auratus cleansing, timed haste, armor mending and durability grasp. */
final class AuratusPassives implements Listener {
    private static final String PREFIX = "bcfg::auratus::";
    private final Map<UUID, Integer> mendTicks = new HashMap<>();
    private final Map<UUID, Long> lastHitMillis = new HashMap<>();
    private final Map<UUID, PendingSneak> sneakTasks = new HashMap<>();
    private final BlissMP plugin;

    private static final class PendingSneak { BukkitTask task; }

    AuratusPassives(BlissMP plugin) { this.plugin = plugin; }

    void initialize() {
        defaultValue("auratus-mend-enabled", true);
        defaultValue("auratus-mend-amount", 1);
        defaultValue("auratus-mend-interval", 3);
        defaultValue("auratus-mend-inventory", false);
        defaultValue("grasp-enabled", true);
        defaultValue("grasp-attacks-only", true);
        defaultValue("grasp-pct", 10);
        defaultValue("parry-grace", 500);
        defaultValue("cd-AuratusParry-1", 20);
        defaultValue("dmg-AuratusChain-1", 4);
        defaultValue("dmg-AuratusLeash-1", 3);
        defaultValue("lvl-AuratusLeash-1", 2);
        defaultValue("dur-AuratusLeash-1", 3);
        defaultValue("chain-speed-start", 1.35);
        defaultValue("chain-speed-max", 2.48);
        defaultValue("chain-speed-ramp", 0.2);
        defaultValue("chain-pierce-ticks", 40);
        defaultValue("chain-reel-delay", 4);
        defaultValue("chain-return-speed", 5.25);
        defaultValue("chain-return-ramp", 0.15);
        defaultValue("chain-near", 7.7);
        defaultValue("chain-hold-sneak", 270);
        defaultValue("parry-wind-push", 1.45);
        defaultValue("parry-wind-max", 3.77);
        defaultValue("dp-enabled", true);
        defaultValue("dp-cleanse", true);
        defaultValue("dp-sneak-burst", true);
        defaultValue("dur-every1second-1", 2);
        defaultValue("dur-onsneaktoggle-1", 2);
    }

    private static void defaultValue(String key, Object value) {
        if (!Vars.isSet(PREFIX + key)) Vars.set(PREFIX + key, value);
    }

    private static boolean enabled(String key) {
        return !Boolean.FALSE.equals(Vars.get(PREFIX + key));
    }

    static boolean isAuratusItem(ItemStack item) {
        if (item == null) return false;
        int expected;
        if (item.getType() == Material.COMMAND_BLOCK) expected = 1;
        else if (item.getType() == Material.REPEATING_COMMAND_BLOCK) expected = 101;
        else return false;
        return Bliss.hasCustomModelData(item.getItemMeta(), expected);
    }

    static boolean holdsAuratus(Player player) {
        PlayerInventory inv = player.getInventory();
        return isAuratusItem(inv.getItemInMainHand()) || isAuratusItem(inv.getItemInOffHand());
    }

    void tick() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            boolean held = holdsAuratus(player);
            if (held && enabled("dp-cleanse")) {
                player.removePotionEffect(PotionEffectType.WITHER);
                player.removePotionEffect(PotionEffectType.WEAKNESS);
            }
            if (held && player.isSneaking() && enabled("dp-enabled")) {
                applyHaste(player, "dur-every1second-1");
            }
            boolean mendSource = held;
            if (!mendSource && Boolean.TRUE.equals(Vars.get(PREFIX + "auratus-mend-inventory"))) {
                for (ItemStack item : player.getInventory().getContents()) {
                    if (isAuratusItem(item)) { mendSource = true; break; }
                }
            }
            if (mendSource && enabled("auratus-mend-enabled")) {
                UUID id = player.getUniqueId();
                int next = mendTicks.getOrDefault(id, 0) + 1;
                int interval = Math.max(1, Vars.getInt(PREFIX + "auratus-mend-interval", 3));
                if (next >= interval) {
                    mendTicks.put(id, 0);
                    mendArmor(player, Math.max(0, Vars.getInt(PREFIX + "auratus-mend-amount", 1)));
                } else mendTicks.put(id, next);
            }
        }
    }

    private static void applyHaste(Player player, String durationKey) {
        double seconds = Vars.getDouble(PREFIX + durationKey, 2);
        if (!Double.isFinite(seconds) || seconds <= 0) return;
        int ticks = (int) Math.max(1, Math.min(Integer.MAX_VALUE, seconds * 20));
        player.addPotionEffect(new PotionEffect(PotionEffectType.HASTE, ticks, 1));
    }

    private static ItemStack mend(ItemStack item, int amount) {
        if (item == null || amount <= 0) return item;
        ItemMeta meta = item.getItemMeta();
        if (!(meta instanceof Damageable damageable) || damageable.getDamage() <= 0) return item;
        ItemStack repaired = item.clone();
        damageable.setDamage(AuratusPassiveMath.mendedDamage(damageable.getDamage(), amount));
        repaired.setItemMeta(meta);
        return repaired;
    }

    private static void mendArmor(Player player, int amount) {
        PlayerInventory inventory = player.getInventory();
        inventory.setHelmet(mend(inventory.getHelmet(), amount));
        inventory.setChestplate(mend(inventory.getChestplate(), amount));
        inventory.setLeggings(mend(inventory.getLeggings(), amount));
        inventory.setBoots(mend(inventory.getBoots(), amount));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSneak(PlayerToggleSneakEvent event) {
        Player player = event.getPlayer();
        UUID id = player.getUniqueId();
        cancelSneak(id);
        if (!event.isSneaking() || !holdsAuratus(player)
                || !enabled("dp-enabled") || !enabled("dp-sneak-burst")) return;
        UUID world = player.getWorld().getUID();
        PendingSneak pending = new PendingSneak();
        sneakTasks.put(id, pending);
        try {
            pending.task = Bukkit.getScheduler().runTask(plugin, () -> {
                if (sneakTasks.get(id) != pending) return;
                sneakTasks.remove(id);
                if (AuratusPassiveMath.sneakBurst(!event.isCancelled(), player.isOnline(), !player.isDead(),
                        player.getWorld().getUID().equals(world), player.isSneaking(), holdsAuratus(player),
                        enabled("dp-enabled"), enabled("dp-sneak-burst")))
                    applyHaste(player, "dur-onsneaktoggle-1");
            });
        } catch (RuntimeException ex) {
            sneakTasks.remove(id, pending);
            plugin.getLogger().warning("Auratus sneak burst could not be scheduled: " + ex);
        }
    }

    private void cancelSneak(UUID id) {
        PendingSneak pending = sneakTasks.remove(id);
        if (pending != null && pending.task != null) pending.task.cancel();
    }

    @EventHandler public void onDeath(PlayerDeathEvent event) { cancelSneak(event.getEntity().getUniqueId()); }
    @EventHandler public void onWorldChange(PlayerChangedWorldEvent event) { cancelSneak(event.getPlayer().getUniqueId()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent event) {
        if (event.getEntity() instanceof Player player) {
            lastHitMillis.put(player.getUniqueId(), System.currentTimeMillis());
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onItemDamage(PlayerItemDamageEvent event) {
        Player player = event.getPlayer();
        if (!enabled("grasp-enabled") || !holdsAuratus(player)) return;
        ItemStack item = event.getItem();
        boolean armor = false;
        for (ItemStack piece : player.getInventory().getArmorContents()) {
            if (piece != null && piece.equals(item)) { armor = true; break; }
        }
        if (!armor) return;
        if (enabled("grasp-attacks-only")) {
            Long last = lastHitMillis.get(player.getUniqueId());
            if (last == null || System.currentTimeMillis() - last > 150) return;
        }
        double pct = Vars.getDouble(PREFIX + "grasp-pct", 10);
        if (!Double.isFinite(pct) || pct <= 0) return;
        int damage = AuratusPassiveMath.graspDamage(event.getDamage(), pct, ThreadLocalRandom.current().nextDouble());
        if (damage <= 0) event.setCancelled(true);
        else event.setDamage(damage);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        cancelSneak(id);
        mendTicks.remove(id);
        lastHitMillis.remove(id);
    }

    void clear() {
        for (UUID id : java.util.List.copyOf(sneakTasks.keySet())) cancelSneak(id);
        mendTicks.clear();
        lastHitMillis.clear();
    }
}
