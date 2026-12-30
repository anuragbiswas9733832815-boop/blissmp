package com.blissmp.features;

import org.bukkit.configuration.Configuration;

/** Master and per-mode controls for the updated ordinary trading paths. */
public final class TradingOptions {
    private TradingOptions() {}

    public static boolean swapRequiresTrader(Configuration config) {
        return config.getBoolean("trading.swap.require-trader", true);
    }

    public static boolean enabled(Configuration config, String mode) {
        return config.getBoolean("trading.enabled", true)
                && config.getBoolean("trading." + mode + ".enabled", true);
    }
}
