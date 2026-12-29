package com.blissmp.features.events;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;

/** Rule text and names are always literal, never parsed as MiniMessage. */
final class EnergyGamesRuleCards {
    private EnergyGamesRuleCards() { }

    static boolean validId(String id) {
        if (id == null || id.isEmpty() || id.length() > 10) return false;
        for (int i = 0; i < id.length(); i++) if (id.charAt(i) < '0' || id.charAt(i) > '9') return false;
        return true;
    }

    static Component description(String id, String owner, String rule) {
        return Component.text("✎ ", NamedTextColor.GOLD)
                .append(Component.text(owner, NamedTextColor.YELLOW))
                .append(Component.text(" wants a new rule (#" + id + "): ", NamedTextColor.GRAY))
                .append(Component.text(rule, NamedTextColor.WHITE));
    }

    static Component controls(String id) {
        if (!validId(id)) throw new IllegalArgumentException("Invalid rule request id");
        return Component.text("   ")
                .append(button("[✔ Accept]", NamedTextColor.GREEN, "/energygames rule accept " + id, "Click to accept"))
                .append(Component.text("  "))
                .append(button("[✖ Deny]", NamedTextColor.RED, "/energygames rule deny " + id, "Click to deny"));
    }

    private static Component button(String text, NamedTextColor color, String command, String hover) {
        return Component.text(text, color).clickEvent(ClickEvent.runCommand(command))
                .hoverEvent(HoverEvent.showText(Component.text(hover, color)));
    }
}
