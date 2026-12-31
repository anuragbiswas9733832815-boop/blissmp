package com.blissmp.features.gems;

import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** Isolates one player's crown update from the rest of the shared timer. */
final class GoldCrownBatch {
    private GoldCrownBatch() { }
    static <T> void each(Iterable<T> players, Consumer<T> update, BiConsumer<T, RuntimeException> failed) {
        for (T player : players) {
            try { update.accept(player); }
            catch (RuntimeException ex) { failed.accept(player, ex); }
        }
    }
    static <T> void cleanup(Iterable<T> displays, Consumer<T> remove, Consumer<RuntimeException> failed) {
        for (T display : displays) {
            try { remove.accept(display); }
            catch (RuntimeException ex) { failed.accept(ex); }
        }
    }
}
