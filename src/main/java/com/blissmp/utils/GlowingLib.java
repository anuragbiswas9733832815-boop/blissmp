package com.blissmp.utils;

import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Locale;

/**
 * Reflective bridge to the external {@code GlowingEntitiesLib}
 * ({@code com.hyperdondon.glowingEntitiesLib}) — per-viewer entity glow used
 * by {@code progportal.sk}, {@code prog.sk} and {@code flux.sk}. The library
 * is a server-side plugin jar that is not a compile dependency; when it is
 * missing the calls degrade to a one-time warning (entities simply do not
 * glow).
 *
 * <p>Uses Adventure {@link NamedTextColor} in our API to avoid deprecated
 * {@code org.bukkit.ChatColor} and adapts dynamically at runtime to whichever
 * color parameter type the installed {@code GlowingEntitiesLib} expects.</p>
 */
public final class GlowingLib {

    private static volatile boolean resolved;
    private static Method cachedSetMethod;
    private static Method cachedUnsetMethod;
    private static Object cachedReceiver;

    private GlowingLib() {
    }

    private static void ensureResolved() {
        if (resolved) {
            return;
        }
        synchronized (GlowingLib.class) {
            if (resolved) {
                return;
            }
            try {
                Class<?> lib = Class.forName(
                        "com.hyperdondon.glowingEntitiesLib.GlowingEntitiesLib");
                Method setM = null;
                Method unsetM = null;
                for (Method method : lib.getMethods()) {
                    if (setM == null && method.getName().equals("setGlowing")
                            && method.getParameterCount() == 3) {
                        Class<?>[] p = method.getParameterTypes();
                        if (p[0].isAssignableFrom(Entity.class)
                                && p[1].isAssignableFrom(Player.class)
                                && (p[2].isAssignableFrom(NamedTextColor.class)
                                        || p[2].getName().equals("org.bukkit.ChatColor"))) {
                            setM = method;
                        }
                    } else if (unsetM == null && method.getName().equals("unsetGlowing")
                            && method.getParameterCount() == 2) {
                        Class<?>[] p = method.getParameterTypes();
                        if (p[0].isAssignableFrom(Entity.class)
                                && p[1].isAssignableFrom(Player.class)) {
                            unsetM = method;
                        }
                    }
                }
                if (setM == null) {
                    for (Method method : lib.getMethods()) {
                        if (method.getName().equals("setGlowing")
                                && method.getParameterCount() == 3) {
                            setM = method;
                            break;
                        }
                    }
                }
                if (unsetM == null) {
                    for (Method method : lib.getMethods()) {
                        if (method.getName().equals("unsetGlowing")
                                && method.getParameterCount() == 2) {
                            unsetM = method;
                            break;
                        }
                    }
                }
                boolean needsInstance = (setM != null && !Modifier.isStatic(setM.getModifiers()))
                        || (unsetM != null && !Modifier.isStatic(unsetM.getModifiers()));
                if (needsInstance) {
                    cachedReceiver = lib.getDeclaredConstructor().newInstance();
                }
                cachedSetMethod = setM;
                cachedUnsetMethod = unsetM;
            } catch (ReflectiveOperationException ex) {
                if (Bukkit.getServer() != null) {
                    Bukkit.getLogger().warning("[BlissMP] GlowingEntitiesLib not "
                            + "available (" + ex.getClass().getSimpleName()
                            + "); per-viewer glow disabled.");
                }
            } finally {
                resolved = true;
            }
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object adaptColor(NamedTextColor color, Class<?> targetType) {
        if (color == null || targetType == null || targetType.isInstance(color)) {
            return color;
        }
        if (targetType.isEnum()) {
            String enumName = color.toString().toUpperCase(Locale.ROOT);
            return Enum.valueOf((Class<? extends Enum>) targetType, enumName);
        }
        return color;
    }

    /** Skript: {@code GlowingEntitiesLib.setGlowing(entity, player, color)}. */
    public static void setGlowing(Entity entity, Player viewer,
                                  NamedTextColor color) {
        ensureResolved();
        Method method = cachedSetMethod;
        if (method == null) {
            return;
        }
        try {
            Object recv = Modifier.isStatic(method.getModifiers()) ? null : cachedReceiver;
            Object adapted = adaptColor(color, method.getParameterTypes()[2]);
            method.invoke(recv, entity, viewer, adapted);
        } catch (ReflectiveOperationException | IllegalArgumentException ignored) {
            // external library mismatch — degrade silently
        }
    }

    /** Skript: {@code GlowingEntitiesLib.unsetGlowing(entity, viewer)}. */
    public static void unsetGlowing(Entity entity, Player viewer) {
        ensureResolved();
        Method method = cachedUnsetMethod;
        if (method == null) {
            return;
        }
        try {
            Object recv = Modifier.isStatic(method.getModifiers()) ? null : cachedReceiver;
            method.invoke(recv, entity, viewer);
        } catch (ReflectiveOperationException | IllegalArgumentException ignored) {
            // external library mismatch — degrade silently
        }
    }
}
