package com.blissmp.features;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;

/**
 * Events from {@code Main system/functions.sk}: memory-variable notices,
 * cooldown bootstrap, mythical block placement guard, and the unremovable-item
 * protections (click / drag / drop).
 */
public final class FunctionsFeature implements Feature {

    private BlissMP plugin;
    private Listener listener;

    @Override
    public String name() {
        return "functions.sk";
    }

    @Override
    public void enable(BlissMP plugin) {
        this.plugin = plugin;
        listener = new FunctionsListener();
        plugin.getServer().getPluginManager().registerEvents(listener, plugin);
        onServerReady();
    }

    @Override
    public void disable() {
        if (listener != null) {
            HandlerList.unregisterAll(listener);
            listener = null;
        }
    }

    // ------------------------------------------------------------------
    // on skript start (three blocks in the original file)
    // ------------------------------------------------------------------

    private void onServerReady() {
        // Blocks 1 + 2 (identical copies in the original): remind about memory
        // variables on every restart, then set the flag.
        for (int i = 0; i < 2; i++) {
            if (Vars.isTempSet("Memory_variable")) {
                sendConsole("&ePlease enable memory variables for much better performance and near 0 lag, they are easy to enable.");
                sendConsole("&ePlease read https://sovdee.gitbook.io/skript-tutorials/core-concepts/variables/memory-variables-metadata-and-alternatives");
                sendConsole("&eIf you still don't know how to, DM hyperdondonreal on discord and ask for help.");
            }
            Vars.setTemp("Memory_variable", true);
        }
        // Block 3: ensure cooldowns for everyone already online.
        for (Player player : org.bukkit.Bukkit.getOnlinePlayers()) {
            Bliss.ensureBlissCooldowns(player);
        }
    }

    private void sendConsole(String message) {
        org.bukkit.Bukkit.getConsoleSender().sendMessage(Text.parse(message));
    }

    /**
     * Returns {@code true} when {@code placedItem} is a mythical item that
     * must not be placed as a block. Uses the placed {@link ItemStack} directly
     * rather than {@code new ItemStack(block.getType())}, which both dropped
     * item metadata and threw {@link IllegalArgumentException} on Paper 1.21.11
     * for non-item block materials such as {@code PLAYER_WALL_HEAD} or
     * {@code WALL_TORCH}.
     */
    public static boolean shouldCancelMythicalPlace(ItemStack placedItem) {
        return placedItem != null && !placedItem.getType().isAir()
                && Bliss.isMythical(placedItem);
    }

    private final class FunctionsListener implements Listener {

        // --------------------------------------------------------------
        // on join → ensureBlissCooldowns(player)
        // --------------------------------------------------------------

        @EventHandler(priority = EventPriority.NORMAL)
        public void onJoin(PlayerJoinEvent event) {
            Bliss.ensureBlissCooldowns(event.getPlayer());
        }

        // --------------------------------------------------------------
        // on block place → cancel when the placed item is mythical
        // --------------------------------------------------------------

        @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
        public void onBlockPlace(BlockPlaceEvent event) {
            if (shouldCancelMythicalPlace(event.getItemInHand())) {
                event.setCancelled(true);
            }
        }

        // --------------------------------------------------------------
        // on inventory click (unremovable cursor protection)
        // --------------------------------------------------------------

        @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
        public void onCursorClick(InventoryClickEvent event) {
            if (!(event.getWhoClicked() instanceof Player player)) {
                return;
            }
            org.bukkit.inventory.Inventory top = event.getView().getTopInventory();
            org.bukkit.inventory.Inventory clicked = event.getClickedInventory();
            if (clicked == null) {
                return;
            }
            boolean clickedTop = clicked.equals(top);
            boolean clickedBottom = clicked.equals(event.getView().getBottomInventory());
            boolean containerOpen = top.getType() != org.bukkit.event.inventory.InventoryType.CRAFTING
                    && top.getType() != org.bukkit.event.inventory.InventoryType.PLAYER;
            ClickType click = event.getClick();
            if (clickedTop) {
                ItemStack cursor = event.getCursor();
                if (cursor != null && !cursor.getType().isAir()
                        && Bliss.isUnremovable(cursor)) {
                    event.setCancelled(true);
                    return;
                }
                if (click == ClickType.SWAP_OFFHAND
                        && Bliss.isUnremovable(player.getInventory().getItemInOffHand())) {
                    event.setCancelled(true);
                    return;
                }
                if (click == ClickType.NUMBER_KEY && event.getHotbarButton() >= 0) {
                    ItemStack hb = player.getInventory().getItem(event.getHotbarButton());
                    if (hb != null && !hb.getType().isAir() && Bliss.isUnremovable(hb)) {
                        event.setCancelled(true);
                        return;
                    }
                }
            }
            if (clickedBottom && containerOpen
                    && (click == ClickType.SHIFT_LEFT || click == ClickType.SHIFT_RIGHT)) {
                ItemStack current = event.getCurrentItem();
                if (current != null && !current.getType().isAir()
                        && Bliss.isUnremovable(current)) {
                    event.setCancelled(true);
                }
            }
        }

        // --------------------------------------------------------------
        // on inventory click (unremovable item + full inventory + water bucket)
        // --------------------------------------------------------------

        @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
        public void onOwnInventoryClick(InventoryClickEvent event) {
            if (!(event.getWhoClicked() instanceof Player player)) {
                return;
            }
            ItemStack current = event.getCurrentItem();
            if (current == null || current.getType() == Material.AIR
                    || !Bliss.isUnremovable(current)) {
                return;
            }
            org.bukkit.inventory.Inventory clicked = event.getClickedInventory();
            if (clicked == null || !clicked.equals(player.getInventory())) {
                return;
            }
            if (Bliss.canHold(player, new ItemStack(Material.WATER_BUCKET))) {
                return;
            }
            event.setCancelled(true);
        }

        // --------------------------------------------------------------
        // on inventory drag → unremovable old cursor dragged into the open GUI
        // --------------------------------------------------------------

        @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
        public void onDrag(InventoryDragEvent event) {
            if (!(event.getWhoClicked() instanceof Player player)) {
                return;
            }
            ItemStack oldCursor = event.getOldCursor();
            if (oldCursor == null || oldCursor.getType() == Material.AIR
                    || !Bliss.isUnremovable(oldCursor)) {
                return;
            }
            var view = event.getView();
            for (int rawSlot : event.getRawSlots()) {
                if (view.getInventory(rawSlot)
                        == player.getOpenInventory().getTopInventory()) {
                    event.setCancelled(true);
                    return;
                }
            }
        }

        // --------------------------------------------------------------
        // on drop → cancel unremovable items
        // --------------------------------------------------------------

        @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
        public void onDrop(PlayerDropItemEvent event) {
            ItemStack item = event.getItemDrop().getItemStack();
            if (Bliss.isUnremovable(item)) {
                event.setCancelled(true);
            }
        }
    }
}
