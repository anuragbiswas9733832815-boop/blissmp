package com.blissmp.features.events;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

/** Read-only diagnostic output; item-supplied tags are always literal. */
final class EnergyGamesArmorDiagnostics {
    private EnergyGamesArmorDiagnostics() { }

    static Component leggingsTag(String tag) {
        String value = tag == null || tag.isEmpty() ? "none" : tag;
        if (value.length() > 64) value = value.substring(0, 64) + "…";
        return Component.text("Leggings tag: ", NamedTextColor.GRAY)
                .append(Component.text(value, NamedTextColor.YELLOW));
    }

    static Component weaving(boolean active, boolean infinite, int amplifier, int durationTicks) {
        if (!active) return Component.text("Weaving is not active.", NamedTextColor.RED);
        String duration = infinite ? "infinite" : Math.max(0, durationTicks) + " ticks remaining";
        return Component.text("Weaving active: amplifier " + amplifier + ", " + duration + ".", NamedTextColor.GREEN);
    }
}
