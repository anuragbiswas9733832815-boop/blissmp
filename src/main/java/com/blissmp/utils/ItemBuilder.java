package com.blissmp.utils;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * Fluent item builder that reproduces the Skript item-creation expressions used
 * throughout the original scripts: {@code a diamond named "&aX" with lore "a", "b"}.
 */
public final class ItemBuilder {

    private final ItemStack item;
    private final ItemMeta meta;

    public ItemBuilder(Material material) {
        this.item = new ItemStack(material);
        this.meta = item.getItemMeta();
    }

    public ItemBuilder(ItemStack base) {
        this.item = base.clone();
        this.meta = item.getItemMeta();
    }

    public static ItemBuilder of(Material material) {
        return new ItemBuilder(material);
    }

    public static ItemBuilder of(ItemStack base) {
        return new ItemBuilder(base);
    }

    public static ItemStack simple(Material material, String name, String... lore) {
        return of(material).name(name).lore(lore).build();
    }

    public ItemBuilder amount(int amount) {
        item.setAmount(Math.max(1, amount));
        return this;
    }

    /** Sets the display name (legacy {@code &} codes supported). */
    public ItemBuilder name(String name) {
        if (meta != null) {
            meta.displayName(Text.parse(name));
        }
        return this;
    }

    public ItemBuilder name(Component name) {
        if (meta != null) {
            meta.displayName(name == null ? null
                    : name.decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE));
        }
        return this;
    }

    /** Appends lore lines (legacy {@code &} codes supported). */
    public ItemBuilder lore(String... lines) {
        if (meta != null && lines != null && lines.length > 0) {
            List<Component> lore = meta.lore() != null
                    ? new ArrayList<>(meta.lore()) : new ArrayList<>();
            for (String line : lines) {
                if (line != null) {
                    lore.add(Text.parse(line));
                }
            }
            meta.lore(lore);
        }
        return this;
    }

    public ItemBuilder lore(List<?> lines) {
        if (meta != null && lines != null) {
            List<Component> lore = meta.lore() != null
                    ? new ArrayList<>(meta.lore()) : new ArrayList<>();
            for (Object line : lines) {
                if (line != null) {
                    lore.add(Text.parse(String.valueOf(line)));
                }
            }
            meta.lore(lore);
        }
        return this;
    }

    /** Replaces the whole lore. */
    public ItemBuilder clearLore() {
        if (meta != null) {
            meta.lore(List.of());
        }
        return this;
    }

    public ItemBuilder customModelData(Integer cmd) {
        if (meta != null && cmd != null) {
            // Modern (1.21.5+) API: legacy integer CMD == single entry in floats.
            var component = meta.getCustomModelDataComponent();
            component.setFloats(java.util.List.of(cmd.floatValue()));
            meta.setCustomModelDataComponent(component);
        }
        return this;
    }

    /** Sets custom-model-data string entries (e.g. {@code "qfire"}). */
    public ItemBuilder customModelDataString(String value) {
        if (meta != null && value != null) {
            var component = meta.getCustomModelDataComponent();
            component.setStrings(java.util.List.of(value));
            meta.setCustomModelDataComponent(component);
        }
        return this;
    }

    /** Applies every {@link ItemFlag} (equivalent of {@code HideFlags:-1}). */
    public ItemBuilder hideAllFlags() {
        if (meta != null) {
            meta.addItemFlags(ItemFlag.values());
        }
        return this;
    }

    public ItemBuilder glow(boolean glow) {
        if (meta != null && glow) {
            meta.addEnchant(Enchantment.LUCK_OF_THE_SEA, 1, true);
            meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        }
        return this;
    }

    public ItemBuilder enchant(Enchantment ench, int level) {
        if (meta != null) {
            meta.addEnchant(ench, level, true);
        }
        return this;
    }

    public ItemBuilder unbreakable(boolean value) {
        if (meta != null) {
            meta.setUnbreakable(value);
        }
        return this;
    }

    public ItemBuilder flags(ItemFlag... flags) {
        if (meta != null) {
            meta.addItemFlags(flags);
        }
        return this;
    }

    /** Stores a string in the item's persistent data container. */
    public ItemBuilder pdc(String key, String value) {
        if (meta != null) {
            PersistentDataContainer pdc = meta.getPersistentDataContainer();
            pdc.set(new NamespacedKey("blissmp", key), PersistentDataType.STRING, value);
        }
        return this;
    }

    public ItemBuilder pdc(String key, Integer value) {
        if (meta != null) {
            PersistentDataContainer pdc = meta.getPersistentDataContainer();
            pdc.set(new NamespacedKey("blissmp", key), PersistentDataType.INTEGER, value);
        }
        return this;
    }

    public String pdcString(String key) {
        if (meta == null) {
            return null;
        }
        NamespacedKey namespacedKey = new NamespacedKey("blissmp", key);
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        if (!pdc.has(namespacedKey, PersistentDataType.STRING)) {
            return null;
        }
        return pdc.get(namespacedKey, PersistentDataType.STRING);
    }

    public ItemBuilder meta(ItemMeta meta) {
        if (this.meta != null && meta != null) {
            item.setItemMeta(meta);
        }
        return this;
    }

    /** Applies a raw consumer to the current meta. */
    public ItemBuilder edit(java.util.function.Consumer<ItemMeta> editor) {
        if (meta != null) {
            editor.accept(meta);
        }
        return this;
    }

    public ItemStack build() {
        if (meta != null) {
            item.setItemMeta(meta);
        }
        return item;
    }

    /** Applies enchantments from a map (used by recipe/loot conversions). */
    public ItemBuilder enchantments(Map<Enchantment, Integer> enchants) {
        if (meta != null && enchants != null) {
            enchants.forEach((ench, level) -> meta.addEnchant(ench, level, true));
        }
        return this;
    }

    /** Convenience for the common "n named X with lore a and b" pattern. */
    public static ItemStack named(Material material, String name, String... lore) {
        return of(material).name(name).lore(lore).build();
    }

    /** Builds an item from material + name + lore list (Skript "item" expression). */
    public static ItemStack of(Material material, String name, List<String> lore) {
        ItemBuilder b = new ItemBuilder(material);
        if (name != null && !name.isEmpty()) {
            b.name(name);
        }
        if (lore != null && !lore.isEmpty()) {
            b.lore(lore.toArray(new String[0]));
        }
        return b.build();
    }

    /** Clones a list of items (Skript copied item lists on loop). */
    public static List<ItemStack> cloneAll(ItemStack... items) {
        List<ItemStack> out = new ArrayList<>();
        for (ItemStack item : items) {
            out.add(item.clone());
        }
        return out;
    }

    public static List<ItemStack> cloneAll(List<ItemStack> items) {
        List<ItemStack> out = new ArrayList<>();
        for (ItemStack item : items) {
            out.add(item.clone());
        }
        return out;
    }

    /** True if the two items are considered equal by Skript's {@code is} operator. */
    public static boolean equals(ItemStack a, ItemStack b) {
        if (a == null || b == null) {
            return a == b;
        }
        return a.isSimilar(b);
    }

    /** True if the stack is one of the given materials. */
    public static boolean typeIs(ItemStack stack, Material... materials) {
        if (stack == null) {
            return false;
        }
        return Arrays.stream(materials).anyMatch(m -> stack.getType() == m);
    }
}
