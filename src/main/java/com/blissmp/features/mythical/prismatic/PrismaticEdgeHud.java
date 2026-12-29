package com.blissmp.features.mythical.prismatic;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Private per-player resource-pack HUD; only owns the bars it creates. */
final class PrismaticEdgeHud {
    private static final Key FONT = Key.key("mythichud:layout/prismatic-layout/textures");
    private static final String OUTLINE = "";
    private static final String EMPTY = "";
    private static final String FULL = "";
    private static final String[] FILL = {"", "", "", "", "",
            "", "", "", "", "",
            "", "", "", "", "",
            "", "", "", "", "", ""};
    private final Map<UUID, Bars> players = new HashMap<>();

    private static final class Bars {
        final List<BossBar> spacers = new ArrayList<>();
        final BossBar main = BossBar.bossBar(Component.empty(), 0, BossBar.Color.YELLOW, BossBar.Overlay.PROGRESS);
        String last;
    }

    static String glyphs(double charge, boolean bar, boolean crosshair, boolean longReady) {
        StringBuilder out = new StringBuilder();
        if (bar) {
            int fill = (int) Math.max(0, Math.min(20, Math.round(charge * 20 / 9)));
            out.append(OUTLINE).append(FILL[fill]);
        }
        if (crosshair) out.append(longReady ? FULL : EMPTY);
        return out.toString();
    }

    void update(Player player, double charge, boolean bar, boolean crosshair, boolean ready) {
        String text = glyphs(charge, bar, crosshair, ready);
        if (text.isEmpty()) { hide(player); return; }
        Bars bars = players.get(player.getUniqueId());
        if (bars == null) {
            bars = new Bars();
            for (int i = 0; i < 3; i++) {
                BossBar spacer = BossBar.bossBar(Component.empty(), 0, BossBar.Color.YELLOW, BossBar.Overlay.PROGRESS);
                bars.spacers.add(spacer);
                player.showBossBar(spacer);
            }
            player.showBossBar(bars.main);
            players.put(player.getUniqueId(), bars);
        }
        if (!text.equals(bars.last)) {
            bars.main.name(Component.text(text).font(FONT));
            bars.last = text;
        }
    }

    void hide(Player player) {
        Bars bars = players.remove(player.getUniqueId());
        if (bars == null) return;
        player.hideBossBar(bars.main);
        for (BossBar spacer : bars.spacers) player.hideBossBar(spacer);
    }
}
