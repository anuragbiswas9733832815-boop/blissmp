package com.blissmp.features.dev;

import org.bukkit.event.inventory.ClickType;

/** Only explicit, unblocked primary mouse clicks may activate a menu action. */
final class GemMenuRules {
    private GemMenuRules() { }

    static boolean activate(boolean alreadyCancelled, boolean topClicked, ClickType click) {
        return !alreadyCancelled && topClicked && (click == ClickType.LEFT || click == ClickType.RIGHT);
    }

    static boolean deferred(boolean online, boolean samePlayer, boolean allowed, boolean sameView) {
        return online && samePlayer && allowed && sameView;
    }
}
