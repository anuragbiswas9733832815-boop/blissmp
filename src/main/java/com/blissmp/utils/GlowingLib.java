package com.blissmp.utils;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

/**
 * Reflective bridge to the external {@code GlowingEntitiesLib}
 * ({@code com.hyperdondon.glowingEntitiesLib}) — per-viewer entity glow used
 * by {@code progportal.sk}, {@code prog.sk} and {@code flux.sk}. The library
 * is a server-side plugin jar that is not a compile dependency; when it is
 * missing the calls degrade to a one-time warning (entities simply do not
 * glow).
 */
public final class GlowingLib {

    private static boolean warned;

    private GlowingLib() {
    }

    /** Skript: {@code GlowingEntitiesLib.setGlowing(entity, player, color)}. */
    public static void setGlowing(Entity entity, Player viewer,
                                  ChatColor color) {
        try {
            Class<?> lib = Class.forName(
                    "com.hyperdondon.glowingEntitiesLib.GlowingEntitiesLib");
            for (Method method : lib.getMethods()) {
                if (!method.getName().equals("setGlowing")
                        || method.getParameterCount() != 3) {
                    continue;
                }
                Object receiver;
                if (Modifier.isStatic(method.getModifiers())) {
                    receiver = null;
                } else {
                    try {
                        receiver = lib.getDeclaredConstructor().newInstance();
                    } catch (ReflectiveOperationException ex) {
                        continue;
                    }
                }
                try {
                    method.invoke(receiver, entity, viewer, color);
                    return;
                } catch (IllegalArgumentException paramMismatch) {
                    // different overloads — keep looking
                }
            }
            throw new NoSuchMethodException("setGlowing(Entity, Player, ChatColor)");
        } catch (ReflectiveOperationException ex) {
            if (!warned) {
                warned = true;
                Bukkit.getLogger().warning("[BlissMP] GlowingEntitiesLib not "
                        + "available (" + ex.getClass().getSimpleName()
                        + "); per-viewer glow disabled.");
            }
        }
    }

    /** Skript: {@code GlowingEntitiesLib.unsetGlowing(entity, viewer)}. */
    public static void unsetGlowing(Entity entity, Player viewer) {
        try {
            Class<?> lib = Class.forName(
                    "com.hyperdondon.glowingEntitiesLib.GlowingEntitiesLib");
            for (Method method : lib.getMethods()) {
                if (!method.getName().equals("unsetGlowing")
                        || method.getParameterCount() != 2) {
                    continue;
                }
                Object receiver;
                if (Modifier.isStatic(method.getModifiers())) {
                    receiver = null;
                } else {
                    try {
                        receiver = lib.getDeclaredConstructor().newInstance();
                    } catch (ReflectiveOperationException ex) {
                        continue;
                    }
                }
                try {
                    method.invoke(receiver, entity, viewer);
                    return;
                } catch (IllegalArgumentException paramMismatch) {
                    // different overloads — keep looking
                }
            }
        } catch (ReflectiveOperationException ex) {
            if (!warned) {
                warned = true;
                Bukkit.getLogger().warning("[BlissMP] GlowingEntitiesLib not "
                        + "available (" + ex.getClass().getSimpleName()
                        + "); per-viewer glow disabled.");
            }
        }
    }
}
