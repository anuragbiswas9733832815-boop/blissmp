package com.blissmp;

/**
 * A self-contained module converted from one (or more) original Skript files.
 * Features are enabled in registration order on plugin enable and disabled in
 * reverse order on shutdown so tasks, listeners and GUIs are always cleaned up.
 */
public interface Feature {

    /** Human-readable name used in logs. */
    String name();

    /** Registers listeners, commands, scheduled tasks and loads state. */
    void enable(BlissMP plugin);

    /** Cancels tasks and releases resources. Must be idempotent. */
    void disable();
}
