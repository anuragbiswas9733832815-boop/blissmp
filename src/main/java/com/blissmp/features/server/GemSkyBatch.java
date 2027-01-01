package com.blissmp.features.server;

import java.util.function.Consumer;

/** Isolates one sky owner or display failure from the rest of a batch. */
final class GemSkyBatch {
    private GemSkyBatch() { }

    static <T> int run(Iterable<T> items, Consumer<T> action, Consumer<RuntimeException> failed) {
        int succeeded = 0;
        for (T item : items) {
            try {
                action.accept(item);
                succeeded++;
            } catch (RuntimeException ex) {
                failed.accept(ex);
            }
        }
        return succeeded;
    }
}
