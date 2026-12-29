package com.blissmp.features.gems;

/** Geometry and safe filename rules for the optional WorldEdit schematic bridge. */
final class AwakeningPasteRules {
    private static final long MAX_BLOCKS = 50_000_000L;
    private AwakeningPasteRules() { }

    record Bounds(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) { }
    record Placement(int x, int y, int z, Bounds bounds) { }

    static boolean validFileName(String name) {
        return name != null && name.length() <= 128 && name.matches("[A-Za-z0-9_][A-Za-z0-9_.-]*") && !name.contains("..");
    }

    /** Matches AWPaste: center horizontal bounds at (0,0), minimum Y at 40. */
    static Placement placement(Bounds b, int originX, int originY, int originZ, int worldMinY, int worldMaxY) {
        long sx = (long) b.maxX - b.minX + 1, sy = (long) b.maxY - b.minY + 1, sz = (long) b.maxZ - b.minZ + 1;
        if (sx <= 0 || sy <= 0 || sz <= 0 || sx > MAX_BLOCKS || sy > MAX_BLOCKS / sx || sz > MAX_BLOCKS / (sx * sy)) return null;
        long centerX = Math.floorDiv((long) b.minX + b.maxX, 2), centerZ = Math.floorDiv((long) b.minZ + b.maxZ, 2);
        long px = originX - centerX, py = 40L - b.minY + originY, pz = originZ - centerZ;
        long minX = b.minX - centerX, maxX = b.maxX - centerX;
        long minZ = b.minZ - centerZ, maxZ = b.maxZ - centerZ;
        long maxY = 40 + sy - 1;
        if (40 < worldMinY || maxY >= worldMaxY || Math.abs(minX) > 30_000_000 || Math.abs(maxX) > 30_000_000
                || Math.abs(minZ) > 30_000_000 || Math.abs(maxZ) > 30_000_000
                || px < Integer.MIN_VALUE || px > Integer.MAX_VALUE || py < Integer.MIN_VALUE || py > Integer.MAX_VALUE
                || pz < Integer.MIN_VALUE || pz > Integer.MAX_VALUE) return null;
        return new Placement((int) px, (int) py, (int) pz,
                new Bounds((int) minX, 40, (int) minZ, (int) maxX, (int) maxY, (int) maxZ));
    }
}
