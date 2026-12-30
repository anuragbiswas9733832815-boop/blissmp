package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.features.BlissGemOps;
import com.blissmp.features.SwapGemSnapshot;
import com.blissmp.features.TradingOptions;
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
import org.bukkit.event.block.BlockPlaceEvent;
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
import java.util.concurrent.ThreadLocalRandom;

/**
 * Conversion of {@code Gems/trading.sk} — the ultimate trading menu: opening
 * it from the trader head, the chance-based gem grid, the energy trade
 * button, and the trade/upgrader state cleanup on death, quit, respawn and
 * inventory close.
 *
 * <p>The updated menu selects one gem, preferring offhand, and only replaces
 * that exact unchanged gem after validating the requested outcome.</p>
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
    private final Map<Inventory, Set<String>> ownedGemTypes = new WeakHashMap<>();
    private final Map<Inventory, SwapGemSnapshot> tradeGems = new WeakHashMap<>();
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
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (openTradeGuis.contains(player.getOpenInventory().getTopInventory())) {
                player.closeInventory();
                clearTradeState(player);
                Vars.deleteTemp("-tradeExecuting::" + player.getUniqueId());
            }
        }
        openTradeGuis.clear();
        ownedGemTypes.clear();
        tradeGems.clear();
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

    private static boolean isTraderItem(ItemStack item) {
        if (item == null || item.getType().isAir()) return false;
        return TraderItemRules.hasTraderLore(Bliss.loreOf(item).stream().map(Text::plain).toList());
    }

    private static void sound(Player p, String key, float volume, float pitch) {
        p.playSound(net.kyori.adventure.sound.Sound.sound(
                net.kyori.adventure.key.Key.key(key),
                net.kyori.adventure.sound.Sound.Source.MASTER, volume, pitch));
    }

    private boolean ultimateEnabled() {
        return TradingOptions.enabled(plugin.getConfig(), "ultimate");
    }

    private int minimumEnergy() {
        return TradeSelectionRules.minimumEnergy(plugin.getConfig().getInt("trading.ultimate.minimum-remaining-energy", 3));
    }

    /** Validate the selected gem and every possible outcome before consuming a Trader. */
    private boolean canComplete(Player player, Inventory gui) {
        SwapGemSnapshot selected = tradeGems.get(gui);
        if (selected == null || !selected.isUnchanged(player)) return false;
        String uuid = player.getUniqueId().toString();
        int spent = Vars.getTempInt("-energyrequired::" + uuid, 0);
        ItemStack gem = selected.item();
        List<String> pool = gemNames(player.getUniqueId()).stream().map(String::valueOf).toList();
        String own = Bliss.getGem(gem);
        return TradeRollRules.canRoll(new TradeRollRules.Gem(own, Bliss.getGemTier(gem),
                        Bliss.getEnergy(gem), gem.getAmount()), pool, spent,
                Vars.getTempInt("-atenergy::" + uuid, -1), (name, tier, energy) -> {
                    ItemStack result = temp("gem::" + name + "::" + tier + "::" + energy);
                    return result != null && !result.getType().isAir();
                });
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
            if (!isTraderItem(p.getInventory().getItemInMainHand())) {
                return;
            }
            if (!ultimateEnabled()) {
                Text.send(p, "&cUltimate trading is disabled.");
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
            SwapGemSnapshot selected = SwapGemSnapshot.capture(p);
            if (selected == null) {
                Text.send(p, "&cYou need a gem to use the ultimate trading menu!");
                return;
            }
            ItemStack gem = selected.item();
            String own = Bliss.getGem(gem);
            Integer energy = Bliss.getEnergy(gem);
            if (Bliss.getTier(gem) != 2) {
                Text.send(p, "&cYou need a tier 2 gem to use the ultimate trading menu!");
                return;
            }
            if (!GEM_NAME_POOL.contains(own) || energy == null || energy < 0 || energy > 10
                    || gem.getAmount() != 1) {
                Text.send(p, "&cYour selected gem is stacked, unrecognized or has invalid energy.");
                return;
            }
            List<Object> pool = new java.util.ArrayList<>(GEM_NAME_POOL);
            pool.remove(own);
            setGemNames(p.getUniqueId(), pool);
            Vars.setTemp("-atenergy::" + uuid, energy);
            Vars.setTemp("-energyrequired::" + uuid, 0);
            Vars.setTemp("-trading::" + uuid, true);
            Inventory gui = Bukkit.createInventory(null, 27, Text.mm(MENU_TITLE_MINI));
            openTradeGuis.add(gui);
            Set<String> owned = Set.of(own);
            ownedGemTypes.put(gui, owned);
            tradeGems.put(gui, selected);
            tradeSessionSeq.merge(p.getUniqueId(), 1L, Long::sum);
            ItemStack pane = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
            var meta = pane.getItemMeta();
            if (meta != null) {
                meta.displayName(Text.mm(" "));
                pane.setItemMeta(meta);
            }
            for (int slot = 0; slot < 27; slot++) gui.setItem(slot, pane.clone());
            redrawTradeMenu(gui, pool, owned, 0, energy);
            p.openInventory(gui);
            if (p.getOpenInventory().getTopInventory() != gui) {
                openTradeGuis.remove(gui);
                ownedGemTypes.remove(gui);
                tradeGems.remove(gui);
                clearTradeState(p);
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
            ownedGemTypes.remove(closed);
            tradeGems.remove(closed);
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
            long session = tradeSessionSeq.getOrDefault(p.getUniqueId(), 0L);
            Vars.setTemp("-tradeExecuting::" + uuid, true);
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                try {
                    if (!p.isOnline() || p.isDead() || p.getOpenInventory().getTopInventory() != top
                            || !openTradeGuis.contains(top) || !tempTrue("-trading::" + uuid)
                            || tradeSessionSeq.getOrDefault(p.getUniqueId(), 0L) != session) return;
                    if (!ultimateEnabled() || Vars.isSet("NoTrader::" + uuid)
                            || tempSet("-NoTrader::" + uuid) || BlissGemOps.blissHasRestrictedMythic(p)) {
                        Text.send(p, "&cUltimate trading is no longer available.");
                        return;
                    }
                    int energy = Vars.getTempInt("-atenergy::" + uuid, -1);
                    if (energy < minimumEnergy()) {
                        sound(p, "block.note_block.pling", 3f, 0.5f);
                        Text.send(p, "&cYou don't have enough energy!");
                        return;
                    }
                    if (!canComplete(p, top)) {
                        Text.send(p, "&cYour gems changed or a trade result is unavailable. Reopen the menu.");
                        return;
                    }
                    int traderSlot = findTrader(p);
                    if (traderSlot < 0) {
                        Text.send(p, "&cYou need a Trader item to complete this trade!");
                        return;
                    }
                    SwapGemSnapshot selected = tradeGems.get(top);
                    List<Object> pool = gemNames(p.getUniqueId());
                    String chosen = String.valueOf(pool.get(ThreadLocalRandom.current().nextInt(pool.size())));
                    ItemStack template = temp("gem::" + chosen + "::" + Bliss.getTier(selected.item()) + "::" + energy);
                    if (template == null || template.getType().isAir()) {
                        Text.send(p, "&cThe selected result is unavailable; your Trader was not consumed.");
                        return;
                    }
                    ItemStack trader = p.getInventory().getItem(traderSlot).clone();
                    trader.setAmount(trader.getAmount() - 1);
                    p.getInventory().setItem(selected.slot(), template.clone());
                    p.getInventory().setItem(traderSlot, trader.getAmount() == 0 ? null : trader);
                    Vars.set("Energy::" + uuid, energy);
                    sound(p, "entity.player.levelup", 1f, 1f);
                    Text.send(p, "<##FFD773>🔮 <##A4FEF1>You have traded your current gem to "
                            + BlissGemOps.gemText(p, template));
                    Bliss.resetCooldown(p);
                    BlissGemOps.advance(p, "bliss/trader");
                    p.closeInventory();
                } finally {
                    Vars.deleteTemp("-tradeExecuting::" + uuid);
                }
            }, 1L);
        }

        private int findTrader(Player p) {
            var inv = p.getInventory();
            String name = Text.plain(Text.mm("<##E9C2FF>&lᴛʀᴀᴅᴇʀ"));
            for (int i = 0; i < inv.getSize(); i++) {
                ItemStack item = inv.getItem(i);
                if (item != null && !item.getType().isAir() && !Bliss.isGem(item)
                        && Text.plain(Bliss.itemName(item)).contains(name)) return i;
            }
            return -1;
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
            if (!tempTrue("-trading::" + uuid) || tempTrue("-tradeExecuting::" + uuid)) {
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
            int energyRequired = Vars.getTempInt("-energyrequired::" + uuid, 0);
            int atEnergy = Vars.getTempInt("-atenergy::" + uuid, 0);
            Set<String> owned = ownedGemTypes.getOrDefault(top, Set.of());
            TradeSelectionRules.Action action = TradeSelectionRules.choose(
                    owned.contains(gem), inPool, currentPool.size(), atEnergy, energyRequired);
            if (action == TradeSelectionRules.Action.NONE) {
                sound(p, "block.note_block.pling", 1f, 0.5f);
                return;
            }
            if (action == TradeSelectionRules.Action.EXCLUDE) {
                currentPool.removeIf(entry -> gem.equals(String.valueOf(entry)));
                energyRequired++;
                atEnergy--;
            } else {
                currentPool.add(gem);
                energyRequired--;
                atEnergy++;
            }
            setGemNames(p.getUniqueId(), currentPool);
            Vars.setTemp("-energyrequired::" + uuid, energyRequired);
            Vars.setTemp("-atenergy::" + uuid, atEnergy);
            redrawTradeMenu(top, currentPool, owned, energyRequired, atEnergy);
            sound(p, "ui.button.click", 0.6f, 1.4f);
        }

        private void redrawTradeMenu(Inventory gui, List<Object> pool, Set<String> owned,
                                     int energyRequired, int atEnergy) {
            int chance = 100 / Math.max(1, pool.size());
            for (var entry : GEM_SLOT_INDEX.entrySet()) {
                String gem = entry.getKey();
                String variant = owned.contains(gem) ? "02" : pool.contains(gem) ? String.valueOf(chance) : "0";
                ItemStack template = temp("tradegui::" + gem + "2::" + variant);
                if (template != null) gui.setItem(entry.getValue(), template.clone());
            }
            ItemStack trade = energyRequired > 0 ? temp("energyitem::trade::" + atEnergy) : null;
            if (trade == null) trade = temp("energyitem::broken");
            if (trade != null) {
                ItemStack stack = trade.clone();
                if (energyRequired > 0) stack.setAmount(Math.min(energyRequired, stack.getMaxStackSize()));
                gui.setItem(13, stack);
            }
        }

        // ---- blanket cancel of clicks inside the menu ------------------

        @EventHandler(priority = EventPriority.NORMAL)
        public void onCancelAnyClick(InventoryClickEvent event) {
            if (openTradeGuis.contains(event.getView().getTopInventory())) event.setCancelled(true);
        }

        @EventHandler(priority = EventPriority.NORMAL)
        public void onCancelAnyDrag(org.bukkit.event.inventory.InventoryDragEvent event) {
            if (openTradeGuis.contains(event.getView().getTopInventory())) {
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
            if (isTraderItem(event.getPlayer().getInventory().getItemInMainHand())) {
                event.setCancelled(true);
            }
        }

        /** Prevent the Trader head from being placed, regardless of which hand placed it. */
        @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
        public void onTraderPlace(BlockPlaceEvent event) {
            if (isTraderItem(event.getItemInHand())) event.setCancelled(true);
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
            Vars.deleteTemp("-tradeExecuting::" + p.getUniqueId());
            if (tempSet("-trading::" + p.getUniqueId())) {
                clearTradeState(p);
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
