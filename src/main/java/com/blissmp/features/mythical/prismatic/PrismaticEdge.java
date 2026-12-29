package com.blissmp.features.mythical.prismatic;

import com.blissmp.BlissMP;
import com.blissmp.features.dev.HonoredControlRoom;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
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
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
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
    }

    public void enable(BlissMP plugin) {
        defaultValue("reachEnabled", true);
        defaultValue("reachBase", 3);
        defaultValue("reachStep", .25);
        defaultValue("reachMax", 5);
        defaultValue("comboWindow", 40);
        defaultValue("manaPerHit", 1);
        defaultValue("decayTicks", 40);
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

    public void tick() {
        for (var entry : players.entrySet()) {
            Player player = Bukkit.getPlayer(entry.getKey());
            EdgeState st = entry.getValue();
            if (player == null || !player.isOnline()) continue;
            if (!allowed(player)) {
                resetCombo(player, st);
                continue;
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
    }

    @EventHandler public void onDeath(PlayerDeathEvent event) {
        EdgeState st = players.get(event.getEntity().getUniqueId());
        if (st != null) resetCombo(event.getEntity(), st);
    }

    public void disable() {
        HandlerList.unregisterAll(this);
        for (var entry : players.entrySet()) {
            Player player = Bukkit.getPlayer(entry.getKey());
            if (player != null) resetCombo(player, entry.getValue());
            Vars.deleteTemp("-pedge::charge::" + entry.getKey());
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
