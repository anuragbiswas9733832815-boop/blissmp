package com.blissmp.features.gems;

import java.util.Locale;
import java.util.Map;

/** Pure validation and colour rules for decorative gem shrines. */
final class GoldShrineRules {
    private static final Map<String, Integer> COLORS = Map.ofEntries(
            Map.entry("auratus", 0xffd73c), Map.entry("gold", 0xffd73c), Map.entry("yellow", 0xffd73c),
            Map.entry("red", 0xc8141e), Map.entry("orange", 0xeb6e1e), Map.entry("green", 0x28aa32),
            Map.entry("cyan", 0x28aae6), Map.entry("aqua", 0x28aae6), Map.entry("blue", 0x2846dc),
            Map.entry("purple", 0x7828d2), Map.entry("magenta", 0xc81e96), Map.entry("pink", 0xc81e96),
            Map.entry("white", 0xf0f0fa));
    private GoldShrineRules() { }

    static boolean validName(String name) {
        return name != null && name.matches("[A-Za-z0-9_-]{1,32}");
    }

    /** Bound saved coordinates before converting them to chunk or particle positions. */
    static boolean validLocation(double x, double y, double z, float yaw, float pitch) {
        return Double.isFinite(x) && Double.isFinite(y) && Double.isFinite(z)
                && Math.abs(x) <= 30_000_000 && Math.abs(z) <= 30_000_000 && Math.abs(y) <= 30_000_000
                && Float.isFinite(yaw) && Float.isFinite(pitch);
    }

    static Integer savedColor(Object input) {
        if (input instanceof Number number) {
            double value = number.doubleValue();
            return Double.isFinite(value) && value >= 0 && value <= 0xffffff && value == Math.rint(value)
                    ? (int) value : null;
        }
        if (!(input instanceof String text)) return null;
        String[] parts = text.split(",", -1);
        if (parts.length != 3) return color(text);
        try {
            int red = Integer.parseInt(parts[0].trim());
            int green = Integer.parseInt(parts[1].trim());
            int blue = Integer.parseInt(parts[2].trim());
            if (red < 0 || red > 255 || green < 0 || green > 255 || blue < 0 || blue > 255) return null;
            return red << 16 | green << 8 | blue;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    static Integer color(String input) {
        if (input == null) return null;
        String value = input.toLowerCase(Locale.ROOT);
        Integer preset = COLORS.get(value);
        if (preset != null) return preset;
        if (value.startsWith("#")) value = value.substring(1);
        if (!value.matches("[0-9a-f]{6}")) return null;
        return Integer.parseInt(value, 16);
    }
}
