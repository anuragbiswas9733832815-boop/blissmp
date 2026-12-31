package com.blissmp.features.gems;

import java.util.function.Consumer;

/** Keeps one target's failure from interrupting other Snap targets. */
final class AwakenedSnapBatch {
    private AwakenedSnapBatch() { }
    static <T> void each(Iterable<T> targets, Consumer<T> action, Consumer<RuntimeException> failed) {
        for (T target : targets) {
            try { action.accept(target); }
            catch (RuntimeException ex) { failed.accept(ex); }
        }
    }
}
