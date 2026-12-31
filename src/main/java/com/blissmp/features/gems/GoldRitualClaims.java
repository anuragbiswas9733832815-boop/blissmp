package com.blissmp.features.gems;

import com.blissmp.managers.Vars;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

/** Persistent best-effort claims plus runtime quarantine when a write is uncertain. */
final class GoldRitualClaims {
    private static final String PREFIX = "GoldRitualCommitClaim::";
    private final Map<UUID, String> uncertain = new HashMap<>();

    boolean blocked(UUID id) { return uncertain.containsKey(id) || Vars.isSet(PREFIX + id); }
    String detail(UUID id) {
        String stored = Vars.getString(PREFIX + id);
        return stored != null ? stored : uncertain.get(id);
    }
    Set<String> ids() {
        Set<String> ids = new TreeSet<>(Vars.childKeys(PREFIX + "*"));
        for (UUID id : uncertain.keySet()) ids.add(id.toString());
        return ids;
    }
    void put(UUID id, String token) { Vars.set(PREFIX + id, token); }
    boolean exists(UUID id) { return Vars.isSet(PREFIX + id); }
    void quarantine(UUID id, String token) { uncertain.put(id, token); }
    Optional<Set<UUID>> protectedGround() {
        var tokens = new ArrayList<String>();
        for (String id : Vars.childKeys(PREFIX + "*")) tokens.add(Vars.getString(PREFIX + id));
        tokens.addAll(uncertain.values());
        return GoldRitualGroundClaims.collect(tokens);
    }
    void delete(UUID id) { Vars.delete(PREFIX + id); }
    boolean clearReviewed(UUID id) {
        delete(id);
        if (exists(id)) return false;
        uncertain.remove(id);
        return true;
    }
}
