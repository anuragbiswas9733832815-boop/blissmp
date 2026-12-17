package com.blissmp.features;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Conversion of {@code Main system/nodupe.sk} — the gem/mythical/mace/dragon-egg
 * duplication guards: click cancellation rules, drop/pickup protection, the
 * one-gem-per-inventory sweep ({@code noextraGems}) and the 15-second repeat
 * while a player is online.
 *
 * <p>All Skript {@code on inventory click} blocks are independent — each only
 * ever sets {@code cancelled} — so they run inside one listener method in the
 * original order.</p>
 */
public final class NoDupeFeature implements Feature {

    private Listener listener;
    private final Map<UUID, BukkitTask> gemLoops = new HashMap<>();

    @Override
    public String name() {
        return "nodupe.sk";
    }

    @Override
    public void enable(BlissMP plugin) {
        listener = new NoDupeListener();
        plugin.getServer().getPluginManager().registerEvents(listener, plugin);
        for (Player online : Bukkit.getOnlinePlayers()) {
            startGemLoop(online);
        }
    }

    private void startGemLoop(Player player) {
        UUID uuid = player.getUniqueId();
        noextraGems(player);
        BukkitTask existing = gemLoops.remove(uuid);
        if (existing != null) {
            existing.cancel();
        }
        BukkitTask task = Bukkit.getScheduler().runTaskTimer(
                BlissMP.getInstance(), () -> {
                    Player online = Bukkit.getPlayer(uuid);
                    if (online == null || !online.isOnline()) {
                        BukkitTask self = gemLoops.remove(uuid);
                        if (self != null) {
                            self.cancel();
                        }
                        return;
                    }
                    // while player is online: if {-Options::MultipleGems} is false
                    if (Boolean.FALSE.equals(
                            Vars.getTemp("-Options::MultipleGems"))) {
                        noextraGems(online);
                    }
                }, 0L, 20L * 15);
        gemLoops.put(uuid, task);
    }

