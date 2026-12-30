package com.blissmp.features;

import java.util.function.BooleanSupplier;

/** The entity check may touch a chunk only after its loaded state is confirmed. */
final class BlissOrbChunkRules {
    private BlissOrbChunkRules() { }

    static boolean entitiesReady(boolean chunkLoaded, BooleanSupplier entitiesLoaded) {
        return chunkLoaded && entitiesLoaded.getAsBoolean();
    }
}
