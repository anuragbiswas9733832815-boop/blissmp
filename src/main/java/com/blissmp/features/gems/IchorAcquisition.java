package com.blissmp.features.gems;

import java.util.Objects;

/** Records and verifies recovery state before changing a projectile. */
final class IchorAcquisition {
    enum Status { ACQUIRED, STALE_MARKER, RECOVERED, RECOVERY_PENDING }
    record Result(Status status, RuntimeException failure) { }
    interface Access {
        Byte marker();
        boolean gravity();
        void marker(byte previous);
        void freeze();
        void slow();
        void restore();
    }
    private IchorAcquisition() { }
    static Result acquire(Access access) {
        try {
            if (access.marker() != null) return new Result(Status.STALE_MARKER, null);
            byte prior = (byte) (access.gravity() ? 1 : 0);
            access.marker(prior);
            if (!Objects.equals(access.marker(), prior)) throw new IllegalStateException("Gravity marker not confirmed");
            access.freeze();
            access.slow();
            return new Result(Status.ACQUIRED, null);
        } catch (RuntimeException failure) {
            try {
                access.restore();
                return new Result(Status.RECOVERED, failure);
            } catch (RuntimeException recovery) {
                failure.addSuppressed(recovery);
                return new Result(Status.RECOVERY_PENDING, failure);
            }
        }
    }
}
