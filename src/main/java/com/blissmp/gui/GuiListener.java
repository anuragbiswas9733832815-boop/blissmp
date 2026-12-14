package com.blissmp.gui;

import com.blissmp.BlissMP;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

/**
 * Central protection + dispatch for all BlissMP GUIs.
 *
 * <p>Cancels every inventory interaction inside BlissMP menus (click, shift-click,
 * number-key hotbar swap, double-click collect, drag) so custom menus cannot be
 * exploited to move or duplicate items, then routes genuine slot activations to
 * {@link BlissGui#onClick}.</p>
 */
public final class GuiListener implements Listener {

    private final BlissMP plugin;

    public GuiListener(BlissMP plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        BlissGui gui = guiOf(event.getInventory());
        if (gui == null) {
            // Top inventory might be a BlissGui while getInventory() returns the
            // player's own inventory as event.getInventory() on some actions.
            gui = guiOf(event.getView().getTopInventory());
        }
        if (gui == null) {
            return;
        }

        // Always cancel: no item may ever leave, enter or move inside the menu.
        event.setCancelled(true);

        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        Inventory top = event.getView().getTopInventory();
        if (event.getClickedInventory() == null
                || event.getClickedInventory().getType() == InventoryType.PLAYER) {
            // Clicks in the player's own inventory while a Bliss GUI is open are ignored
            // (matches Skript GUIs where only the menu inventory reacted).
            return;
        }
        if (event.getRawSlot() < 0 || event.getRawSlot() >= top.getSize()) {
            return;
        }

        ItemStack clicked = top.getItem(event.getRawSlot());
        final BlissGui target = gui;
        try {
            boolean handled = target.onClick(player, event.getRawSlot(),
                    clicked == null ? null : clicked.clone(), event.getClick());
            if (handled) {
                plugin.getServer().getScheduler().runTask(plugin, () -> {
                    if (player.getOpenInventory().getTopInventory().getHolder() == target) {
                        target.refresh(player);
                    }
                });
            }
        } catch (Exception ex) {
            plugin.getLogger().severe("GUI click handler failed in "
                    + target.getClass().getSimpleName() + ": " + ex.getMessage());
            ex.printStackTrace();
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrag(InventoryDragEvent event) {
        BlissGui gui = guiOf(event.getView().getTopInventory());
        if (gui == null) {
            return;
        }
        Inventory top = event.getView().getTopInventory();
        for (int raw : event.getRawSlots()) {
            if (raw >= 0 && raw < top.getSize()) {
                event.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler
    public void onOpen(InventoryOpenEvent event) {
        // no-op hook retained for future open-time effects / sounds
    }

    private static BlissGui guiOf(Inventory inventory) {
        if (inventory == null) {
            return null;
        }
        InventoryHolder holder = inventory.getHolder();
        return holder instanceof BlissGui gui ? gui : null;
    }
}
