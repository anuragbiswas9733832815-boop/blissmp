package com.blissmp.hooks;

import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.UUID;

/**
 * Config-driven cooldown scaling / blocking rules converted from
 * {@code Dev/Blissconfig.sk} ({@code bcfgKeyOf}, {@code bcfgScale},
 * {@code bcfgBlocked}, {@code bcfgAbilBlocked}, {@code bcfgPlayer}) and the
 * Hotbar-Vow hook ({@code hvScaleCd}) from {@code Mythical/Vows.sk}.
 *
 * <p>{@code Mythical/Vows.sk} is referenced by {@code functions.sk} but is not
 * present in this repository, so the hotbar-vow scale hook defaults to the
 * identity function — exactly the behaviour the shipped scripts exhibit without
 * that file. The hook stays pluggable so the vow feature can be registered if
 * the missing source ever appears.</p>
 */
public final class ConfigTuning {

    /** Hotbar-vow cooldown scaling hook (identity while Vows.sk is absent). */
    @FunctionalInterface
    public interface HotbarScale {
        double scale(String cooldown, Player player, double value);
    }

    private static HotbarScale hotbarScale = (cooldown, player, value) -> value;

    private ConfigTuning() {
    }

    private static double asDouble(Object value) {
        return value instanceof Number n ? n.doubleValue() : 0;
    }

    // ------------------------------------------------------------------
    // bcfgKeyOf
    // ------------------------------------------------------------------

    /** Skript: {@code bcfgKeyOf(cooldown)}. */
    public static String keyOf(String cooldown) {
        String[] parts = cooldown.split("::");
        String a = parts.length > 0 ? parts[0] : "";
        if (a.equals("Awk") && parts.length > 1) {
            a = parts[1];
        }
        if (a.equals("CampfireActive")) {
            return "Campfire";
        }
        return a;
    }

    // ------------------------------------------------------------------
    // bcfgScale
    // ------------------------------------------------------------------

    /** Skript: {@code bcfgScale(cooldown, ms)}. */
    public static double scale(String cooldown, double ms) {
        if (ms <= 0) {
            return ms;
        }
        String[] first = cooldown.split("::");
        if (first[0].startsWith("CampfireActive")) {
            return ms;
        }
        if (first[0].equals("Disabled") || first[0].equals("Autoenchanting")) {
            return ms;
        }
        String a = keyOf(cooldown);
        double m = 1;
        Object cd = Vars.get("bliss::cfg::cd::" + a);
        if (cd != null) {
            m = m * asDouble(cd) / 100.0;
        }
        Object global = Vars.get("bliss::cfg::globalcd");
        if (global != null) {
            m = m * asDouble(global) / 100.0;
        }
        return Math.floor(ms * m);
    }

    // ------------------------------------------------------------------
    // bcfgBlocked
    // ------------------------------------------------------------------

    /** Skript: {@code bcfgAbilBlocked(abil)}. */
    public static boolean abilityBlocked(String abil) {
        Object off = Vars.get("bliss::cfg::off::" + abil);
        if (Boolean.TRUE.equals(off) || "true".equalsIgnoreCase(String.valueOf(off))) {
            return true;
        }
        Object gem = Vars.getTemp("-bcfg::gemof::" + abil);
        if (gem == null) {
            gem = Vars.getTemp("bcfg::gemof::" + abil);
        }
        if (gem != null) {
            Object gemOff = Vars.get("bliss::cfg::gemoff::" + gem);
            if (Boolean.TRUE.equals(gemOff) || "true".equalsIgnoreCase(String.valueOf(gemOff))) {
                return true;
            }
        }
        return false;
    }

    /** Skript: {@code bcfgPlayer(id)}. */
    public static Player playerById(String id) {
        if (id != null && id.length() == 36) {
            try {
                return Bukkit.getPlayer(UUID.fromString(id));
            } catch (IllegalArgumentException ex) {
                return null;
            }
        }
        return null;
    }

    /** Skript: {@code isHoldingFireGemVow(p)} (Fire_BindingVow.sk). */
    public static boolean isHoldingFireGemVow(Player p) {
        if ("VowGem".equals(Bliss.getGem(p.getInventory().getItemInOffHand()))) {
            return true;
        }
        return "VowGem".equals(Bliss.getGem(p.getInventory().getItemInMainHand()));
    }

    /** Skript: {@code bcfgBlocked(cooldown)}. */
    public static boolean blocked(String cooldown) {
        String a = keyOf(cooldown);
        if (a.equals("Fireball")) {
            String[] parts = cooldown.split("::");
            if (parts.length > 1) {
                Player p = playerById(parts[1]);
                if (p != null && isHoldingFireGemVow(p)) {
                    Object vowOff = Vars.get("bliss::cfg::vow::off");
                    if (Boolean.TRUE.equals(vowOff)
                            || "true".equalsIgnoreCase(String.valueOf(vowOff))) {
                        return true;
                    }
                    return false;
                }
            }
        }
        return abilityBlocked(a);
    }

    // ------------------------------------------------------------------
    // hvScaleCd (Hotbar Vow — Mythical/Vows.sk is not shipped in this repo)
    // ------------------------------------------------------------------

    /** Skript: {@code hvScaleCd(cooldown, player, value)}. */
    public static double hotbarCooldownScale(String cooldown, Player player, double value) {
        return hotbarScale.scale(cooldown, player, value);
    }

    // ------------------------------------------------------------------
    // player(%text%, true) — resolve a player from a uuid/name string
    // ------------------------------------------------------------------

    /** Skript: {@code player({_uuidText}, true)}. */
    public static Player resolve(String id) {
        if (id == null || id.isEmpty()) {
            return null;
        }
        if (id.length() == 36) {
            try {
                UUID uuid = UUID.fromString(id);
                Player online = Bukkit.getPlayer(uuid);
                if (online != null) {
                    return online;
                }
            } catch (IllegalArgumentException ignored) {
                // fall through to name lookup
            }
        }
        return Bukkit.getPlayerExact(id);
    }

    /** Marker registrar kept for feature wiring symmetry. */
    public static void registerHotbarScale(HotbarScale impl) {
        hotbarScale = impl;
    }
}
