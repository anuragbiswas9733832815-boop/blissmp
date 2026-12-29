package com.blissmp.features.mythical.prismatic;

import com.blissmp.BlissMP;
import com.blissmp.features.dev.HonoredControlRoom;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Initial updated Prismatic Edge mana and combo implementation. */
public final class PrismaticEdge implements Listener {
    private static final String PREFIX = "bcfg::prismaticedge::";
    private static final NamespacedKey REACH = new NamespacedKey("blissmp", "prismatic_edge_reach");
    private final Map<UUID, EdgeState> players = new HashMap<>();

    private static final class EdgeState {
        double charge;
        int decay;
        int combo;
        int lastHitTick;
        int parryAtTick = -1;
        int lastRightClickTick = -1;
        long parryCooldownUntil;
    }

    public void enable(BlissMP plugin) {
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
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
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
        st.charge = PrismaticEdgeMath.charge(st.charge, setting("manaPerHit", 1, 0, 9));
        st.decay = 0;
        Vars.setTemp("-pedge::charge::" + player.getUniqueId(), st.charge);
        if (!(event.getEntity() instanceof LivingEntity) || Boolean.FALSE.equals(Vars.get(PREFIX + "reachEnabled"))) return;
        int now = Bukkit.getCurrentTick();
        int window = (int) setting("comboWindow", 40, 0, 1200);
        st.combo = st.combo == 0 ? 1 : PrismaticEdgeMath.nextCombo(st.combo, now - st.lastHitTick, window);
        st.lastHitTick = now;
        applyReach(player, st.combo);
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
                Vars.setTemp("-pedge::charge::" + player.getUniqueId(), st.charge);
                player.playSound(player.getLocation(), "prismatic:prismaticblade.parry.perfect", 1f, 1f);
                player.getWorld().spawnParticle(Particle.END_ROD, player.getEyeLocation(), 12, .3, .3, .3, .02);
            }
            case WEAK -> {
                event.setDamage(event.getDamage() * setting("parryWeakMult", .5, 0, 10));
                player.playSound(player.getLocation(), "prismatic:prismaticblade.parry", 1f, 1f);
                player.getWorld().spawnParticle(Particle.CRIT, player.getEyeLocation(), 8, .3, .3, .3, 0);
            }
            case NONE -> { }
        }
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
            st.parryAtTick = -1;
        }
        Vars.deleteTemp("-pedge::cd::" + player.getUniqueId() + "::Parry");
        Vars.deleteTemp("Cooldown::PEdgeParry::" + player.getUniqueId());
    }

    public void tick() {
        for (var entry : players.entrySet()) {
            Player player = Bukkit.getPlayer(entry.getKey());
            EdgeState st = entry.getValue();
            if (player == null || !player.isOnline()) continue;
            if (!allowed(player)) {
                resetCombo(player, st);
                st.parryAtTick = -1;
                continue;
            }
            int now = Bukkit.getCurrentTick();
            if (st.parryAtTick >= 0 && now - st.parryAtTick > (int) setting("parryWindow", 18, 0, 1200)) {
                st.parryAtTick = -1;
            }
            if (st.parryCooldownUntil > 0 && now >= st.parryCooldownUntil) {
                st.parryCooldownUntil = 0;
                Vars.deleteTemp("-pedge::cd::" + entry.getKey() + "::Parry");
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
        EdgeState st = players.remove(player.getUniqueId());
        if (st != null) resetCombo(player, st);
        Vars.deleteTemp("-pedge::charge::" + player.getUniqueId());
        Vars.deleteTemp("-pedge::cd::" + player.getUniqueId() + "::Parry");
        Vars.deleteTemp("Cooldown::PEdgeParry::" + player.getUniqueId());
    }

    @EventHandler public void onDeath(PlayerDeathEvent event) {
        EdgeState st = players.get(event.getEntity().getUniqueId());
        if (st != null) {
            resetCombo(event.getEntity(), st);
            st.parryAtTick = -1;
        }
    }

    public void disable() {
        HandlerList.unregisterAll(this);
        for (var entry : players.entrySet()) {
            Player player = Bukkit.getPlayer(entry.getKey());
            if (player != null) resetCombo(player, entry.getValue());
            Vars.deleteTemp("-pedge::charge::" + entry.getKey());
            Vars.deleteTemp("-pedge::cd::" + entry.getKey() + "::Parry");
            Vars.deleteTemp("Cooldown::PEdgeParry::" + entry.getKey());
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
