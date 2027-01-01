package com.blissmp.features.gems;

import java.util.Iterator;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** Retire only the viewer whose display expired or failed. */
final class BlackFlashViewers {
    private BlackFlashViewers() { }

    static boolean spawnReady(boolean sameDisplay, boolean valid, boolean dead) {
        return sameDisplay && valid && !dead;
    }

    /** Frame zero is displayed when spawned; each following frame lasts one tick. */
    static int frameIndex(int age, int frameCount) {
        return age >= 0 && age < frameCount ? age : -1;
    }
    static <T> void update(List<T> viewers, Predicate<T> keep, Consumer<T> cleanup,
                           BiConsumer<T, RuntimeException> report) {
        for (Iterator<T> it = viewers.iterator(); it.hasNext();) {
            T viewer = it.next();
            boolean active = false;
            try { active = keep.test(viewer); }
            catch (RuntimeException ex) { report.accept(viewer, ex); }
            if (!active) {
                it.remove();
                try { cleanup.accept(viewer); }
                catch (RuntimeException ex) { report.accept(viewer, ex); }
            }
        }
    }
}
