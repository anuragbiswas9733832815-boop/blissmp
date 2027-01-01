package com.blissmp.features.gems;

/** Tracks attempted writes to shared flags; use only on the server thread. */
final class LifeVortexFlagClaims {
    private boolean owner;
    private boolean global;

    boolean claimOwner(boolean alreadySet) {
        if (owner || alreadySet) return false;
        owner = true;
        return true;
    }

    boolean claimGlobal(boolean alreadySet) {
        if (global || alreadySet) return false;
        global = true;
        return true;
    }

    boolean clearOwner(Object current) { return owner && Boolean.TRUE.equals(current); }
    boolean clearGlobal(Object current) { return global && Boolean.TRUE.equals(current); }
}
