package com.blissmp.features;

import org.bukkit.configuration.MemoryConfiguration;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TradingOptionsTest {
    @Test void masterAndModeSwitchesBothApplyWithSafeDefaults() {
        var config = new MemoryConfiguration();
        assertTrue(TradingOptions.swapRequiresTrader(config));
        config.set("trading.swap.require-trader", false);
        assertFalse(TradingOptions.swapRequiresTrader(config));
        assertTrue(TradingOptions.enabled(config, "reroll"));
        assertTrue(TradingOptions.enabled(config, "ultimate"));
        assertTrue(TradingOptions.enabled(config, "swap"));
        config.set("trading.swap.enabled", false);
        assertFalse(TradingOptions.enabled(config, "swap"));
        assertTrue(TradingOptions.enabled(config, "ultimate"));
        config.set("trading.enabled", false);
        assertFalse(TradingOptions.enabled(config, "reroll"));
        assertFalse(TradingOptions.enabled(config, "ultimate"));
        assertFalse(TradingOptions.enabled(config, "swap"));
        config.set("trading.enabled", true);
        assertFalse(TradingOptions.enabled(config, "swap"));
    }
}
