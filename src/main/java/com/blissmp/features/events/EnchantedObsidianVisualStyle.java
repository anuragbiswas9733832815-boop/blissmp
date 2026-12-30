package com.blissmp.features.events;

/** Compatibility selection for newly placed enchanted obsidian markers. */
final class EnchantedObsidianVisualStyle {
    private EnchantedObsidianVisualStyle() {}
    static boolean useItemDisplay(String style) {
        return style != null && style.trim().equalsIgnoreCase("item-display");
    }
}
