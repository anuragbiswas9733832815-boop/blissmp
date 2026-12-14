package com.blissmp.utils;

import com.blissmp.managers.Vars;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.Collection;
import java.util.List;

/**
 * Conversion of {@code Main system/syntax.sk} — the three custom Skript syntaxes
 * the scripts registered:
 *
 * <ul>
 *   <li>condition {@code %itemstack% is [a] [bliss] gem} → {@link Bliss#isGem};</li>
 *   <li>effect {@code give %players% a %string% bliss gem [tier %integer%]} →
 *       dispatches the original console command
 *       {@code bliss gem <name> <type> <tier>} exactly as the script did
 *       ({@code expr-3 ? 1} defaults an unset tier to 1);</li>
 *   <li>effect {@code give %players% a (strength|…|random) gem [tier %integer%]} →
 *       same console dispatch with the matched tag as the gem type;</li>
 *   <li>patterns {@code remove %players%'s gem} / {@code remove the gem of %players%}
 *       → replaces every gem in the player's inventory with air.</li>
 * </ul>
 *
 * <p><b>Documented behaviour note:</b> the typed-gem effect's original body read
 * {@code 1st element of parser tags gem tier expr-2} — a "parser tags" expression
 * that is not part of Skript core and is not shipped in this repository (it comes
 * from the server's external library setup). The effect has zero call sites in the
 * 47 scripts, so the Java port routes it through the same {@code /bliss gem}
 * console command as the string variant, which produces the equivalent
 * player-visible result (the requested gem of the requested tier).</p>
 */
public final class GemSyntax {

    private GemSyntax() {
    }

    /** Skript condition: {@code %itemstack% is [a] [bliss] gem}. */
    public static boolean isGemCondition(ItemStack item) {
        return Bliss.isGem(item);
    }

    /**
     * Skript effect: {@code give [the] %players% [a] %string% [bliss] gem
     * [[(of|with)] tier %integer%]}.
     *
     * @param tier the tier, or {@code null} when omitted (defaults to 1)
     */
    public static void giveGemString(Collection<? extends Player> players,
                                     String gemName, Integer tier) {
        int resolvedTier = tier != null ? tier : 1;
        for (Player player : players) {
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(),
                    "bliss gem " + player.getName() + " " + gemName + " " + resolvedTier);
        }
    }

    /**
     * Skript effect: {@code give [the] %players% [a]
     * (:(strength|speed|wealth|astra|flux|fire|life|puff|random)) [bliss] gem
     * [[(of|with)] tier %integer%]}.
     *
     * @param type the matched parse tag ({@code random} is passed through, the
     *             {@code /bliss gem} command resolves it like the original)
     * @param tier the tier, or {@code null} when omitted (defaults to 1)
     */
    public static void giveTypedGem(Collection<? extends Player> players,
                                    String type, Integer tier) {
        giveGemString(players, type, tier);
    }

    /**
     * Skript effect: {@code remove [the] %players%'s gem} /
     * {@code remove [the] gem of %players%} — every gem in the inventory
     * becomes air.
     */
    public static void removeGem(Collection<? extends Player> players) {
        for (Player player : players) {
            var contents = player.getInventory().getContents();
            for (int slot = 0; slot < contents.length; slot++) {
                ItemStack item = contents[slot];
                if (item != null && !item.getType().isAir() && Bliss.isGem(item)) {
                    contents[slot] = new ItemStack(Material.AIR);
                }
            }
            player.getInventory().setContents(contents);
        }
    }

    /**
     * Convenience used by future conversions: give a concrete gem template from
     * {@code items.sk} directly (bypassing the console command), preserving the
     * original template lookup {@code {-gem::name::tier::energy}}.
     */
    public static ItemStack gemTemplate(String gem, int tier, int energy) {
        return Bliss.gemTemplate(gem, tier, energy);
    }

    /** Current persistent energy of a player ({@code {Energy::uuid}}). */
    public static double playerEnergy(Player player) {
        return Vars.getDouble("Energy::" + player.getUniqueId(), 0);
    }

    /** All eight gem names in the order used by {@code {gemnames::list::*}}. */
    public static final List<String> GEM_NAMES = List.of(
            "strength", "fire", "speed", "wealth", "flux", "astra", "puff", "life");
}
