package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.features.BlissGemOps;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Conversion of {@code Gems/trading.sk} — the ultimate trading menu: opening
 * it from the trader head, the chance-based gem grid, the energy trade
 * button, and the trade/upgrader state cleanup on death, quit, respawn and
 * inventory close.
 *
 * <p>Skript quirks preserved: the menu only opens when the player carries a
 * tier-2 gem; {@code {-atenergy}} keeps the <em>last</em> gem's energy;
 * {@code TradeGUIChance} is {@code floor(100 / remaining gems)} which lines up
 * exactly with the {@code tradegui::<gem>2::<chance>} template keys built by
 * {@code items.sk} ({@code 100, 50, 33, 25, 20, 16, 14, 12}); slot indices are
 * matched against {@code event.getSlot()} (so bottom-inventory clicks with the
 * same index also trigger, as in the original); and both inventory-close
 * handlers run, leaving {@code gemnames} ultimately unset.</p>
 */
public final class TradingFeature implements Feature {

    /** Menu title (legacy {@code &b} + leading space, as in the source). */
    private static final String MENU_TITLE = " ᴜʟᴛɪᴍᴀᴛᴇ ᴛʀᴀᴅɪɴɢ ᴍᴇɴᴜ";
    private static final String MENU_TITLE_MINI = "&b" + MENU_TITLE;

    /** Gem slots of the trading grid: slot → gem name. */
    private static final Map<Integer, String> GEM_SLOTS = Map.ofEntries(
            Map.entry(9, "life"),
            Map.entry(10, "strength"),
            Map.entry(11, "fire"),
            Map.entry(12, "speed"),
            Map.entry(14, "wealth"),
            Map.entry(15, "flux"),
            Map.entry(16, "astra"),
            Map.entry(17, "puff"));

    /** Slot → template key ({@code tradegui::<gem>2}). */
    private static final Map<String, Integer> GEM_SLOT_INDEX = Map.of(
            "life", 9, "strength", 10, "fire", 11, "speed", 12,
            "wealth", 14, "flux", 15, "astra", 16, "puff", 17);

    private static final List<String> GEM_NAME_POOL = List.of(
            "strength", "fire", "speed", "wealth", "flux", "astra", "puff", "life");

    private final Set<Inventory> openTradeGuis =
            Collections.newSetFromMap(new WeakHashMap<>());
    private final Map<UUID, Long> tradeSessionSeq = new ConcurrentHashMap<>();
    private Listener listener;

    @Override
    public String name() {
        return "Gems/trading.sk";
    }

    @Override
    public void enable(BlissMP plugin) {
        this.plugin = plugin;
        listener = new TradeListener();
        plugin.getServer().getPluginManager().registerEvents(listener, plugin);
    }

    @Override
    public void disable() {
        openTradeGuis.clear();
        tradeSessionSeq.clear();
        if (listener != null) {
            HandlerList.unregisterAll(listener);
            listener = null;
        }
    }

    // ------------------------------------------------------------------
    // helpers
    // ------------------------------------------------------------------

    private static boolean tempTrue(String key) {
        return Boolean.TRUE.equals(Vars.getTemp(key));
    }

    private static boolean tempSet(String key) {
        return Vars.isTempSet(key);
    }

    private static ItemStack temp(String key) {
        Object v = Vars.getTemp(key);
        return v instanceof ItemStack item ? item : null;
    }

    private static List<Object> gemNames(UUID uuid) {
        Object v = Vars.get("gemnames::" + uuid + "::*");
        return v instanceof List<?> list ? new java.util.ArrayList<>(list)
                : new java.util.ArrayList<>();
    }

    private static void setGemNames(UUID uuid, List<Object> names) {
        Vars.set("gemnames::" + uuid + "::*", names);
    }

    private static void removeGemName(UUID uuid, String gem) {
        List<Object> names = gemNames(uuid);
        names.removeIf(v -> String.valueOf(v).equals(gem));
        setGemNames(uuid, names);
    }

    /** Skript: {@code TradeGUIChance(p)}. */
    private static void tradeGuiChance(Player p) {
        int remaining = gemNames(p.getUniqueId()).size();
        if (remaining <= 0) {
            // Skript: 100 / 0 fails → {-numgemchance} stays unset; the follow-up
            // loop over the (empty) gemnames list then does nothing.
            return;
        }
        Vars.setTemp("-numgemchance::" + p.getUniqueId(), 100 / remaining);
    }

