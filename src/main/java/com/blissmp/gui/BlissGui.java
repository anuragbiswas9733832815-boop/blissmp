package com.blissmp.gui;

import com.blissmp.utils.Text;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.Map;

/**
 * Base class for every native replacement of a Skript-created inventory.
 *
 * <p>Implements {@link InventoryHolder} so the {@link GuiListener} can identify BlissMP
 * menus and cancel <b>all</b> item movement (clicks, shift-clicks, drags, number-key
 * presses, double clicks). Only the slot actions routed through
 * {@link #onClick(Player, int, ItemStack, org.bukkit.event.inventory.ClickType)}
 * change anything — players can never extract or rearrange menu items.</p>
 */
public abstract class BlissGui implements InventoryHolder {

    private final Component title;
    private final int size;
    private Inventory inventory;
    private final Map<Integer, ItemStack> template = new HashMap<>();
    private boolean populated;

    protected BlissGui(String title, int size) {
        this.title = title == null ? Component.empty() : Text.parse(title);
        this.size = normalizeSize(size);
    }

    protected BlissGui(Component title, int size) {
        this.title = title == null ? Component.empty() : title;
        this.size = normalizeSize(size);
    }

    private static int normalizeSize(int size) {
        if (size <= 0) {
            return 9;
        }
        int rounded = ((size + 8) / 9) * 9;
        return Math.min(54, Math.max(9, rounded));
    }

    /** Creates the inventory (idempotent). */
    public final Inventory create() {
        if (inventory == null) {
            inventory = Bukkit.createInventory(this, size, title);
        }
        return inventory;
    }

    /**
     * (Re)builds the menu contents for a viewer. Implementations should call
     * {@link #set(int, ItemStack)} for every slot.
     */
    public abstract void populate(Player viewer);

    /**
     * Called after the event was cancelled — only logical slot actions reach here.
     *
     * @param slot the raw slot index in this inventory
     * @param clicked the clicked item (template copy), may be null
     * @param type the click type
     * @return true if the click was handled (a refresh is triggered), false otherwise
     */
    public abstract boolean onClick(Player viewer, int slot, ItemStack clicked,
                                    org.bukkit.event.inventory.ClickType type);

    /** Puts an item into the live inventory and records it in the template. */
    protected final void set(int slot, ItemStack item) {
        create();
        if (slot < 0 || slot >= size) {
            return;
        }
        template.put(slot, item == null ? null : item.clone());
        inventory.setItem(slot, item == null ? null : item.clone());
    }

    protected final ItemStack get(int slot) {
        return inventory != null ? inventory.getItem(slot) : null;
    }

    protected final int size() {
        return size;
    }

    /** Clears every slot (template + inventory). */
    protected final void clearAll() {
        create();
        template.clear();
        inventory.clear();
    }

    /** Re-runs populate for the given viewer (GUI refresh behaviour). */
    public final void refresh(Player viewer) {
        clearAll();
        populate(viewer);
        populated = true;
    }

    /** Opens (or reopens) the menu for a player, populating it first. */
    public final void open(Player viewer) {
        create();
        if (!populated) {
            populate(viewer);
            populated = true;
        }
        viewer.openInventory(inventory);
    }

    /** Reopens with a fresh populate — used when data changed while the menu was open. */
    public final void reopen(Player viewer) {
        create();
        refresh(viewer);
        viewer.openInventory(inventory);
    }

    @Override
    public @NotNull Inventory getInventory() {
        return create();
    }

    public Component title() {
        return title;
    }

    /** Fills a rectangular background of glass panes (common Skript GUI pattern). */
    protected final void fillBackground(MaterialLike material) {
        for (int i = 0; i < size; i++) {
            if (inventory.getItem(i) == null) {
                set(i, material.toItemStack());
            }
        }
    }

    /** Small helper so fillBackground can accept Material or ItemStack suppliers. */
    public interface MaterialLike {
        ItemStack toItemStack();
    }
}
