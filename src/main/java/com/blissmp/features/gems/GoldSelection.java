package com.blissmp.features.gems;

import com.blissmp.utils.Text;
import com.blissmp.utils.Bliss;
import net.kyori.adventure.text.Component;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

/** Update only the selected lore field, preserving all other item metadata. */
final class GoldSelection {
    private GoldSelection() { }

    static List<Component> lore(List<Component> existing, String selected) {
        List<Component> result = existing == null ? new ArrayList<>() : new ArrayList<>(existing);
        boolean found = false;
        for (int i = 0; i < result.size(); i++) {
            if (Text.plain(result.get(i)).startsWith("selected:")) {
                result.set(i, Text.mm("&8selected:" + selected));
                found = true;
            }
        }
        if (!found) result.add(Text.mm("&8selected:" + selected));
        return result;
    }

    static boolean harvestDestination(boolean gold, boolean awakened, int amount) {
        return gold && !awakened && amount == 1;
    }

    static List<Component> harvestLore(List<Component> existing, List<String> harvested, String selected) {
        List<Component> result = existing == null ? new ArrayList<>() : new ArrayList<>(existing);
        String value = String.join(",", harvested);
        boolean found = false;
        for (int i = 0; i < result.size(); i++) {
            if (Text.plain(result.get(i)).startsWith("harvested:")) {
                result.set(i, Text.mm("&8harvested:" + value));
                found = true;
            }
        }
        if (!found) result.add(Text.mm("&8harvested:" + value));
        return lore(result, selected);
    }

    static ItemStack withHarvests(ItemStack existing, List<String> harvested, String selected) {
        ItemStack copy = existing.clone();
        ItemMeta meta = copy.getItemMeta();
        meta.lore(harvestLore(meta.lore(), harvested, selected));
        Bliss.setCustomModelData(meta, 4000 + GoldGemFeature.goldGemIndex(harvested));
        copy.setItemMeta(meta);
        return copy;
    }

    static List<Component> awakenedHarvestLore(List<Component> existing, List<String> harvested) {
        List<Component> result = existing == null ? new ArrayList<>() : new ArrayList<>(existing);
        boolean found = false;
        for (int i = 0; i < result.size(); i++) {
            String plain = Text.plain(result.get(i));
            if (plain.startsWith("agh:")) {
                result.set(i, Text.mm("&8agh:" + String.join(",", harvested)));
                found = true;
            } else if (plain.startsWith("ʜᴀʀᴠᴇꜱᴛᴇᴅ:")) {
                String names = harvested.isEmpty() ? "&7ɴᴏɴᴇ" : harvested.stream()
                        .map(GoldGemFeature::goldGemDisplayName).collect(java.util.stream.Collectors.joining("&7, "));
                result.set(i, Text.mm("<##F6A849>ʜᴀʀᴠᴇꜱᴛᴇᴅ: " + names));
            }
        }
        if (!found) result.add(Text.mm("&8agh:" + String.join(",", harvested)));
        return result;
    }

    static ItemStack withAwakenedHarvests(ItemStack existing, List<String> harvested) {
        ItemStack copy = existing.clone();
        ItemMeta meta = copy.getItemMeta();
        meta.lore(awakenedHarvestLore(meta.lore(), harvested));
        copy.setItemMeta(meta);
        return copy;
    }

    static ItemStack withSelected(ItemStack existing, String selected) {
        ItemStack copy = existing.clone();
        ItemMeta meta = copy.getItemMeta();
        meta.lore(lore(meta.lore(), selected));
        copy.setItemMeta(meta);
        return copy;
    }
}
