package com.blissmp.features.gems;

import com.blissmp.utils.Text;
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

    static ItemStack withSelected(ItemStack existing, String selected) {
        ItemStack copy = existing.clone();
        ItemMeta meta = copy.getItemMeta();
        meta.lore(lore(meta.lore(), selected));
        copy.setItemMeta(meta);
        return copy;
    }
}
