package com.blissmp.hooks;

import org.bukkit.entity.Player;

import java.util.function.Consumer;

/**
 * Action-bar refresh hook converted from {@code Main system/actionbars.sk}.
 *
 * <p>{@code functions.sk} calls {@code actionbarRefreshPlayer(p)} after every
 * cooldown/energy change. The real implementation is registered by
 * {@code ActionBarsFeature} when {@code actionbars.sk} is converted; until then
 * the hook is a safe no-op (matching a server where actionbars.sk is absent).</p>
 */
public final class ActionBars {

    private static Consumer<Player> refresh = player -> {
    };

    private ActionBars() {
    }

    /** Registers the real refresh pipeline (called by ActionBarsFeature). */
    public static void registerRefresh(Consumer<Player> impl) {
        refresh = impl;
    }

    /** Skript: {@code actionbarRefreshPlayer(p)} — offline players are skipped. */
    public static void refreshPlayer(Player player) {
        if (player == null || !player.isOnline()) {
            return;
        }
        refresh.accept(player);
    }
}
