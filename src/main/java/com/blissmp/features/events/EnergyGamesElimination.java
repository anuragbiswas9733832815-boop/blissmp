package com.blissmp.features.events;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

/** Elimination policy and literal-text player-kill message. */
final class EnergyGamesElimination {
    private EnergyGamesElimination() { }

    static boolean shouldEliminate(boolean running, boolean participant) {
        return running && participant;
    }

    static Component deathMessage(String victim, String attacker, String weapon) {
        return Component.text(victim + " was slain by " + attacker + " using [" + weapon + "]", NamedTextColor.WHITE);
    }
}