    /** Skript: {@code ClearTradeState(p)}. */
    static void clearTradeState(Player p) {
        String uuid = p.getUniqueId().toString();
        Vars.deleteTemp("-trading::" + uuid);
        Vars.deleteTemp("-processing::" + uuid);
        Vars.deleteTemp("-atenergy::" + uuid);
        Vars.deleteTemp("-energyrequired::" + uuid);
        Vars.deleteTemp("-numgemchance::" + uuid);
        Vars.delete("gemnames::" + uuid + "::*");
        Vars.deleteTemp("-upgrader::" + uuid);
    }

    private static boolean loreContains(ItemStack item, String needle) {
        if (item == null || item.getType().isAir()) {
            return false;
        }
        String plainNeedle = Text.plain(Text.mm(needle));
        for (var line : Bliss.loreOf(item)) {
            if (Text.plain(line).equals(plainNeedle)) {
                return true;
            }
        }
        return false;
    }

    private static void sound(Player p, String key, float volume, float pitch) {
        p.playSound(net.kyori.adventure.sound.Sound.sound(
                net.kyori.adventure.key.Key.key(key),
                net.kyori.adventure.sound.Sound.Source.MASTER, volume, pitch));
    }

    // ------------------------------------------------------------------
    // listener
    // ------------------------------------------------------------------

    private final class TradeListener implements Listener {

        // ---- open the menu (left click on the trader head) ------------

        @EventHandler(priority = EventPriority.NORMAL)
        public void onLeftClick(PlayerInteractEvent event) {
            if (event.getHand() != EquipmentSlot.HAND) {
                return;
            }
            if (event.getAction() != Action.LEFT_CLICK_AIR
                    && event.getAction() != Action.LEFT_CLICK_BLOCK) {
                return;
            }
            Player p = event.getPlayer();
            String uuid = p.getUniqueId().toString();
            if (!loreContains(p.getInventory().getItemInMainHand(),
                    "&7ʟᴇғᴛ ᴄʟɪᴄᴋ ғᴏʀ ᴜʟᴛɪᴍᴀᴛᴇ ᴛʀᴀᴅɪɴɢ ᴍᴇɴᴜ")) {
                return;
            }
            if (BlissGemOps.blissHasRestrictedMythic(p)) {
                Text.send(p, "You have a mythic gem, you can't trade it");
                return;
            }
            if (Vars.isSet("NoTrader::" + uuid) || tempSet("-NoTrader::" + uuid)) {
                return;
            }
            if (tempSet("-trading::" + uuid)) {
                return;
            }
            boolean tier2 = false;
            for (ItemStack it : p.getInventory().getContents()) {
                if (it == null) {
                    continue;
                }
                if (Bliss.isGem(it)) {
                    Integer energy = Bliss.getEnergy(it);
                    if (energy != null) {
                        Vars.setTemp("-atenergy::" + uuid, energy);
                    }
                    if (Bliss.getTier(it) == 2) {
                        setGemNames(p.getUniqueId(), new java.util.ArrayList<>(GEM_NAME_POOL));
                        tier2 = true;
                        Vars.setTemp("-trading::" + uuid, true);
                    }
                }
            }
            if (!tier2) {
                return;
            }
            setGemNames(p.getUniqueId(), new java.util.ArrayList<>(GEM_NAME_POOL));
            Inventory gui = Bukkit.createInventory(null, 27, Text.mm(MENU_TITLE_MINI));
            openTradeGuis.add(gui);
            tradeSessionSeq.merge(p.getUniqueId(), 1L, Long::sum);
            p.openInventory(gui);
            Vars.setTemp("-trading::" + uuid, true);

            int slot = 0;
            boolean filled = false;
            for (ItemStack it : p.getInventory().getContents()) {
                if (it == null) {
                    continue;
                }
                String gem = Bliss.getGem(it);
                if (gem == null || !GEM_SLOT_INDEX.containsKey(gem)) {
                    continue;
                }
                removeGemName(p.getUniqueId(), gem);
                if (!filled) {
                    ItemStack pane = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
                    var meta = pane.getItemMeta();
                    if (meta != null) {
                        meta.displayName(Text.mm(" "));
                        pane.setItemMeta(meta);
                    }
                    for (int i = 0; i < 27; i++) {
                        if (slot < 27) {
                            gui.setItem(slot, pane.clone());
                        }
                        slot++;
                    }
                    filled = true;
                }
                fillMenu(gui, gem, "14");
            }
        }

