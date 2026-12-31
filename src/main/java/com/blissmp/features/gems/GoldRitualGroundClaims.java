package com.blissmp.features.gems;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Decodes ground-entity IDs from a review claim; unknown claims fail closed. */
final class GoldRitualGroundClaims {
    private static final String FIELD = ",ground=";
    private GoldRitualGroundClaims() { }

    static Optional<Set<UUID>> collect(Iterable<String> tokens) {
        Set<UUID> all = new HashSet<>();
        for (String token : tokens) {
            Optional<Set<UUID>> parsed = parse(token);
            if (parsed.isEmpty()) return Optional.empty();
            all.addAll(parsed.get());
        }
        return Optional.of(Set.copyOf(all));
    }

    static Optional<Set<UUID>> parse(String token) {
        if (token == null) return Optional.empty();
        int pos = token.lastIndexOf(FIELD);
        if (pos < 0) return Optional.empty();
        String value = token.substring(pos + FIELD.length());
        if (value.equals("none")) return Optional.of(Set.of());
        if (!value.startsWith("[") || !value.endsWith("]")) return Optional.empty();
        String[] parts = value.substring(1, value.length() - 1).split(",", -1);
        if (parts.length != 7) return Optional.empty();
        Set<UUID> result = new HashSet<>();
        try {
            for (String part : parts) {
                String text = part.trim();
                UUID id = UUID.fromString(text);
                if (!id.toString().equalsIgnoreCase(text) || !result.add(id)) return Optional.empty();
            }
        } catch (IllegalArgumentException ex) { return Optional.empty(); }
        return Optional.of(Set.copyOf(result));
    }
}
