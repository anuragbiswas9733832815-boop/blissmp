package com.blissmp.features.gems;

import java.util.UUID;

/** Validates persisted victim|fragment index entries before restoration. */
final class GoldRestoreRules {
    private GoldRestoreRules() { }
    static String fragment(Object raw, UUID victim) {
        if (!(raw instanceof String entry) || victim == null) return null;
        int separator = entry.indexOf('|');
        if (separator <= 0 || separator != entry.lastIndexOf('|') || separator == entry.length() - 1) return null;
        UUID owner;
        try { owner = UUID.fromString(entry.substring(0, separator)); }
        catch (IllegalArgumentException ex) { return null; }
        if (!owner.equals(victim)) return null;
        String fragment = entry.substring(separator + 1);
        return GoldShardModels.GEMS.contains(fragment) ? fragment : null;
    }
}
