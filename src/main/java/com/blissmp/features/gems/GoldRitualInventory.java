package com.blissmp.features.gems;

import com.blissmp.utils.Bliss;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** Synchronous, main-thread inventory transaction. It is not a crash-durable journal. */
final class GoldRitualInventory {
    private static final List<String> GEMS = List.of("strength", "fire", "speed", "wealth", "flux", "astra", "life", "puff");
    private GoldRitualInventory() { }
    static GoldRitualPlan.Result inspect(Player player) { return inspect(player, false); }
    static GoldRitualPlan.Result inspect(Player player, boolean dropped) {
        return plan(snapshot(player), player.getInventory().getHeldItemSlot(), dropped);
    }
    static ItemStack gemSnapshot(Player player, boolean dropped) {
        ItemStack[] items = snapshot(player);
        GoldRitualPlan.Result result = plan(items, player.getInventory().getHeldItemSlot(), dropped);
        if (result.plan() == null) return null;
        ItemStack gem = items[result.plan().gem()].clone();
        gem.setAmount(1);
        return gem;
    }
    static GoldRitualPlan.Result complete(Player player, boolean dropped) {
        ItemStack[] items = snapshot(player);
        GoldRitualPlan.Result result = plan(items, player.getInventory().getHeldItemSlot(), dropped);
        if (result.plan() == null) return result;
        GoldRitualPlan.Plan p = result.plan();
        ItemStack reward;
        if (p.gold() >= 0) {
            ItemStack existing = items[p.gold()];
            List<String> harvested = new ArrayList<>();
            String field = Bliss.goldGemField(existing, "harvested");
            if (field != null && !field.isBlank()) for (String name : field.split(",")) {
                String normalized = name.trim().toLowerCase(Locale.ROOT);
                if (!normalized.isEmpty() && !harvested.contains(normalized)) harvested.add(normalized);
            }
            if (!harvested.contains(p.gemType())) harvested.add(p.gemType());
            String selected = Bliss.goldGemField(existing, "selected");
            if (selected == null || selected.isBlank()) selected = p.gemType();
            reward = GoldSelection.withHarvests(existing, harvested, selected);
        } else reward = GoldGemFeature.buildGoldGem(List.of(p.gemType()), p.gemType());
        take(items, p.core());
        for (int index : p.fragments()) take(items, index);
        take(items, p.gem());
        items[p.output()] = reward;
        int storageSize = items.length - 1;
        ItemStack oldOffhand = player.getInventory().getItemInOffHand();
        player.getInventory().setStorageContents(Arrays.copyOf(items, storageSize));
        if (!sameSlot(oldOffhand, items[storageSize]))
            player.getInventory().setItemInOffHand(items[storageSize]);
        if (!matches(items, snapshot(player))) throw new IllegalStateException("Inventory result could not be confirmed");
        return result;
    }
    static boolean matches(ItemStack[] expected, ItemStack[] actual) {
        return matchesSlots(expected, actual, GoldRitualInventory::empty);
    }
    static <T> boolean matchesSlots(T[] expected, T[] actual, java.util.function.Predicate<T> empty) {
        if (expected == null || actual == null || expected.length != actual.length) return false;
        for (int i = 0; i < expected.length; i++) {
            if (!(empty.test(expected[i]) && empty.test(actual[i]))
                    && !java.util.Objects.equals(expected[i], actual[i])) return false;
        }
        return true;
    }
    private static boolean sameSlot(ItemStack first, ItemStack second) {
        return empty(first) && empty(second) || java.util.Objects.equals(first, second);
    }
    private static boolean empty(ItemStack item) {
        // Bukkit inventories may represent an empty slot as null or an AIR stack.
        return item == null || item.getType().isAir();
    }
    private static void take(ItemStack[] items, int index) {
        ItemStack item = items[index];
        if (item.getAmount() == 1) items[index] = null;
        else { item = item.clone(); item.setAmount(item.getAmount() - 1); items[index] = item; }
    }
    private static ItemStack[] snapshot(Player player) {
        ItemStack[] storage = player.getInventory().getStorageContents();
        ItemStack[] result = Arrays.copyOf(storage, storage.length + 1);
        result[storage.length] = player.getInventory().getItemInOffHand();
        return result;
    }
    private static GoldRitualPlan.Result plan(ItemStack[] items, int held, boolean dropped) {
        List<GoldRitualPlan.Slot> slots = new ArrayList<>();
        for (ItemStack item : items) slots.add(classify(item));
        return GoldRitualPlan.create(slots, held, dropped);
    }
    private static GoldRitualPlan.Slot classify(ItemStack item) {
        if (item == null || item.getType().isAir() || item.getAmount() < 1)
            return new GoldRitualPlan.Slot(GoldRitualPlan.Kind.EMPTY, 0, -1, null);
        var kind = GoldRitualPlan.Kind.OTHER;
        int fragment = -1;
        String gem = null;
        if (Bliss.isAwakenedGoldGem(item)) kind = GoldRitualPlan.Kind.AWAKENED_GOLD;
        else if (Bliss.isGoldGem(item)) kind = GoldRitualPlan.Kind.GOLD;
        else if (GoldRitualItems.isCore(item)) kind = GoldRitualPlan.Kind.CORE;
        else if ((fragment = GoldRitualItems.fragmentId(item)) >= 1 && fragment <= 7) kind = GoldRitualPlan.Kind.FRAGMENT;
        else if (Bliss.isStandardEnergyGem(item)) {
            String type = Bliss.getGem(item);
            if (type != null && GEMS.contains(type.toLowerCase(Locale.ROOT))) {
                kind = GoldRitualPlan.Kind.STANDARD_GEM;
                gem = type.toLowerCase(Locale.ROOT);
            }
        }
        return new GoldRitualPlan.Slot(kind, item.getAmount(), fragment, gem);
    }
}
