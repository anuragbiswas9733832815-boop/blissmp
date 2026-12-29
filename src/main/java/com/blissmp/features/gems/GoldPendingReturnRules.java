package com.blissmp.features.gems;

import java.util.UUID;

/** Legacy pending keys were just a fragment; new keys carry unique IDs. */
final class GoldPendingReturnRules {
    private GoldPendingReturnRules() { }
    static String token(String fragment, UUID id) {
        if (!GoldShardModels.GEMS.contains(fragment) || id == null) throw new IllegalArgumentException("invalid pending return");
        return fragment + "|" + id;
    }
    static String fragment(Object raw) {
        if (!(raw instanceof String token)) return null;
        int separator = token.indexOf('|');
        if (separator < 0) return GoldShardModels.GEMS.contains(token) ? token : null;
        if (separator == 0 || separator != token.lastIndexOf('|')) return null;
        String gem = token.substring(0, separator);
        if (!GoldShardModels.GEMS.contains(gem)) return null;
        try {
            UUID.fromString(token.substring(separator + 1));
            return gem;
        } catch (IllegalArgumentException ex) { return null; }
    }
}
