package com.blissmp.managers;

import com.blissmp.BlissMP;
import com.blissmp.utils.Text;
import net.kyori.adventure.title.Title;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.time.Duration;

/**
 * Centralised message delivery: chat, action bars, titles — all formats supported
 * by the original scripts (MiniMessage and legacy {@code &} codes).
 */
public final class MessageManager {

    private final BlissMP plugin;

    public MessageManager(BlissMP plugin) {
        this.plugin = plugin;
    }

    public void send(CommandSender sender, String message) {
        Text.send(sender, message);
    }

    public void send(Player player, String message) {
        Text.send(player, message);
    }

    /** Sends a message resolved from messages.yml. */
    public void sendKey(CommandSender sender, String key, String defaultText) {
        Text.send(sender, plugin.getConfigManager().message(key, defaultText));
    }

    /** Resolves a raw message string from messages.yml (no delivery). */
    public String message(String key, String defaultText) {
        return plugin.getConfigManager().message(key, defaultText);
    }

    /** Action bar (Skript's "send action bar ... to player"). */
    public void actionBar(Player player, String message) {
        if (player != null) {
            player.sendActionBar(Text.parse(Text.newlines(message)));
        }
    }

    /** Title + subtitle with fade timings (Skript's "title ... subtitle ..."). */
    public void title(Player player, String title, String subtitle,
                      int fadeIn, int stay, int fadeOut) {
        if (player == null) {
            return;
        }
        Title.Times times = Title.Times.times(
                ticks(fadeIn),
                ticks(stay),
                ticks(fadeOut));
        player.showTitle(Title.title(Text.parse(title == null ? "" : title),
                Text.parse(subtitle == null ? "" : subtitle), times));
    }

    /** Clears a title (Skript's "clear title"). */
    public void clearTitle(Player player) {
        if (player != null) {
            player.clearTitle();
        }
    }

    private static Duration ticks(int ticks) {
        return Duration.ofMillis(Math.max(0, ticks) * 50L);
    }

    public BlissMP plugin() {
        return plugin;
    }
}
