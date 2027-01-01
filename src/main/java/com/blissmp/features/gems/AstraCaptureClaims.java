package com.blissmp.features.gems;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Plugin-lifetime, server-thread claims for the shared ordinary/Nem capture list. */
public final class AstraCaptureClaims {
    public static final int MAX_OWNERS = 512;
    private static final class Claim {
        final Object token = new Object();
        boolean inFlight = true;
        boolean review;
    }
    private final Map<UUID, Claim> claims = new HashMap<>();

    public Object begin(UUID owner) {
        if (owner == null || claims.containsKey(owner) || claims.size() >= MAX_OWNERS) return null;
        Claim claim = new Claim();
        claims.put(owner, claim);
        return claim.token;
    }
    public boolean blocked(UUID owner) { return claims.containsKey(owner); }
    public boolean busy(UUID owner) {
        Claim claim = claims.get(owner);
        return claim != null && claim.inFlight;
    }
    public boolean review(UUID owner) {
        Claim claim = claims.get(owner);
        return claim != null && claim.review;
    }
    public boolean uncertain(UUID owner, Object token) {
        Claim claim = claims.get(owner);
        if (claim == null || claim.token != token || !claim.inFlight) return false;
        claim.review = true;
        return true;
    }
    public void finish(UUID owner, Object token) {
        Claim claim = claims.get(owner);
        if (claim == null || claim.token != token || !claim.inFlight) return;
        claim.inFlight = false;
        if (!claim.review) claims.remove(owner);
    }
    public boolean clearReview(UUID owner) {
        Claim claim = claims.get(owner);
        if (claim == null || claim.inFlight || !claim.review) return false;
        claims.remove(owner);
        return true;
    }
}