    @Override
    public void disable() {
        if (listener != null) {
            HandlerList.unregisterAll(listener);
            listener = null;
        }
        for (BukkitTask task : gemLoops.values()) {
            task.cancel();
        }
        gemLoops.clear();
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    /**
     * Skript's {@code "%item%"} string form used by the {@code contains
     * "bundle"/"mace"/...} checks: material name (spaced, like Skript prints
     * it) + display name + lore, compared case-insensitively like Skript's
     * string {@code contains}.
     */
    private static boolean itemContains(ItemStack item, String needle) {
        if (item == null || item.getType().isAir()) {
            return "".toLowerCase(Locale.ROOT).contains(needle.toLowerCase(Locale.ROOT));
        }
        StringBuilder text = new StringBuilder();
        text.append(item.getType().name().toLowerCase(Locale.ROOT).replace('_', ' '));
        Component name = Bliss.itemName(item);
        if (name != null) {
            text.append(' ').append(Text.plain(name));
        }
        for (Component line : Bliss.loreOf(item)) {
            text.append(' ').append(Text.plain(line));
        }
        return text.toString().toLowerCase(Locale.ROOT)
                .contains(needle.toLowerCase(Locale.ROOT));
    }

    private static boolean actionIs(ClickType click, ClickType... any) {
        for (ClickType type : any) {
            if (click == type) {
                return true;
            }
        }
        return false;
    }

    private static boolean isDragonEggGuiOpen() {
        return Boolean.FALSE.equals(Vars.getTemp("-dragon::egggui"));
    }

    private static boolean isMaceGuiOpen() {
        return Boolean.FALSE.equals(Vars.getTemp("-mace::gui"));
    }

    private static boolean isProg1() {
        return Boolean.TRUE.equals(Vars.get("Prog1"));
    }

    private static boolean isTrading(Player player) {
        return Boolean.TRUE.equals(
                Vars.getTemp("-trading::" + player.getUniqueId()));
    }

    // ------------------------------------------------------------------
    // noextraGems(p) — keep only the first gem, vaporise the rest
    // ------------------------------------------------------------------

    /** Skript: {@code noextraGems(p)}. */
    public static void noextraGems(Player player) {
        PlayerInventory inventory = player.getInventory();
        boolean foundGem = false;
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            ItemStack item = inventory.getItem(slot);
            if (Bliss.isGem(item)) {
                if (foundGem) {
                    inventory.setItem(slot, new ItemStack(Material.AIR));
                } else {
                    foundGem = true;
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // isMythicalGem(item) — kept for parity with the script's function
    // ------------------------------------------------------------------

    /** Skript: {@code isMythicalGem(item)}. */
    public static boolean isMythicalGem(ItemStack item) {
        String name = Bliss.itemName(item) == null
                ? "" : Text.plain(Bliss.itemName(item));
        String flat = name.toLowerCase(Locale.ROOT);
        // The original needles are legacy &x colour codes; the plain name of a
        // heretic/auratus gem contains the same visible text.
        return flat.contains("\u02d0\u029c\u025b\u0280\u025b\u02e2\u0131\u029c \u0299\u029c\u025bm")
                || flat.contains("\u0280\u0254\u0254\u0280\u0287\u0281\u0255 \u0299\u029c\u025bm");
    }

    // ------------------------------------------------------------------
    // Listeners
    // ------------------------------------------------------------------

    private final class NoDupeListener implements Listener {

        // --------------------------------------------------------------
        // on right click (trading lock) + decorated-pot protection
        // --------------------------------------------------------------
        @EventHandler(priority = EventPriority.NORMAL)
        public void onInteract(PlayerInteractEvent event) {
            Player player = event.getPlayer();

            // on right click: {-trading::uuid} is true → cancel
            if ((event.getAction() == Action.RIGHT_CLICK_AIR
                    || event.getAction() == Action.RIGHT_CLICK_BLOCK)
                    && isTrading(player)) {
                event.setCancelled(true);
            }

            // on PlayerInteractEvent: decorated pot + gem in either hand
            if (event.getClickedBlock() != null
                    && event.getClickedBlock().getType() == Material.DECORATED_POT
                    && event.getHand() != null) {
                if (event.getHand() == EquipmentSlot.HAND
                        && Bliss.isGem(player.getInventory().getItemInMainHand())) {
                    event.setCancelled(true);
                }
                if (event.getHand() == EquipmentSlot.OFF_HAND
                        && Bliss.isGem(player.getInventory().getItemInOffHand())) {
                    event.setCancelled(true);
                }
            }
        }

        // --------------------------------------------------------------
        // item frame / allay protection
        // --------------------------------------------------------------
        @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
        public void onInteractEntity(PlayerInteractEntityEvent event) {
            if (!(event.getPlayer() instanceof Player player)) {
                return;
            }
            var rightClicked = event.getRightClicked();
            var type = rightClicked.getType();
            boolean protectedTarget = type == org.bukkit.entity.EntityType.ITEM_FRAME
                    || type == org.bukkit.entity.EntityType.GLOW_ITEM_FRAME
                    || type == org.bukkit.entity.EntityType.ARMOR_STAND
                    || type == org.bukkit.entity.EntityType.ALLAY;
            if (!protectedTarget) {
                return;
            }
            if (event.getHand() == EquipmentSlot.HAND
                    && Bliss.isGem(player.getInventory().getItemInMainHand())) {
                event.setCancelled(true);
            }
            if (event.getHand() == EquipmentSlot.OFF_HAND
                    && Bliss.isGem(player.getInventory().getItemInOffHand())) {
                event.setCancelled(true);
            }
        }

        // --------------------------------------------------------------
        // All `on inventory click` blocks (original order)
        // --------------------------------------------------------------
        @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
        public void onClick(InventoryClickEvent event) {
            if (!(event.getWhoClicked() instanceof Player player)) {
                return;
            }
            Inventory clicked = event.getClickedInventory();
            Inventory top = event.getView().getTopInventory();
            boolean clickedTop = clicked != null && clicked.equals(top);
            boolean clickedOwn = clicked != null && clicked.equals(player.getInventory());
            ClickType click = event.getClick();
            ItemStack currentItem = event.getCurrentItem();
            ItemStack cursor = event.getCursor();
            ItemStack hotbarItem = (click == ClickType.NUMBER_KEY && event.getHotbarButton() >= 0)
                    ? player.getInventory().getItem(event.getHotbarButton())
                    : null;

            // --- gem protection in the open (top) inventory ---
            if (clickedTop) {
                if (actionIs(click, ClickType.LEFT, ClickType.RIGHT)
                        && Bliss.isGem(cursor)) {
                    event.setCancelled(true);
                }
                if (click == ClickType.SWAP_OFFHAND
                        && Bliss.isGem(player.getInventory().getItemInOffHand())) {
                    event.setCancelled(true);
                }
                if (hotbarItem != null && Bliss.isGem(hotbarItem)) {
                    event.setCancelled(true);
                }
            }
            // --- shift-click gem from the player's own inventory ---
            if (clickedOwn
                    && actionIs(click, ClickType.SHIFT_LEFT, ClickType.SHIFT_RIGHT)
                    && Bliss.isGem(currentItem)) {
                event.setCancelled(true);
            }

            // --- bundle vs gem swaps (both directions) ---
            if (actionIs(click, ClickType.LEFT, ClickType.RIGHT)) {
                if (itemContains(currentItem, "bundle") && Bliss.isGem(cursor)) {
                    event.setCancelled(true);
                }
                if (itemContains(cursor, "bundle") && Bliss.isGem(currentItem)) {
                    event.setCancelled(true);
                }
            }

            // --- gem pickup into a full inventory (can't hold a water bucket) ---
            if (Bliss.isGem(currentItem)) {
                // Skript: `if any: cursor is not air; cursor is air; then:` — always true
                if (!Bliss.canHold(player, new ItemStack(Material.WATER_BUCKET))) {
                    event.setCancelled(true);
                }
            }

            // --- dragon egg protection ({dragon::egggui} is false) ---
            if (isDragonEggGuiOpen()) {
                if (clickedTop) {
                    if (actionIs(click, ClickType.LEFT, ClickType.RIGHT)
                            && cursor != null && cursor.getType() == Material.DRAGON_EGG) {
                        event.setCancelled(true);
                    }
                    if (click == ClickType.SWAP_OFFHAND
                            && player.getInventory().getItemInOffHand().getType()
                            == Material.DRAGON_EGG) {
                        event.setCancelled(true);
                    }
                    if (hotbarItem != null && hotbarItem.getType() == Material.DRAGON_EGG) {
                        event.setCancelled(true);
                    }
                }
                if (clickedOwn
                        && actionIs(click, ClickType.SHIFT_LEFT, ClickType.SHIFT_RIGHT)
                        && currentItem != null && currentItem.getType() == Material.DRAGON_EGG) {
                    event.setCancelled(true);
                }
                if (actionIs(click, ClickType.LEFT, ClickType.RIGHT)) {
                    boolean cursorSpecial = itemContains(cursor, "bundle")
                            || itemContains(cursor, "dragon egg");
                    boolean clickedSpecial = itemContains(currentItem, "bundle")
                            || itemContains(currentItem, "dragon egg");
                    if (cursorSpecial && clickedSpecial) {
                        event.setCancelled(true);
                    }
                }
            }

            // --- mace protection ({-mace::gui} is false) ---
            if (isMaceGuiOpen()) {
                boolean allowedMaceStation = top.getType() == InventoryType.GRINDSTONE
                        || top.getType() == InventoryType.ENCHANTING;
                if (clickedTop && !allowedMaceStation) {
                    if (actionIs(click, ClickType.LEFT, ClickType.RIGHT)
                            && cursor != null && cursor.getType() == Material.MACE) {
                        event.setCancelled(true);
                    }
                    if (click == ClickType.SWAP_OFFHAND
                            && player.getInventory().getItemInOffHand().getType()
                            == Material.MACE) {
                        event.setCancelled(true);
                    }
                    if (hotbarItem != null && hotbarItem.getType() == Material.MACE) {
                        event.setCancelled(true);
                    }
                }
                if (clickedOwn && !allowedMaceStation
                        && actionIs(click, ClickType.SHIFT_LEFT, ClickType.SHIFT_RIGHT)
                        && currentItem != null && currentItem.getType() == Material.MACE) {
                    event.setCancelled(true);
                }
                if (actionIs(click, ClickType.LEFT, ClickType.RIGHT)) {
                    boolean cursorSpecial = itemContains(cursor, "bundle")
                            || itemContains(cursor, "mace");
                    boolean clickedSpecial = itemContains(currentItem, "bundle")
                            || itemContains(currentItem, "mace");
                    if (cursorSpecial && clickedSpecial) {
                        event.setCancelled(true);
                    }
                }
            }

            // --- Core Bliss: no bundle/gem/mythical swapped against each other ---
            if (actionIs(click, ClickType.LEFT, ClickType.RIGHT)) {
                boolean cursorSpecial = itemContains(cursor, "bundle")
                        || Bliss.isGem(cursor) || Bliss.isMythical(cursor);
                boolean clickedSpecial = itemContains(currentItem, "bundle")
                        || Bliss.isGem(currentItem) || Bliss.isMythical(currentItem);
                if (cursorSpecial && clickedSpecial) {
                    event.setCancelled(true);
                }
            }

            // --- Prog1: obsidian protection ---
            if (isProg1() && com.blissmp.managers.ProgressionConfig.rules()
                    .prog1BlockObsidianInventoryMove()) {
                if (actionIs(click, ClickType.LEFT, ClickType.RIGHT)) {
                    boolean cursorSpecial = itemContains(cursor, "bundle")
                            || itemContains(cursor, "obsidian");
                    boolean clickedSpecial = itemContains(currentItem, "bundle")
                            || itemContains(currentItem, "obsidian");
                    if (cursorSpecial && clickedSpecial) {
                        event.setCancelled(true);
                    }
                }
                if (clickedTop) {
                    if (actionIs(click, ClickType.LEFT, ClickType.RIGHT)
                            && cursor != null && cursor.getType() == Material.OBSIDIAN) {
                        event.setCancelled(true);
                    }
                    if (click == ClickType.SWAP_OFFHAND
                            && player.getInventory().getItemInOffHand().getType()
                            == Material.OBSIDIAN) {
                        event.setCancelled(true);
                    }
                    if (click == ClickType.NUMBER_KEY && event.getHotbarButton() >= 0) {
                        ItemStack hb = player.getInventory().getItem(event.getHotbarButton());
                        if (hb != null && hb.getType() == Material.OBSIDIAN) {
                            event.setCancelled(true);
                        }
                    }
                }
                if (clickedOwn
                        && actionIs(click, ClickType.SHIFT_LEFT, ClickType.SHIFT_RIGHT)
                        && currentItem != null && currentItem.getType() == Material.OBSIDIAN) {
                    event.setCancelled(true);
                }
            }
        }

        // --------------------------------------------------------------
        // pickup guards (arrows when full / pickup while cursor holds a gem)
        // --------------------------------------------------------------
        @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
        public void onPickup(EntityPickupItemEvent event) {
            if (!(event.getEntity() instanceof Player player)) {
                return;
            }
            ItemStack stack = event.getItem().getItemStack();

            // on pickup arrow: cancel when every inventory slot 1..35 is occupied
            if (stack.getType() == Material.ARROW) {
                boolean filled = true;
                // Skript: `loop 35 times` → loop-number 1..35, `slot (loop-number)`
                for (int slot = 1; slot <= 35; slot++) {
                    ItemStack item = player.getInventory().getItem(slot);
                    if (item == null || item.getType().isAir()) {
                        filled = false;
                        break;
                    }
                }
                if (filled) {
                    event.setCancelled(true);
                }
            }

            // on pickup: IsGem(cursor slot) → cancel
            ItemStack cursor = player.getOpenInventory().getCursor();
            if (Bliss.isGem(cursor)) {
                event.setCancelled(true);
            }
        }

        // --------------------------------------------------------------
        // on drop: gems cannot be dropped
        // --------------------------------------------------------------
        @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
        public void onDrop(PlayerDropItemEvent event) {
            if (Bliss.isGem(event.getItemDrop().getItemStack())) {
                event.setCancelled(true);
            }
        }

        // --------------------------------------------------------------
        // on inventory drag: prevent dragging gems/dragon egg/mace into containers
        // --------------------------------------------------------------
        @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
        public void onDrag(InventoryDragEvent event) {
            ItemStack dragged = event.getOldCursor();
            if (dragged == null || dragged.getType().isAir()) {
                return;
            }
            Inventory top = event.getView().getTopInventory();
            boolean prog1Obsidian = isProg1()
                    && com.blissmp.managers.ProgressionConfig.rules()
                            .prog1BlockObsidianInventoryMove()
                    && dragged.getType() == Material.OBSIDIAN
                    && top.getType() != InventoryType.CRAFTING
                    && top.getType() != InventoryType.PLAYER;
            boolean protectedItem = Bliss.isGem(dragged)
                    || prog1Obsidian
                    || (isDragonEggGuiOpen() && dragged.getType() == Material.DRAGON_EGG)
                    || (isMaceGuiOpen() && dragged.getType() == Material.MACE
                            && top.getType() != InventoryType.GRINDSTONE
                            && top.getType() != InventoryType.ENCHANTING);
            if (!protectedItem) {
                return;
            }
            int topSize = top.getSize();
            for (int rawSlot : event.getRawSlots()) {
                if (rawSlot < topSize) {
                    event.setCancelled(true);
                    return;
                }
            }
        }

        // --------------------------------------------------------------
        // on join: initial sweep + 15-second repeat while online
        // --------------------------------------------------------------
        @EventHandler(priority = EventPriority.NORMAL)
        public void onJoin(PlayerJoinEvent event) {
            startGemLoop(event.getPlayer());
        }

        @EventHandler(priority = EventPriority.NORMAL)
        public void onQuit(PlayerQuitEvent event) {
            BukkitTask task = gemLoops.remove(event.getPlayer().getUniqueId());
            if (task != null) {
                task.cancel();
            }
        }
    }
}
