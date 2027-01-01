package com.blissmp.features.gems;

import java.util.UUID;

/** Conservative ownership decisions; display names alone are not proof of ownership. */
final class StrengthBountyOwnership {
    private StrengthBountyOwnership() { }

    static boolean head(UUID target, UUID profile, UUID owner) {
        if (target == null) return false;
        return profile != null ? target.equals(profile) : target.equals(owner);
    }

    static boolean mayTag(boolean uuidKeyPresent, boolean nameKeyPresent) {
        return !uuidKeyPresent && !nameKeyPresent;
    }

    static boolean tagged(boolean uuidKeyPresent, String uuid, boolean nameKeyPresent, String name,
                          UUID target, String targetName) {
        if (target == null || targetName == null) return false;
        if (uuidKeyPresent) return uuid != null && uuid.equalsIgnoreCase(target.toString());
        return nameKeyPresent && name != null && name.equalsIgnoreCase(targetName);
    }
}
