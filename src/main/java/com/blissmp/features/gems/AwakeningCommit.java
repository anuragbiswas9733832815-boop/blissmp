package com.blissmp.features.gems;

import java.util.Objects;

/** One-slot ritual commit with a claim that quarantines an ambiguous write. */
final class AwakeningCommit {
    enum Result { SUCCESS, BLOCKED, CHANGED, PREPARE_FAILED, REVIEW }
    interface Access<T> {
        boolean claimed();
        String claim();
        void claim(String token);
        void clearClaim();
        T read();
        void write(T item);
    }
    private AwakeningCommit() { }

    static <T> Result apply(Access<T> access, T input, T reward, String token) {
        if (input == null || reward == null || token == null || token.isBlank()) return Result.PREPARE_FAILED;
        boolean writing = false;
        try {
            if (access.claimed()) return Result.BLOCKED;
            if (!Objects.equals(input, access.read())) return Result.CHANGED;
            access.claim(token);
            if (!access.claimed() || !token.equals(access.claim())) return Result.PREPARE_FAILED;
            if (!Objects.equals(input, access.read())) {
                access.clearClaim();
                return access.claimed() ? Result.REVIEW : Result.CHANGED;
            }
            writing = true;
            access.write(reward);
            if (!Objects.equals(reward, access.read())) return review(access, token);
            access.clearClaim();
            return access.claimed() ? Result.REVIEW : Result.SUCCESS;
        } catch (RuntimeException ex) {
            return writing ? review(access, token) : Result.PREPARE_FAILED;
        }
    }

    private static <T> Result review(Access<T> access, String token) {
        try { if (!access.claimed()) access.claim(token); }
        catch (RuntimeException ignored) { /* Caller also quarantines in memory. */ }
        return Result.REVIEW;
    }
}
