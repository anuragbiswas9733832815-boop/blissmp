package com.blissmp.features.events;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;

/** Action-bar content is built from literal target names and remaining time. */
final class EnergyTrackerMessages {
    private EnergyTrackerMessages() { }

    static Component hunterStatus(String name, boolean sameWorld, String remaining) {
        return Component.text("Tracking ", NamedTextColor.RED, TextDecoration.BOLD)
                .append(Component.text(name, NamedTextColor.DARK_RED))
                .append(Component.text(sameWorld ? " - " : " (different world) - ", NamedTextColor.RED))
                .append(Component.text(remaining, NamedTextColor.RED));
    }
}
