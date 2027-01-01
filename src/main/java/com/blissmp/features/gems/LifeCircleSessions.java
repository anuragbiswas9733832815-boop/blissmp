package com.blissmp.features.gems;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/** Server-thread ownership of Life Circle timers and best-effort cleanup. */
final class LifeCircleSessions {
    private final Map<UUID, LifeVortexLifecycle> sessions = new HashMap<>();

    boolean contains(UUID owner) { return sessions.containsKey(owner); }

    LifeVortexLifecycle begin(UUID owner, Runnable cleanup, Consumer<RuntimeException> report) {
        if (sessions.containsKey(owner)) return null;
        LifeVortexLifecycle[] ref = new LifeVortexLifecycle[1];
        ref[0] = new LifeVortexLifecycle(() -> {
            try { cleanup.run(); }
            finally { sessions.remove(owner, ref[0]); }
        }, report);
        sessions.put(owner, ref[0]);
        return ref[0];
    }

    void stop(UUID owner) {
        LifeVortexLifecycle session = sessions.get(owner);
        if (session != null) session.finish();
    }

    void stopAll() {
        for (LifeVortexLifecycle session : List.copyOf(sessions.values())) session.finish();
    }
}
