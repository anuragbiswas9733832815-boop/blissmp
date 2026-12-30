package com.blissmp.features.events;

import com.blissmp.BlissMP;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Optional tab colors without claiming decorated names owned by another plugin. */
final class ProgressionTabNames {
    private record Applied(Component previous, Component ours) { }
    private final Map<UUID, Applied> applied = new HashMap<>();

    void tick(BlissMP plugin) {
        boolean enabled = plugin.getConfig().getBoolean("progression.rules.tab-colors", false);
        boolean dragon = Boolean.TRUE.equals(Vars.get("DragonGames"));
        boolean energy = Boolean.TRUE.equals(Vars.get("EnergyGames"));
        boolean prog1 = Boolean.TRUE.equals(Vars.get("Prog1"));
        boolean prog2 = Boolean.TRUE.equals(Vars.get("Prog2"));
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!enabled || dragon) {
                release(player);
                continue;
            }
            boolean obsidian = false;
            String gem = null;
            if (!energy && (prog1 || prog2)) {
                for (ItemStack item : player.getInventory().getContents()) {
                    if (prog1 && ProgFeature.isEnchantedObsidian(item)) {
                        obsidian = true;
                        break;
                    }
                    if (!prog1 && item != null && Bliss.isGem(item) && Bliss.getTier(item) == 2) {
                        gem = Bliss.getGem(item);
                        break;
                    }
                }
            }
            Object name = gem == null ? null : Vars.getTemp("gem::" + gem.toLowerCase(java.util.Locale.ROOT) + "::name");
            Integer rgb = ProgressionTabRules.color(false, energy,
                    Boolean.TRUE.equals(Vars.get("participant::" + player.getUniqueId())),
                    prog1, obsidian, prog2, gem, name);
            if (rgb == null) {
                release(player);
                continue;
            }
            Component current = player.playerListName();
            Applied previous = applied.get(player.getUniqueId());
            if (previous != null && !ProgressionTabRules.stillOwned(current, previous.ours())) {
                // Somebody else replaced our value; never restore or overwrite it.
                applied.remove(player.getUniqueId());
                continue;
            }
            if (previous == null && !ProgressionTabRules.mayClaim(current, Component.text(player.getName()))) {
                continue;
            }
            Component next = Component.text(player.getName(), TextColor.color(rgb));
            if (!next.equals(current)) player.playerListName(next);
            applied.put(player.getUniqueId(), new Applied(previous == null ? current : previous.previous(), next));
        }
    }

    void release(Player player) {
        Applied state = applied.remove(player.getUniqueId());
        if (state != null && ProgressionTabRules.stillOwned(player.playerListName(), state.ours())) {
            player.playerListName(state.previous());
        }
    }

    void close() {
        for (Player player : Bukkit.getOnlinePlayers()) release(player);
        applied.clear();
    }
}
