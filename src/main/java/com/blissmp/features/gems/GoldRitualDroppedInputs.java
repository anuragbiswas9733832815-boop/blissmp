package com.blissmp.features.gems;

import org.bukkit.World;
import org.bukkit.entity.Item;
import org.bukkit.inventory.ItemStack;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Main-thread references to seven distinct ground stacks; stacks are not reserved by mutating them. */
final class GoldRitualDroppedInputs {
    private record Entry(Item entity, ItemStack original, int id) { }
    private final List<Entry> entries = new ArrayList<>();
    private final World world;
    GoldRitualDroppedInputs(World world, List<Item> items) {
        this.world = world;
        for (Item item : items) entries.add(new Entry(item, item.getItemStack().clone(), GoldRitualItems.fragmentId(item.getItemStack())));
    }
    List<UUID> ids() { return entries.stream().map(entry -> entry.entity().getUniqueId()).toList(); }
    boolean valid() {
        int mask = 0;
        for (Entry entry : entries) {
            Item item = entry.entity();
            if (!item.isValid() || item.isDead() || !item.getWorld().equals(world)
                    || item.getItemStack().getAmount() < 1 || !item.getItemStack().isSimilar(entry.original())
                    || entry.id() < 1 || entry.id() > 7) return false;
            mask |= 1 << (entry.id() - 1);
        }
        return entries.size() == 7 && mask == 127;
    }
    void consume() {
        if (!valid()) throw new IllegalStateException("Dropped fragments changed before consumption");
        for (Entry entry : entries) {
            Item item = entry.entity();
            if (!item.isValid() || item.isDead() || !world.equals(item.getWorld()))
                throw new IllegalStateException("Dropped fragment became unavailable");
            ItemStack stack = item.getItemStack();
            if (stack.getAmount() < 1 || !stack.isSimilar(entry.original()))
                throw new IllegalStateException("Dropped fragment changed during consumption");
            if (stack.getAmount() == 1) {
                item.remove();
                if (!removed(item.isValid(), item.isDead())) throw new IllegalStateException("Fragment removal unconfirmed");
            } else {
                ItemStack copy = stack.clone();
                copy.setAmount(stack.getAmount() - 1);
                item.setItemStack(copy);
                if (!item.isValid() || item.isDead() || !copy.equals(item.getItemStack()))
                    throw new IllegalStateException("Fragment decrement unconfirmed");
            }
        }
    }
    static boolean removed(boolean valid, boolean dead) { return !valid || dead; }
}
