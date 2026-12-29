package com.blissmp.features.gems;

import java.util.UUID;

/** Validates persisted victim|fragment index entries before restoration. */
final class GoldRestoreRules {
    private GoldRestoreRules() { }
    record Entry(UUID victim, String fragment) { }
    static Entry parse(Object raw) {
        if (!(raw instanceof String entry)) return null;
        int separator = entry.indexOf('|');
        if (separator <= 0 || separator != entry.lastIndexOf('|') || separator == entry.length() - 1) return null;
        UUID owner;
        try { owner = UUID.fromString(entry.substring(0, separator)); }
        catch (IllegalArgumentException ex) { return null; }
        String fragment = entry.substring(separator + 1);
        return GoldShardModels.GEMS.contains(fragment) ? new Entry(owner, fragment) : null;
    }
    static String fragment(Object raw, UUID victim) {
        Entry entry = parse(raw);
        return entry != null && entry.victim().equals(victim) ? entry.fragment() : null;
    }
}
