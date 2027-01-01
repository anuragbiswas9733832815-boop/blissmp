package com.blissmp.features.gems.astra;

import java.util.List;
import java.util.function.Consumer;

/** Isolates failures when inspecting or cleaning individual tracked daggers. */
final class AstraDaggerBatch {
    private AstraDaggerBatch() { }

    static <T> void forEach(List<T> snapshot, Consumer<T> action, Consumer<RuntimeException> failure) {
        for (T item : snapshot) {
            try { action.accept(item); }
            catch (RuntimeException ex) { failure.accept(ex); }
        }
    }
}
