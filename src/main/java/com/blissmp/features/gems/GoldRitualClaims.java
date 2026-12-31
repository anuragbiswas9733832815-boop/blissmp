package com.blissmp.features.gems;

import com.blissmp.managers.Vars;
import java.util.HashSet;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

/** Persistent best-effort claims plus runtime quarantine when a write is uncertain. */
final class GoldRitualClaims {
    private static final String PREFIX = "GoldRitualCommitClaim::";
    private final Set<UUID> uncertain = new HashSet<>();

    boolean blocked(UUID id) { return uncertain.contains(id) || Vars.isSet(PREFIX + id); }
    String detail(UUID id) { return Vars.getString(PREFIX + id); }
    Set<String> ids() {
        Set<String> ids = new TreeSet<>(Vars.childKeys(PREFIX + "*"));
        for (UUID id : uncertain) ids.add(id.toString());
        return ids;
    }
    void put(UUID id, String token) { Vars.set(PREFIX + id, token); }
    boolean exists(UUID id) { return Vars.isSet(PREFIX + id); }
    void quarantine(UUID id) { uncertain.add(id); }
    void delete(UUID id) { Vars.delete(PREFIX + id); }
    boolean clearReviewed(UUID id) {
        delete(id);
        if (exists(id)) return false;
        uncertain.remove(id);
        return true;
    }
}
