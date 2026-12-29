package com.blissmp.features.vows;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Names and trigger ordering from updated Binding Vows/-vowcore.sk. */
final class GemVowRules {
    static final List<String> GEMS = List.of("fire", "flux", "life", "puff", "speed", "strength", "wealth");
    static final List<String> TRIGGERS = List.of("command", "fist", "sword", "shift_hit", "offhand", "shift_offhand", "shift_right");
    private static final Map<String, List<String>> ABILITIES = Map.of(
            "fire", List.of("fireball", "campfire", "meteor", "crisp"),
            "flux", List.of("beam", "burst", "overdrive", "ground", "charge", "watts"),
            "life", List.of("heartdrainer", "heartlock", "lifecircle", "groupcircle", "vortex"),
            "puff", List.of("dash", "bash", "groupbash"),
            "speed", List.of("terminal", "blur", "storm", "maxstorm"),
            "strength", List.of("bounty", "frailer", "nullify", "chad"),
            "wealth", List.of("itemlock", "unfortunate", "richrush", "amplify", "pockets"));
    private GemVowRules() { }
    static String normalized(String value) { return value == null ? "" : value.toLowerCase(Locale.ROOT); }
    static boolean gem(String value) { return GEMS.contains(normalized(value)); }
    static List<String> abilities(String gem) { return ABILITIES.getOrDefault(normalized(gem), List.of()); }
    static boolean ability(String gem, String ability) { return abilities(gem).contains(normalized(ability)); }
    static boolean trigger(String value) { return TRIGGERS.contains(normalized(value)); }
    /** Source thresholds are in hearts; Bukkit health and damage are half-hearts. */
    static double bloodthornsDamage(double health) {
        double hearts = health / 2.0;
        if (hearts < 3) return 5;
        if (hearts <= 4) return 4;
        if (hearts <= 5) return 3;
        if (hearts <= 6) return 2;
        if (hearts <= 7) return 1;
        return 0;
    }
    // The other updated vow abilities do not yet have Java implementations.
    static boolean implemented(String gem, String ability) {
        String g = normalized(gem), a = normalized(ability);
        return ((g.equals("speed") || g.equals("puff")) && ability(g, a)) || (g.equals("strength") && List.of("bounty", "frailer", "nullify", "chad").contains(a))
                || (g.equals("wealth") && ability(g, a))
                || (g.equals("flux") && List.of("burst", "overdrive", "ground", "charge", "watts").contains(a))
                || (g.equals("fire") && a.equals("fireball"));
    }
}
