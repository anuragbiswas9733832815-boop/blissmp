package com.blissmp.features.gems;

import java.util.function.Consumer;

/** Launch cosmetics are independent of the gameplay timer and of one another. */
final class PuffDashEffects {
    private PuffDashEffects() { }
    static void run(Iterable<Runnable> effects, Consumer<RuntimeException> failure) {
        for (Runnable effect : effects) {
            try { effect.run(); }
            catch (RuntimeException ex) { failure.accept(ex); }
        }
    }
}
