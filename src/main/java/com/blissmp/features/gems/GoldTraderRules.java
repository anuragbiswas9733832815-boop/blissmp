package com.blissmp.features.gems;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;

/** Validated Gold fragment rerolls, without Bukkit dependencies. */
final class GoldTraderRules {
    static final List<String> POOL = List.of("strength", "fire", "speed", "wealth", "flux", "astra", "life", "puff");
    private GoldTraderRules() { }

    static List<String> parse(String field) {
        if (field == null || field.isEmpty()) return List.of();
        List<String> result = List.of(field.split(",", -1));
        if (result.size() > 7 || new HashSet<>(result).size() != result.size()
                || !POOL.containsAll(result)) return List.of();
        return result;
    }

    static List<String> roll(int count, Random random) {
        if (count < 1 || count > 7) throw new IllegalArgumentException("count must be 1-7");
        List<String> shuffled = new ArrayList<>(POOL);
        Collections.shuffle(shuffled, random);
        return List.copyOf(shuffled.subList(0, count));
    }
}
