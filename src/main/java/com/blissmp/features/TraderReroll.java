package com.blissmp.features;

import com.blissmp.BlissMP;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** Single-gem reroll that leaves both inputs in place throughout the animation. */
final class TraderReroll implements Listener {
    private final BlissMP plugin;
    private final Map<UUID, Session> sessions = new HashMap<>();

    private static final class Session {
        final UUID player, world;
        final int traderSlot;
        final ItemStack trader;
        final SwapGemSnapshot gem;
        int sounds;
        BukkitTask task;
        Session(Player player, SwapGemSnapshot gem) {
            this.player = player.getUniqueId();
            this.world = player.getWorld().getUID();
            this.traderSlot = player.getInventory().getHeldItemSlot();
            this.trader = player.getInventory().getItemInMainHand().clone();
            this.gem = gem;
        }
    }

    TraderReroll(BlissMP plugin) { this.plugin = plugin; }
    void enable() { plugin.getServer().getPluginManager().registerEvents(this, plugin); }
    boolean enabled() { return plugin.getConfig().getBoolean("trading.reroll.enabled", true); }

    void start(Player player) {
        UUID id = player.getUniqueId();
        if (!enabled() || sessions.containsKey(id)) return;
        SwapGemSnapshot gem = SwapGemSnapshot.capture(player);
        if (gem == null) {
            Text.send(player, "&cYou need a gem to use a Trader!");
            return;
        }
        ItemStack item = gem.item();
        if (gem.slot() == player.getInventory().getHeldItemSlot()
                || Bliss.isGem(player.getInventory().getItemInMainHand())) {
            Text.send(player, "&cThe Trader and gem must be separate items.");
            return;
        }
        if (!TraderRerollRules.eligible(Bliss.getGem(item), Bliss.getEnergy(item), item.getAmount())) {
            Text.send(player, "&cYour selected gem is stacked, unrecognized or has invalid energy.");
            return;
        }
        Session session = new Session(player, gem);
        sessions.put(id, session);
        Vars.setTemp("-trading::" + id, true);
        session.task = Bukkit.getScheduler().runTaskTimer(plugin, () -> tick(session), 0L, 10L);
    }

    private boolean valid(Session session, Player player) {
        String uuid = session.player.toString();
        return player != null && player.isOnline() && !player.isDead()
                && session.world.equals(player.getWorld().getUID()) && enabled()
                && Boolean.TRUE.equals(Vars.getTemp("-trading::" + uuid))
                && !Vars.isSet("NoTrader::" + uuid) && !Vars.isTempSet("-NoTrader::" + uuid)
                && !BlissGemOps.blissHasRestrictedMythic(player)
                && !containsGold(player)
                && player.getInventory().getHeldItemSlot() == session.traderSlot
                && session.trader.equals(player.getInventory().getItem(session.traderSlot))
                && session.gem.isUnchanged(player);
    }

    private boolean containsGold(Player player) {
        for (ItemStack item : player.getInventory().getContents()) {
            if (Bliss.isGoldGem(item)) return true;
        }
        return false;
    }

    private void tick(Session session) {
        if (sessions.get(session.player) != session) return;
        Player player = Bukkit.getPlayer(session.player);
        if (!valid(session, player)) {
            cancel(session.player);
            if (player != null && player.isOnline() && !player.isDead()) Text.send(player, "&cTrader reroll cancelled; items were not consumed.");
            return;
        }
        if (session.sounds < 6) {
            player.playSound(player.getLocation(), "block.amethyst_block.break", 2f, 2f);
            session.sounds++;
            return;
        }
        ItemStack gem = session.gem.item();
        String old = Bliss.getGem(gem);
        int tier = Bliss.getTier(gem);
        int energy = Bliss.getEnergy(gem);
        List<String> choices = TraderRerollRules.alternatives(old);
        String chosen = choices.get(ThreadLocalRandom.current().nextInt(choices.size()));
        Object value = Vars.getTemp("gem::" + chosen + "::" + tier + "::" + energy);
        if (!(value instanceof ItemStack result) || result.getType().isAir()) {
            cancel(session.player);
            Text.send(player, "&cThe selected gem template is unavailable; your Trader was not consumed.");
            return;
        }
        ItemStack remaining = session.trader.clone();
        remaining.setAmount(remaining.getAmount() - 1);
        player.getInventory().setItem(session.gem.slot(), result.clone());
        player.getInventory().setItem(session.traderSlot, remaining.getAmount() == 0 ? null : remaining);
        cancel(session.player);
        player.playSound(player.getLocation(), "entity.player.levelup", 1f, 1f);
        Text.send(player, "<##FFD773>🔮 <##A4FEF1>You have traded your current gem to " + BlissGemOps.gemText(player, result));
        Bliss.resetCooldown(player);
        BlissGemOps.advance(player, "bliss/trader");
    }

    void cancel(UUID player) {
        Session session = sessions.remove(player);
        if (session == null) return;
        if (session.task != null) session.task.cancel();
        Vars.deleteTemp("-trading::" + player);
    }

    @EventHandler public void onWorldChange(PlayerChangedWorldEvent event) {
        cancel(event.getPlayer().getUniqueId());
    }

    void disable() {
        HandlerList.unregisterAll(this);
        for (UUID id : List.copyOf(sessions.keySet())) cancel(id);
    }
}
