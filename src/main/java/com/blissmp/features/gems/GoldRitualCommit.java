package com.blissmp.features.gems;

/** Coordinates a multi-item write with a review claim; it is not crash-atomic. */
final class GoldRitualCommit {
    enum Status { SUCCESS, BLOCKED, PREPARE_FAILED, REVIEW }
    record Outcome<T>(Status status, T value, RuntimeException error) { }
    interface Access<T> {
        boolean blocked();
        void claim(String token);
        String claim();
        void clear();
        boolean exists();
        T write();
        void quarantine();
    }
    private GoldRitualCommit() { }

    static <T> Outcome<T> apply(Access<T> access, String token) {
        boolean writing = false;
        try {
            if (access.blocked()) return new Outcome<>(Status.BLOCKED, null, null);
            access.claim(token);
            if (!token.equals(access.claim())) {
                access.quarantine();
                return new Outcome<>(Status.PREPARE_FAILED, null, null);
            }
            writing = true;
            T value = access.write();
            access.clear();
            if (access.exists()) {
                access.quarantine();
                return new Outcome<>(Status.REVIEW, value, null);
            }
            return new Outcome<>(Status.SUCCESS, value, null);
        } catch (RuntimeException ex) {
            access.quarantine();
            return new Outcome<>(writing ? Status.REVIEW : Status.PREPARE_FAILED, null, ex);
        }
    }
}
