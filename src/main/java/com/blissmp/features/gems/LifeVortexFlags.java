package com.blissmp.features.gems;

/** Exact shared temporary flag keys used by the existing Fire/Life block handlers. */
final class LifeVortexFlags {
    private LifeVortexFlags() { }

    static String key(int kind, String material, int x, int y, int z, String world) {
        if (kind < 1 || kind > 3 || material == null || world == null) return null;
        String suffix = kind == 1 ? "" : Integer.toString(kind);
        return "-unbreakable" + suffix + "::" + material + " at " + x + ", " + y + ", " + z + " in " + world;
    }

    static boolean canClaim(boolean alreadySet) { return !alreadySet; }
    static boolean shouldClear(Object current) { return Boolean.TRUE.equals(current); }

    static int kind(String category) {
        if (category == null) return 0;
        return switch (category) {
            case "plant", "wood" -> 2;
            case "leaves" -> 3;
            case "terrain" -> 1;
            default -> 0;
        };
    }
}
