package com.blissmp.features.gems;

import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.Set;

/** Parsing and placement data for the Awakening pedestal layout. */
final class AwakeningShrineRules {
    static final List<String> GEMS = List.of("puff", "strength", "life", "astra", "wealth", "speed", "fire", "flux");
    static final List<String> DEFAULTS = List.of("-27,70,9,puff", "-29,70,-8,strength", "-22,70,-24,life",
            "-7,70,-32,astra", "9,70,-32,wealth", "24,70,-24,speed", "31,70,-8,fire", "29,70,9,strength");
    private static final Map<String, String> COLORS = Map.of("puff", "white", "strength", "red", "life", "magenta",
            "astra", "purple", "wealth", "green", "speed", "yellow", "fire", "orange", "flux", "cyan");
    private AwakeningShrineRules() { }

    record Spot(int x, int y, int z, String gem) {
        String serialize() { return x + "," + y + "," + z + "," + gem; }
    }

    static Spot parse(String value) {
        if (value == null) return null;
        String[] parts = value.split(",", -1);
        if (parts.length != 4 || !COLORS.containsKey(parts[3])) return null;
        try {
            int x = Integer.parseInt(parts[0]);
            int y = Integer.parseInt(parts[1]);
            int z = Integer.parseInt(parts[2]);
            if (Math.abs((long) x) > 30_000_000L || Math.abs((long) z) > 30_000_000L || Math.abs((long) y) > 4096) return null;
            return new Spot(x, y, z, parts[3]);
        } catch (NumberFormatException ex) { return null; }
    }

    static boolean ritualInput(boolean gold, boolean awakened, int amount, String harvested) {
        return gold && !awakened && amount == 1 && AwakenedGoldRules.harvests(harvested).containsAll(GEMS);
    }

    static double skyRadius(double radius) {
        return Double.isFinite(radius) && radius >= 1 && radius <= 2048 ? radius : 200;
    }

    static int skyColor(int variant) {
        return variant >= 0 && variant <= 0xffffff ? 0xffffff - variant : 0xffffff;
    }

    static boolean taggedShrine(Set<String> tags, String gem) {
        if (tags == null || !GEMS.contains(gem)) return false;
        String joined = String.join(" ", tags).toLowerCase(Locale.ROOT);
        return joined.contains("shrine") && joined.contains(gem);
    }

    static boolean displayGem(String gem) { return gem != null && GEMS.contains(gem); }

    static String color(String gem) { return COLORS.get(gem); }
    static boolean validOffset(double value) { return Double.isFinite(value) && Math.abs(value) <= 1024; }
}
