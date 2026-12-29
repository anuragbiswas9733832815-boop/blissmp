package com.blissmp.hooks;

import org.bukkit.entity.Player;

import java.util.function.Consumer;
import java.util.function.Function;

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

    private static Function<Player, String> awakenedGold = player -> null;

    private ActionBars() {
    }

    /** Registers the real refresh pipeline (called by ActionBarsFeature). */
    public static void registerRefresh(Consumer<Player> impl) {
        refresh = impl;
    }

    /** Registers the Awakened Gold HUD provider; null clears it. */
    public static void registerAwakenedGold(Function<Player, String> provider) {
        awakenedGold = provider == null ? player -> null : provider;
    }

    public static String awakenedGoldText(Player player) {
        return awakenedGold.apply(player);
    }

    /** Skript: {@code actionbarRefreshPlayer(p)} — offline players are skipped. */
    public static void refreshPlayer(Player player) {
        if (player == null || !player.isOnline()) {
            return;
        }
        refresh.accept(player);
    }
}
