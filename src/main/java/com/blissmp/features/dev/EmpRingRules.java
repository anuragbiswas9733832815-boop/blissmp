package com.blissmp.features.dev;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Bounded, angularly distributed samples of the source EMP wave footprint. */
final class EmpRingRules {
    static final int MAX_COLUMNS = 192;
    static final int MAX_RINGS = 4;
    static final int COLUMNS_PER_TICK = 8;
    static final int MAX_SHELLS_PER_COLUMN = 3;
    record Offset(int x, int z) { }
    private EmpRingRules() { }

    static boolean touchesChunk(int centerX, int centerZ, Offset offset, int chunkX, int chunkZ) {
        int x = centerX + offset.x(), z = centerZ + offset.z();
        return inChunk(x, z, chunkX, chunkZ) || inChunk(x + 1, z, chunkX, chunkZ)
                || inChunk(x - 1, z, chunkX, chunkZ) || inChunk(x, z + 1, chunkX, chunkZ)
                || inChunk(x, z - 1, chunkX, chunkZ);
    }
    private static boolean inChunk(int x, int z, int chunkX, int chunkZ) {
        return (x >> 4) == chunkX && (z >> 4) == chunkZ;
    }
    static boolean continueCliff(boolean solid, boolean exposed, int shellsAlreadyPlaced) {
        return solid && exposed && shellsAlreadyPlaced < MAX_SHELLS_PER_COLUMN;
    }
    static double reach(double size) {
        double radius = 1.29 * size;
        return Math.min(radius * 3.5 + 1, radius + 16);
    }
    static int color(int x, int z, double size) {
        int blue = Math.min(255, (int) Math.round(1.29 * size * 16));
        return ((x + 128) << 16) | ((z + 128) << 8) | blue;
    }
    static List<Offset> columns(double size) {
        if (!EmpDisplayRules.validSize(size)) return List.of();
        double inner = 1.29 * size - 1;
        double outer = reach(size);
        int limit = (int) Math.ceil(outer);
        List<Offset> all = new ArrayList<>();
        for (int x = -limit; x <= limit; x++) {
            for (int z = -limit; z <= limit; z++) {
                double distance = Math.hypot(x, z);
                if (distance >= inner && distance <= outer) all.add(new Offset(x, z));
            }
        }
        all.sort(Comparator.comparingDouble((Offset o) -> Math.atan2(o.z(), o.x()))
                .thenComparingInt(o -> o.x() * o.x() + o.z() * o.z()));
        if (all.size() <= MAX_COLUMNS) return all;
        List<Offset> sampled = new ArrayList<>(MAX_COLUMNS);
        for (int i = 0; i < MAX_COLUMNS; i++) sampled.add(all.get(i * all.size() / MAX_COLUMNS));
        return sampled;
    }
}