        /** Slots 9–17 with the player's own gem marked {@code ::02}. */
        private void fillMenu(Inventory gui, String ownGem, String variant) {
            for (var entry : GEM_SLOT_INDEX.entrySet()) {
                String key = "tradegui::" + entry.getKey() + "2::"
                        + (entry.getKey().equals(ownGem) ? "02" : variant);
                ItemStack template = temp(key);
                if (template != null) {
                    gui.setItem(entry.getValue(), template.clone());
                }
            }
            ItemStack broken = temp("energyitem::broken");
            if (broken != null) {
                gui.setItem(13, broken.clone());
            }
        }

        // ---- inventory close (both Skript handlers, in order) ----------

        @EventHandler(priority = EventPriority.NORMAL)
        public void onInventoryClose(InventoryCloseEvent event) {
            if (!(event.getPlayer() instanceof Player p)) {
                return;
            }
            Inventory closed = event.getInventory();
            boolean wasTracked = openTradeGuis.remove(closed);
            String uuid = p.getUniqueId().toString();
            if (!wasTracked || !tempTrue("-trading::" + uuid)) {
                return;
            }
            long closedSession = tradeSessionSeq.getOrDefault(p.getUniqueId(), 0L);
            // Skript: wait 5 ticks, then clear trade state if player hasn't opened a new session.
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (tradeSessionSeq.getOrDefault(p.getUniqueId(), 0L) != closedSession) {
                    return;
                }
                setGemNames(p.getUniqueId(), new java.util.ArrayList<>(GEM_NAME_POOL));
                Vars.setTemp("-energyrequired::" + uuid, 0);
                Vars.deleteTemp("-atenergy::" + uuid);
                Vars.deleteTemp("-trading::" + uuid);
                clearTradeState(p);
            }, 5L);
        }

        // ---- "Left Click to trade!" button -----------------------------

        @EventHandler(priority = EventPriority.NORMAL)
        public void onTradeButtonClick(InventoryClickEvent event) {
            if (!(event.getWhoClicked() instanceof Player p)) {
                return;
            }
            Inventory top = event.getView().getTopInventory();
            if (!openTradeGuis.contains(top)) {
                return;
            }
            String uuid = p.getUniqueId().toString();
            if (!tempTrue("-trading::" + uuid)) {
                return;
            }
            event.setCancelled(true);
            if (!top.equals(event.getClickedInventory())) {
                return;
            }
            ItemStack current = event.getCurrentItem();
            if (!loreContains(current, "&fLeft Click to trade!")) {
                return;
            }
            if (tempTrue("-tradeExecuting::" + uuid)) {
                return;
            }
            Integer atEnergy = (Vars.getTemp("-atenergy::" + uuid) instanceof Number n)
                    ? n.intValue() : null;
            boolean enough = atEnergy != null && atEnergy > 2;
            if (enough) {
                Vars.setTemp("-tradeExecuting::" + uuid, true);
                Vars.setTemp("-trading::" + uuid, true);
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    try {
                        if (!p.isOnline()) {
                            Vars.deleteTemp("-trading::" + uuid);
                            return;
                        }
                        p.closeInventory();
                        ItemStack traderHead = null;
                        for (ItemStack it : p.getInventory().getContents()) {
                            if (it != null && Text.plain(Bliss.itemName(it))
                                    .contains(Text.plain(Text.mm("<##E9C2FF>&lᴛʀᴀᴅᴇʀ")))) {
                                traderHead = it;
                                break;
                            }
                        }
                        if (traderHead == null) {
                            Vars.deleteTemp("-trading::" + uuid);
                            Text.send(p, "&cYou need a Trader item to complete this trade!");
                            return;
                        }
                        removeOne(p, traderHead);
                        BlissGemOps.tradingGem(p);
                        sound(p, "entity.player.levelup", 1f, 1f);
                        Vars.deleteTemp("-trading::" + uuid);
                        Bliss.resetCooldown(p);
                    } finally {
                        Vars.deleteTemp("-tradeExecuting::" + uuid);
                    }
                }, 1L);
            } else {
                p.closeInventory();
                sound(p, "block.note_block.pling", 3f, 0.5f);
                Text.send(p, "&cYou don't have enough energy!");
            }
        }

        private void removeOne(Player p, ItemStack template) {
            var inv = p.getInventory();
            for (int i = 0; i < inv.getSize(); i++) {
                ItemStack it = inv.getItem(i);
                if (it != null && !it.getType().isAir() && it.isSimilar(template)) {
                    if (it.getAmount() <= 1) {
                        inv.setItem(i, new ItemStack(Material.AIR));
                    } else {
                        it.setAmount(it.getAmount() - 1);
                        inv.setItem(i, it);
                    }
                    return;
                }
            }
        }

        // ---- prismarine shard: select a gem to trade -------------------

        @EventHandler(priority = EventPriority.NORMAL)
        public void onGemSlotClick(InventoryClickEvent event) {
            if (!(event.getWhoClicked() instanceof Player p)) {
                return;
            }
            Inventory top = event.getView().getTopInventory();
            if (!openTradeGuis.contains(top)) {
                return;
            }
            ItemStack current = event.getCurrentItem();
            if (current == null || current.getType() != Material.PRISMARINE_SHARD) {
                return;
            }
            String uuid = p.getUniqueId().toString();
            if (!tempTrue("-trading::" + uuid)) {
                return;
            }
            event.setCancelled(true);
            if (!top.equals(event.getClickedInventory())) {
                return;
            }
            String gem = GEM_SLOTS.get(event.getSlot());
            if (gem == null) {
                return;
            }
            List<Object> currentPool = gemNames(p.getUniqueId());
            boolean inPool = false;
            for (Object entry : currentPool) {
                if (gem.equals(String.valueOf(entry))) {
                    inPool = true;
                    break;
                }
            }
            // Ignore clicks on already-excluded slots, the player's own gem, or when only 1 gem remains
            if (!inPool || currentPool.size() <= 1) {
                return;
            }
            int energyRequired = (Vars.getTemp("-energyrequired::" + uuid) instanceof Number n)
                    ? n.intValue() : 0;
            energyRequired += 1;
            Vars.setTemp("-energyrequired::" + uuid, energyRequired);
            int atEnergy = (Vars.getTemp("-atenergy::" + uuid) instanceof Number n)
                    ? n.intValue() : 0;
            atEnergy -= 1;
            if (atEnergy < 0) {
                atEnergy = 0;
            }
            Vars.setTemp("-atenergy::" + uuid, atEnergy);
            // slot 13 = stack of "energyrequired" trade-shells in the current state
            Inventory top = event.getView().getTopInventory();
            ItemStack trade = temp("energyitem::trade::" + atEnergy);
            if (energyRequired <= 0 || trade == null) {
                top.setItem(13, new ItemStack(Material.AIR));
            } else {
                ItemStack stack = trade.clone();
                stack.setAmount(Math.min(energyRequired, stack.getMaxStackSize()));
                top.setItem(13, stack);
            }

            ItemStack brokenVariant = temp("tradegui::" + gem + "2::0");
            if (brokenVariant != null) {
                top.setItem(event.getSlot(), brokenVariant.clone());
            }
            removeGemName(p.getUniqueId(), gem);
            tradeGuiChance(p);

            Integer chance = (Vars.getTemp("-numgemchance::" + uuid) instanceof Number n)
                    ? n.intValue() : null;
            for (Object o : gemNames(p.getUniqueId())) {
                String name = String.valueOf(o);
                Integer slot = GEM_SLOT_INDEX.get(name);
                if (slot == null || chance == null) {
                    continue;
                }
                ItemStack template = temp("tradegui::" + name + "2::" + chance);
                if (template != null) {
                    top.setItem(slot, template.clone());
                }
            }
        }

        // ---- blanket cancel of clicks inside the menu ------------------

        @EventHandler(priority = EventPriority.NORMAL)
        public void onCancelAnyClick(InventoryClickEvent event) {
            if (!(event.getWhoClicked() instanceof Player p)) {
                return;
            }
            String uuid = p.getUniqueId().toString();
            if (tempTrue("-trading::" + uuid)
                    && Text.plain(event.getView().title()).equals(
                    Text.plain(Text.mm(MENU_TITLE_MINI)))) {
                event.setCancelled(true);
            }
        }

        @EventHandler(priority = EventPriority.NORMAL)
        public void onCancelAnyDrag(org.bukkit.event.inventory.InventoryDragEvent event) {
            if (!(event.getWhoClicked() instanceof Player p)) {
                return;
            }
            String uuid = p.getUniqueId().toString();
            if (tempTrue("-trading::" + uuid)
                    && Text.plain(event.getView().title()).contains(
                    Text.plain(Text.mm(MENU_TITLE_MINI)))) {
                event.setCancelled(true);
            }
        }

        @EventHandler(priority = EventPriority.NORMAL)
        public void onCancelClickAction(InventoryClickEvent event) {
            if (!(event.getWhoClicked() instanceof Player p)) {
                return;
            }
            String uuid = p.getUniqueId().toString();
            if (!tempTrue("-trading::" + uuid)) {
                return;
            }
            if (!Text.plain(event.getView().title()).equals(
                    Text.plain(Text.mm(MENU_TITLE_MINI)))) {
                return;
            }
            var action = event.getClick();
            boolean lmb = action.isLeftClick();
            boolean rmb = action.isRightClick();
            if (lmb || rmb) {
                // Both the sneaking and non-sneaking Skript branches cancel here.
                event.setCancelled(true);
            }
        }

        // ---- right click on the trader head itself ---------------------

        @EventHandler(priority = EventPriority.NORMAL)
        public void onRightClickTraderHead(PlayerInteractEvent event) {
            if (event.getHand() != EquipmentSlot.HAND) {
                return;
            }
            if (event.getAction() != Action.RIGHT_CLICK_AIR
                    && event.getAction() != Action.RIGHT_CLICK_BLOCK) {
                return;
            }
            if (loreContains(event.getPlayer().getInventory().getItemInMainHand(),
                    "&7ʟᴇғᴛ ᴄʟɪᴄᴋ ғᴏʀ ᴜʟᴛɪᴍᴀᴛᴇ ᴛʀᴀᴅɪɴɢ ᴍᴇɴᴜ")) {
                event.setCancelled(true);
            }
        }

        // ---- lifecycle cleanup ----------------------------------------

        @EventHandler(priority = EventPriority.NORMAL)
        public void onJoin(PlayerJoinEvent event) {
            Player p = event.getPlayer();
            if (tempSet("-trading::" + p.getUniqueId())) {
                clearTradeState(p);
            }
        }

        @EventHandler(priority = EventPriority.NORMAL)
        public void onQuit(PlayerQuitEvent event) {
            Player p = event.getPlayer();
            tradeSessionSeq.remove(p.getUniqueId());
            if (tempSet("-trading::" + p.getUniqueId())) {
                clearTradeState(p);
            }
        }

        @EventHandler(priority = EventPriority.NORMAL)
        public void onTradeGuiDrag(org.bukkit.event.inventory.InventoryDragEvent event) {
            if (openTradeGuis.contains(event.getView().getTopInventory())) {
                event.setCancelled(true);
            }
        }

        @EventHandler(priority = EventPriority.NORMAL)
        public void onRespawn(PlayerRespawnEvent event) {
            Player p = event.getPlayer();
            if (tempSet("-trading::" + p.getUniqueId())) {
                clearTradeState(p);
            }
            if (tempTrue("-upgrader::" + p.getUniqueId())) {
                Vars.deleteTemp("-upgrader::" + p.getUniqueId());
                clearTradeState(p);
            }
        }

        @EventHandler(priority = EventPriority.NORMAL)
        public void onPlayerDeath(org.bukkit.event.entity.PlayerDeathEvent event) {
            Player victim = event.getEntity();
            String uuid = victim.getUniqueId().toString();
            if (tempSet("-trading::" + uuid)) {
                clearTradeState(victim);
            }
            // The original's unconditional deletes after the trading check:
            Vars.deleteTemp("-processing::" + uuid);
            Vars.deleteTemp("-trading::" + uuid);
            Vars.deleteTemp("-energyrequired::" + uuid);
            Vars.deleteTemp("-atenergy::" + uuid);
            Vars.delete("gemnames::" + uuid + "::*");
            if (tempTrue("-upgrader::" + uuid)) {
                Vars.deleteTemp("-upgrader::" + uuid);
                clearTradeState(victim);
            }
        }

        @EventHandler(priority = EventPriority.NORMAL)
        public void onEntityDeath(EntityDeathEvent event) {
            // Skript `on death` (any entity) + the upgrader attacker variant.
            var victim = event.getEntity();
            String victimId = victim.getUniqueId().toString();
            if (tempSet("-trading::" + victimId) && victim instanceof Player player) {
                clearTradeState(player);
            }
            Player killer = victim instanceof org.bukkit.entity.LivingEntity living
                    ? living.getKiller() : null;
            if (killer != null && tempTrue("-upgrader::" + killer.getUniqueId())) {
                Vars.deleteTemp("-upgrader::" + victimId);
                if (victim instanceof Player player) {
                    clearTradeState(player);
                }
            }
        }
    }

    /** Wired by {@link #enable} for delayed tasks. */
    private org.bukkit.plugin.Plugin plugin;

}
