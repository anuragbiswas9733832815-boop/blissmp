package com.blissmp.features.gems;

import java.util.List;
import java.util.Locale;

/** Gold harvest shard model ranges from updated Gold gem/gold.sk. */
final class GoldShardModels {
    static final List<String> GEMS = List.of("astra", "fire", "life", "speed", "strength", "wealth", "puff", "flux");
    private GoldShardModels() { }

    static int model(String gem, int stage) {
        if (gem == null || stage < 1 || stage > 6) return -1;
        int index = GEMS.indexOf(gem.toLowerCase(Locale.ROOT));
        return index < 0 ? -1 : index * 6 + stage;
    }

    static int slot(int gemIndex, int stage) {
        return gemIndex < 0 || gemIndex >= GEMS.size() || stage < 1 || stage > 4
                ? -1 : (stage - 1) * 9 + gemIndex;
    }
}
