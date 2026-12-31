package com.blissmp.features.particles;

import java.util.function.Consumer;

/** Converts a failed render into a terminal session outcome. */
final class PreviewRenderGuard {
    private PreviewRenderGuard() { }

    static boolean render(Runnable render, Consumer<RuntimeException> report) {
        try {
            render.run();
            return true;
        } catch (RuntimeException ex) {
            report.accept(ex);
            return false;
        }
    }
}
