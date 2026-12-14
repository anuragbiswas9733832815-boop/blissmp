package com.blissmp.features.particles;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.features.gems.speed.SpeedGemFeature;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Conversion of {@code Particles/beams.sk} — the Flux Energy Beam particle,
 * wave, spiral, and damage engine.
 *
 * <p>Exposes all 66 Skript functions as {@code public static} helpers for
 * {@code FluxFeature} and runs the 1-tick {@code EnergyBeam100Wave} slash
 * animator while enabled.</p>
 */
public final class BeamsFeature implements Feature {

    private static final Color FLUX_CYAN = Color.fromRGB(94, 215, 255);
    private static final Color WHITE = Color.fromRGB(255, 255, 255);
    private static final Particle.DustTransition DUST_TRANS_1 =
            new Particle.DustTransition(FLUX_CYAN, WHITE, 1.0f);
    private static final Particle.DustTransition DUST_TRANS_1_5 =
            new Particle.DustTransition(FLUX_CYAN, WHITE, 1.5f);
    private static final Particle.DustTransition DUST_TRANS_2_5 =
            new Particle.DustTransition(FLUX_CYAN, WHITE, 2.5f);
    private static final Particle.DustTransition DUST_TRANS_3_5 =
            new Particle.DustTransition(FLUX_CYAN, WHITE, 3.5f);
    private static final Particle.DustTransition DUST_TRANS_4 =
            new Particle.DustTransition(FLUX_CYAN, WHITE, 4.0f);
    private static final Particle.DustOptions DUST_OPT_1_1 =
            new Particle.DustOptions(FLUX_CYAN, 1.1f);
    private static final double TINY_EXTRA = 0.000000001;

    private record WaveConfig(
            double init,
            int outer,
            int iter,
            double step,
            double aoff,
            double yoff,
            boolean rod,
            int[] sub,
            double[] d,
            Set<Integer> w
    ) {}

    private record SpiralConfig(
            double init,
            double step,
            double off,
            int iter,
            double[] d,
            Set<Integer> w,
            boolean noadv26
    ) {}

    private static final Map<String, WaveConfig> WAVE_CONFIGS = new HashMap<>();
    private static final Map<String, SpiralConfig> SPIRAL_CONFIGS = new HashMap<>();

    static {
        // on script load (lines 138-187) — {-fluxwave::*}
        registerWave("1001", 5, 25, 8, 45, 30, -90, false,
                "3|3|3|2|3|3|3|2",
                "-0.1|-0.2|-0.3|-0.2|0.1|0.2|0.3|0.2",
                "1|4|6|8");
        registerWave("10011", 6, 25, 8, 45, 30, -90, true,
                "3|3|3|2|3|3|3|2",
                "-0.1|-0.2|-0.3|-0.2|0.1|0.2|0.3|0.2",
                "1|2|3|4|5|6|7|8");
        registerWave("100111", 10, 25, 12, 45, 30, -90, true,
                "3|3|3|3|3|3|3|3",
                "-0.1|-0.2|-0.4|-0.1|0.1|0.2|0.3|0.1",
                "2|4|5|7|8");
        registerWave("1001111", 12, 25, 6, 60, -30, 90, true,
                "3|3|3|3|3|3|3|3",
                "0.1|0.2|0.3|0.1|-0.1|-0.3|-0.4|-0.2",
                "1|2|3|4|5|6|7|8");
        registerWave("10011111", 14, 40, 10, 45, -30, -90, true,
                "4|4|4|4|4|4|4|4",
                "0.1|0.2|0.3|0.1|-0.1|-0.3|-0.3|-0.2",
                "1|2|3|4|5|6|7|8");

        // on script load (lines 1735-1838) — {-fluxbeam::*}
        String dStdA = "-0.06|-0.07|-0.08|-0.09|-0.1|-0.11|-0.12|-0.13|-0.1|-0.08|-0.06|-0.04|-0.03|0.05|0.06|0.07|0.08|0.09|0.1|0.11|0.12|0.1|0.08|0.06|0.04|0.02";
        String dStdB = "-0.05|-0.06|-0.07|-0.08|-0.09|-0.1|-0.11|-0.14|-0.1|-0.08|-0.06|-0.04|-0.03|0.05|0.06|0.07|0.08|0.09|0.1|0.11|0.12|0.1|0.08|0.06|0.04|0.02";
        String dRev  = "0.05|0.06|0.07|0.08|0.09|0.1|0.11|0.12|0.1|0.08|0.06|0.04|0.02|-0.06|-0.07|-0.08|-0.09|-0.1|-0.11|-0.12|-0.13|-0.1|-0.08|-0.06|-0.04|-0.03";
        String dShort = "-0.06|-0.07|-0.08|-0.09|-0.1|-0.11|-0.12|-0.13|-0.1|-0.08|-0.06|-0.04|-0.03|0.05|0.06|0.07|0.08|0.09|0.1|0.11|0.12|0.1|0.08|0.06|0.04";
        String d5102 = "0.09|0.1|0.11|0.12|0.1|0.08|0.06|0.04|0.02|-0.06|-0.07|-0.08|-0.09|-0.1|-0.11|-0.12|-0.13|-0.1|-0.08|-0.06|-0.04|-0.03|0.05|0.06|0.07|0.08";
        String d5112 = "-0.1|-0.08|-0.06|-0.04|-0.03|0.05|0.06|0.07|0.08|0.09|0.1|0.11|0.12|0.1|0.08|0.06|0.04|0.02|-0.06|-0.07|-0.08|-0.09|-0.1|-0.11|-0.12|-0.13";
        String wStd = "9|13|15|19|21|25";
        String wRev = "2|6|8|12|22|26";

        registerSpiral("500", 1.7, 220, 120, 2, dStdA, wStd, false);
        registerSpiral("501", 1.5, 20, 240, 2, dStdB, wStd, false);
        registerSpiral("502", 1.5, 20, 60, 2, dStdB, wStd, false);
        registerSpiral("503", 1.5, 220, 120, 2, dRev, wRev, false);
        registerSpiral("504", 1.7, 220, 300, 2, dStdA, wStd, false);
        registerSpiral("505", 2.5, 220, 120, 2, dStdA, wStd, false);
        registerSpiral("506", 2.5, 20, 240, 2, dStdB, wStd, false);
        registerSpiral("507", 2.5, 20, 60, 2, dStdB, wStd, false);
        registerSpiral("508", 2.5, 220, 120, 2, dRev, wRev, false);
        registerSpiral("509", 2.5, 220, 300, 2, dShort, wStd, true);
        registerSpiral("510", 8, 60, 30, 6, dStdA, wStd, false);
        registerSpiral("511", 11, 45, 30, 8, dStdA, wStd, false);
        registerSpiral("512", 14, 60, 30, 6, dStdA, wStd, false);
        registerSpiral("513", 5, 60, 30, 6, dShort, wStd, false);
        registerSpiral("5102", 9, 60, 30, 6, d5102, "2|4|8|18|22|24", false);
        registerSpiral("5112", 11, 45, 30, 8, d5112, "1|5|7|11|13|17", false);
        registerSpiral("5132", 5, 45, 30, 8, d5112, "1|5|7|11|13|17", false);
    }

    private static void registerWave(String id, double init, int outer, int iter,
                                     double step, double aoff, double yoff,
                                     boolean rod, String subStr, String dStr, String wStr) {
        List<Double> subList = fluxNums(subStr);
        int[] sub = new int[subList.size()];
        for (int i = 0; i < subList.size(); i++) {
            sub[i] = subList.get(i).intValue();
        }
        List<Double> dList = fluxNums(dStr);
        double[] d = new double[dList.size()];
        for (int i = 0; i < dList.size(); i++) {
            d[i] = dList.get(i);
        }
        Set<Integer> w = new HashSet<>();
        for (Double val : fluxNums(wStr)) {
            w.add(val.intValue());
        }
        WAVE_CONFIGS.put(id, new WaveConfig(init, outer, iter, step, aoff, yoff, rod, sub, d, w));
    }

    private static void registerSpiral(String id, double init, double step, double off,
                                       int iter, String dStr, String wStr, boolean noadv26) {
        List<Double> dList = fluxNums(dStr);
        double[] d = new double[dList.size()];
        for (int i = 0; i < dList.size(); i++) {
            d[i] = dList.get(i);
        }
        Set<Integer> w = new HashSet<>();
        for (Double val : fluxNums(wStr)) {
            w.add(val.intValue());
        }
        SPIRAL_CONFIGS.put(id, new SpiralConfig(init, step, off, iter, d, w, noadv26));
    }

    private static BlissMP plugin;
    private static BukkitTask waveAnimatorTask;
    private static int session = 0;

    @Override
    public String name() {
        return "Particles/beams.sk";
    }

    @Override
    public void enable(BlissMP instance) {
        plugin = instance;
        session++;
        waveAnimatorTask = Bukkit.getScheduler().runTaskTimer(
                plugin, BeamsFeature::tickEnergyBeam100Waves, 1L, 1L);
    }

    @Override
    public void disable() {
        session++;
        if (waveAnimatorTask != null) {
            waveAnimatorTask.cancel();
            waveAnimatorTask = null;
        }
        plugin = null;
    }

    // ------------------------------------------------------------------
    // Shared helpers
    // ------------------------------------------------------------------

    private static void later(long ticks, int sid, Runnable task) {
        if (plugin == null || !plugin.isEnabled() || session != sid) {
            return;
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (session == sid && plugin != null && plugin.isEnabled()) {
                task.run();
            }
        }, ticks);
    }

    private static boolean isTrusted(Player p, Entity target) {
        return target instanceof Player other && Bliss.isTrusted(p, other);
    }

    private static Location inFront(Location base, double metres) {
        return base.clone().add(base.getDirection().multiply(metres));
    }

    private static List<Entity> entitiesInRadius(Location center, double radius) {
        World world = center.getWorld();
        if (world == null) {
            return List.of();
        }
        double r2 = radius * radius;
        List<Entity> out = new ArrayList<>();
        for (Entity e : world.getNearbyEntities(center, radius, radius, radius)) {
            if (e.getLocation().distanceSquared(center) <= r2) {
                out.add(e);
            }
        }
        return out;
    }

    private static List<LivingEntity> livingInRadius(Location center, double radius) {
        World world = center.getWorld();
        if (world == null) {
            return List.of();
        }
        double r2 = radius * radius;
        List<LivingEntity> out = new ArrayList<>();
        for (Entity e : world.getNearbyEntities(center, radius, radius, radius)) {
            if (e instanceof LivingEntity living
                    && e.getLocation().distanceSquared(center) <= r2) {
                out.add(living);
            }
        }
        return out;
    }

    private static List<Player> playersInRadius(Location center, double radius) {
        World world = center.getWorld();
        if (world == null) {
            return List.of();
        }
        double r2 = radius * radius;
        List<Player> out = new ArrayList<>();
        for (Player pl : world.getPlayers()) {
            if (pl.getLocation().distanceSquared(center) <= r2) {
                out.add(pl);
            }
        }
        return out;
    }

    private static void drawEndRod(Location at, int count, double ox, double oy, double oz, double extra) {
        World w = at.getWorld();
        if (w != null) {
            w.spawnParticle(Particle.END_ROD, at, count, ox, oy, oz, extra, null, true);
        }
    }

    private static void drawSonicBoom(Location at, int count) {
        World w = at.getWorld();
        if (w != null) {
            w.spawnParticle(Particle.SONIC_BOOM, at, count, 0, 0, 0, TINY_EXTRA, null, true);
        }
    }

    private static void drawDustTrans(Location at, int count, double ox, double oy, double oz,
                                      Particle.DustTransition transition) {
        World w = at.getWorld();
        if (w != null) {
            w.spawnParticle(Particle.DUST_COLOR_TRANSITION, at, count, ox, oy, oz,
                    TINY_EXTRA, transition, true);
        }
    }

    private static void drawDust(Location at, int count, double ox, double oy, double oz,
                                 Particle.DustOptions options) {
        World w = at.getWorld();
        if (w != null) {
            w.spawnParticle(Particle.DUST, at, count, ox, oy, oz, 0, options, true);
        }
    }

    /** Remaining durability (Skript {@code durability of item}), or {@code null} if not damageable. */
    private static Integer getRemainingDurability(ItemStack item) {
        if (item == null || item.getType().isAir()) {
            return null;
        }
        int max = item.getType().getMaxDurability();
        if (max <= 0) {
            return null;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta instanceof Damageable dmg) {
            return max - dmg.getDamage();
        }
        return null;
    }

    /** Sets remaining durability (Skript {@code set durability of item to target}). */
    private static void setRemainingDurability(ItemStack item, int targetRemaining) {
        if (item == null || item.getType().isAir()) {
            return;
        }
        int max = item.getType().getMaxDurability();
        if (max <= 0) {
            return;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta instanceof Damageable dmg) {
            int newDamage = Math.max(0, Math.min(max, max - targetRemaining));
            dmg.setDamage(newDamage);
            item.setItemMeta(meta);
        }
    }

    /**
     * Faithful port of the Skript armor-durability lines in {@code energyboom609},
     * {@code 607}, {@code BeamImpact}, {@code 654}, {@code 65444}, {@code 659},
     * {@code 314dmg}, {@code 3144dmg}, {@code 31444dmg}:
     * each slot is set to {@code durability of helmet - {-dura}} (so chestplate,
     * leggings, and boots read helmet's updated remaining durability).
     */
    private static void applyHelmetBasedArmorDurability(Entity target,
                                                        Double dHelm, Double dChest,
                                                        Double dLegs, Double dBoots) {
        if (!(target instanceof LivingEntity living)) {
            return;
        }
        EntityEquipment eq = living.getEquipment();
        if (eq == null) {
            return;
        }
        if (dHelm != null) {
            ItemStack helm = eq.getHelmet();
            Integer rem = getRemainingDurability(helm);
            if (rem != null) {
                setRemainingDurability(helm, (int) Math.round(rem - dHelm));
                eq.setHelmet(helm);
            }
        }
        if (dChest != null) {
            Integer helmRem = getRemainingDurability(eq.getHelmet());
            ItemStack chest = eq.getChestplate();
            if (helmRem != null && chest != null && !chest.getType().isAir()) {
                setRemainingDurability(chest, (int) Math.round(helmRem - dChest));
                eq.setChestplate(chest);
            }
        }
        if (dLegs != null) {
            Integer helmRem = getRemainingDurability(eq.getHelmet());
            ItemStack legs = eq.getLeggings();
            if (helmRem != null && legs != null && !legs.getType().isAir()) {
                setRemainingDurability(legs, (int) Math.round(helmRem - dLegs));
                eq.setLeggings(legs);
            }
        }
        if (dBoots != null) {
            Integer helmRem = getRemainingDurability(eq.getHelmet());
            ItemStack boots = eq.getBoots();
            if (helmRem != null && boots != null && !boots.getType().isAir()) {
                setRemainingDurability(boots, (int) Math.round(helmRem - dBoots));
                eq.setBoots(boots);
            }
        }
    }

    private static void applyTempDura(Entity target) {
        Object raw = Vars.getTemp("-dura");
        if (!(raw instanceof Number n)) {
            return;
        }
        double d = n.doubleValue();
        applyHelmetBasedArmorDurability(target, d, d, d, d);
    }

    private static boolean listContains(String listPath, String value) {
        List<Object> list = Vars.getList(listPath);
        if (list == null) {
            return false;
        }
        for (Object o : list) {
            if (value.equals(String.valueOf(o))) {
                return true;
            }
        }
        return false;
    }

    private static void listAdd(String listPath, Object value) {
        List<Object> list = Vars.mutableList(Vars.getList(listPath));
        list.add(value);
        Vars.set(listPath, list);
    }

    private static void listRemove(String listPath, String value) {
        List<Object> list = Vars.mutableList(Vars.getList(listPath));
        boolean changed = list.removeIf(o -> value.equals(String.valueOf(o)));
        if (changed) {
            if (list.isEmpty()) {
                Vars.delete(listPath);
            } else {
                Vars.set(listPath, list);
            }
        }
    }

    private static boolean isShootingBeam(Player p) {
        return Boolean.TRUE.equals(Vars.get("fluxShootingBeam." + p.getUniqueId()));
    }

    private static void scanEntitiesWithDura(Location center, Player p, Set<UUID> dontDmgAgain) {
        for (Entity e : entitiesInRadius(center, 3.0)) {
            if (e.equals(p)) {
                continue;
            }
            if (dontDmgAgain.contains(e.getUniqueId())) {
                continue;
            }
            if (!isTrusted(p, e)) {
                dontDmgAgain.add(e.getUniqueId());
                Vars.setTemp("-fluxKiller", p);
                fluxBeamDamage(p, e);
                applyTempDura(e);
            } else {
                fluxBeamDamage(p, e);
            }
        }
    }

    private static void scanLivingBasic(Location center, Player p, Set<UUID> dontDmgAgain) {
        for (LivingEntity e : livingInRadius(center, 3.0)) {
            if (e.equals(p)) {
                continue;
            }
            if (dontDmgAgain.contains(e.getUniqueId())) {
                continue;
            }
            dontDmgAgain.add(e.getUniqueId());
            Vars.setTemp("-fluxKiller", p);
            fluxBeamDamage(p, e);
        }
    }

    // ------------------------------------------------------------------
    // Core functions (beams.sk:2-136)
    // ------------------------------------------------------------------

    /** Skript: {@code fluxNums(s: text) :: numbers}. */
    public static List<Double> fluxNums(String s) {
        List<Double> out = new ArrayList<>();
        if (s == null || s.isEmpty()) {
            return out;
        }
        for (String part : s.split("\\|")) {
            try {
                out.add(Double.parseDouble(part.trim()));
            } catch (NumberFormatException ignored) {
                // Skript ignores non-numeric entries when adding parsed number
            }
        }
        return out;
    }

    /** Skript: {@code FluxBeamRepairArmor(v: player, amt: number)}. */
    public static void fluxBeamRepairArmor(Player v, double amt) {
        if (v == null) {
            return;
        }
        int delta = (int) Math.round(amt);
        ItemStack helm = v.getInventory().getHelmet();
        if (helm != null && !helm.getType().isAir()) {
            Integer rem = getRemainingDurability(helm);
            if (rem != null) {
                setRemainingDurability(helm, rem + delta);
                v.getInventory().setHelmet(helm);
            }
        }
        ItemStack chest = v.getInventory().getChestplate();
        if (chest != null && !chest.getType().isAir()) {
            Integer rem = getRemainingDurability(chest);
            if (rem != null) {
                setRemainingDurability(chest, rem + delta);
                v.getInventory().setChestplate(chest);
            }
        }
        ItemStack legs = v.getInventory().getLeggings();
        if (legs != null && !legs.getType().isAir()) {
            Integer rem = getRemainingDurability(legs);
            if (rem != null) {
                setRemainingDurability(legs, rem + delta);
                v.getInventory().setLeggings(legs);
            }
        }
        ItemStack boots = v.getInventory().getBoots();
        if (boots != null && !boots.getType().isAir()) {
            Integer rem = getRemainingDurability(boots);
            if (rem != null) {
                setRemainingDurability(boots, rem + delta);
                v.getInventory().setBoots(boots);
            }
        }
    }

    /** Skript: {@code FluxBeamTrueDamage(p: player, v: entity, h: number)}. */
    public static void fluxBeamTrueDamage(Player p, Entity v, double h) {
        Vars.setTemp("-fluxKiller", p);
        if (v instanceof Player vp) {
            GameMode gm = vp.getGameMode();
            if (gm == GameMode.CREATIVE || gm == GameMode.SPECTATOR) {
                return;
            }
            vp.setNoDamageTicks(0);
            vp.damage(h * 2.0);
            return;
        }
        if (!(v instanceof LivingEntity living)) {
            return;
        }
        living.setNoDamageTicks(0);
        living.damage(0.002);
        if (living.isDead()) {
            return;
        }
        double hpHearts = living.getHealth() / 2.0;
        if (hpHearts <= h) {
            EntityEquipment eq = living.getEquipment();
            ItemStack main = eq != null ? eq.getItemInMainHand() : null;
            ItemStack off = eq != null ? eq.getItemInOffHand() : null;
            boolean hasTotem = (main != null && main.getType() == Material.TOTEM_OF_UNDYING)
                    || (off != null && off.getType() == Material.TOTEM_OF_UNDYING);
            if (hasTotem) {
                living.damage(151515.0 * 2.0);
            } else {
                living.setHealth(0.0);
            }
        } else {
            living.setHealth(Math.max(0.0, (hpHearts - h) * 2.0));
        }
    }

    /** Skript: {@code FluxBeam200ArmorDamage(v: entity)}. */
    public static void fluxBeam200ArmorDamage(Entity v) {
        if (!(v instanceof LivingEntity living)) {
            return;
        }
        EntityEquipment eq = living.getEquipment();
        if (eq == null) {
            return;
        }
        ItemStack helm = eq.getHelmet();
        if (helm != null && !helm.getType().isAir() && helm.getType().getMaxDurability() > 0) {
            Integer dur = getRemainingDurability(helm);
            if (dur != null) {
                if (dur <= 480) {
                    eq.setHelmet(null);
                } else {
                    setRemainingDurability(helm, dur - 480);
                    eq.setHelmet(helm);
                }
            }
        }
        ItemStack chest = eq.getChestplate();
        if (chest != null && !chest.getType().isAir() && chest.getType().getMaxDurability() > 0) {
            Integer dur = getRemainingDurability(chest);
            if (dur != null) {
                if (dur <= 480) {
                    eq.setChestplate(null);
                } else {
                    setRemainingDurability(chest, dur - 480);
                    eq.setChestplate(chest);
                }
            }
        }
        ItemStack legs = eq.getLeggings();
        if (legs != null && !legs.getType().isAir() && legs.getType().getMaxDurability() > 0) {
            Integer dur = getRemainingDurability(legs);
            if (dur != null) {
                if (dur <= 480) {
                    eq.setLeggings(null);
                } else {
                    setRemainingDurability(legs, dur - 480);
                    eq.setLeggings(legs);
                }
            }
        }
        ItemStack boots = eq.getBoots();
        if (boots != null && !boots.getType().isAir() && boots.getType().getMaxDurability() > 0) {
            Integer dur = getRemainingDurability(boots);
            if (dur != null) {
                if (dur <= 480) {
                    eq.setBoots(null);
                } else {
                    setRemainingDurability(boots, dur - 480);
                    eq.setBoots(boots);
                }
            }
        }
    }

    /** Skript: {@code FluxBeam200WaveDamage(p: player, v: entity)}. */
    public static void fluxBeam200WaveDamage(Player p, Entity v) {
        if (!(v instanceof LivingEntity)) {
            return;
        }
        if (v.equals(p)) {
            return;
        }
        if (isTrusted(p, v)) {
            return;
        }
        if (v instanceof Player vp) {
            GameMode gm = vp.getGameMode();
            if (gm == GameMode.CREATIVE || gm == GameMode.SPECTATOR) {
                return;
            }
        }
        Vars.setTemp("-fluxKiller", p);
        fluxBeamTrueDamage(p, v, 8.0);
        fluxBeam200ArmorDamage(v);
    }

    /** Skript: {@code FluxBeamDamage(p: player, v: entity)}. */
    public static void fluxBeamDamage(Player p, Entity v) {
        if (!(v instanceof LivingEntity)) {
            return;
        }
        if (v.equals(p)) {
            return;
        }
        String pUUID = p.getUniqueId().toString();
        String vUUID = v.getUniqueId().toString();
        if ("100".equals(Vars.getString("fluxBandMode::" + pUUID))) {
            if (!Boolean.TRUE.equals(Vars.get("fluxDmgOpen::" + pUUID))) {
                return;
            }
            String hitKey = "fluxDmgHit::" + pUUID + "::*";
            if (listContains(hitKey, vUUID)) {
                return;
            }
            listAdd(hitKey, vUUID);
        }
        double k = Vars.getDouble("fluxKineticDMG::" + pUUID, 0.0);
        double h;
        if (k <= 0) {
            h = 3.0;
        } else if (k < 5) {
            h = 3.5;
        } else if (k < 11) {
            h = 4.0;
        } else if (k < 20) {
            h = 4.5;
        } else if (k < 41) {
            h = 5.0;
        } else if (k < 56) {
            h = 5.5;
        } else if (k < 65) {
            h = 6.0;
        } else if (k < 76) {
            h = 6.5;
        } else if (k < 85) {
            h = 7.0;
        } else if (k < 200) {
            h = 7.5;
        } else {
            h = 8.0;
        }

        if (isTrusted(p, v)) {
            if (k <= 100.1 && v instanceof Player vp) {
                fluxBeamRepairArmor(vp, k + 44.0);
            }
            return;
        }

        if (v instanceof Player) {
            String beamHitKey = "fluxBeamHit::" + pUUID + "::*";
            if (listContains(beamHitKey, vUUID)) {
                return;
            }
            listAdd(beamHitKey, vUUID);
        }

        fluxBeamTrueDamage(p, v, h);
    }

    // ------------------------------------------------------------------
    // fluxBeamWave & energyboom1001* (beams.sk:189-256)
    // ------------------------------------------------------------------

    /** Skript: {@code fluxBeamWave(loc: location, p: player, id: text)}. */
    public static void fluxBeamWave(Location loc, Player p, String id) {
        WaveConfig cfg = WAVE_CONFIGS.get(id);
        if (cfg == null || loc == null || p == null) {
            return;
        }
        final Location origin = loc.clone();
        final String pUUID = p.getUniqueId().toString();
        final Vector dir = inFront(origin, 1.0).toVector().subtract(origin.toVector());
        final Set<UUID> waveHit = new HashSet<>();
        final double[] fluxn = {1.0};
        final double[] superfkux = {cfg.init()};
        final int[] outerIdx = {0};
        final int[] sIdx = {0}; // 0..7 representing s = 1..8
        final int sid = session;

        final Runnable[] step = new Runnable[1];
        step[0] = () -> {
            while (outerIdx[0] < cfg.outer()) {
                int s = sIdx[0] + 1; // 1..8
                int subCount = cfg.sub()[s - 1];
                double dVal = cfg.d()[s - 1];
                for (int subI = 0; subI < subCount; subI++) {
                    Location fluxloc = inFront(origin, fluxn[0]);
                    for (int k = 1; k <= cfg.iter(); k++) {
                        double angle = (k * cfg.step()) + cfg.aoff();
                        Vector v = SpeedGemFeature.sphericalV(
                                superfkux[0], fluxloc.getYaw() + cfg.yoff(), angle);
                        Location pt = fluxloc.clone().add(v);
                        if (cfg.rod()) {
                            drawEndRod(pt, 1, 0, 0, 0, TINY_EXTRA);
                        } else {
                            drawSonicBoom(pt, 3);
                        }
                    }
                    if (!cfg.rod()) {
                        double scanR = Math.max(0.0, superfkux[0] + 2.0);
                        for (LivingEntity e : livingInRadius(fluxloc, scanR)) {
                            if (e.equals(p)) {
                                continue;
                            }
                            Vector rel = e.getLocation().toVector().subtract(origin.toVector());
                            double fwd = rel.dot(dir);
                            double len = rel.length();
                            double perp = Math.sqrt(Math.max(0.0, (len * len) - (fwd * fwd)));
                            if (fwd >= fluxn[0] - 0.3 && fwd <= fluxn[0] && perp <= superfkux[0]) {
                                if (waveHit.add(e.getUniqueId())) {
                                    if ("1001".equals(id)
                                            && Boolean.TRUE.equals(Vars.getTemp("-flux200WaveActive::" + pUUID))) {
                                        fluxBeam200WaveDamage(p, e);
                                    } else {
                                        fluxBeamDamage(p, e);
                                    }
                                }
                            }
                        }
                    }
                    fluxn[0] += 0.3;
                    superfkux[0] += dVal;
                }
                sIdx[0]++;
                if (sIdx[0] >= 8) {
                    sIdx[0] = 0;
                    outerIdx[0]++;
                }
                if (cfg.w().contains(s)) {
                    later(1L, sid, step[0]);
                    return;
                }
            }
        };
        step[0].run();
    }

    public static void energyboom1001(Location loc, Player p) {
        fluxBeamWave(loc, p, "1001");
    }

    public static void energyboom10011(Location loc, Player p) {
        fluxBeamWave(loc, p, "10011");
    }

    public static void energyboom100111(Location loc, Player p) {
        fluxBeamWave(loc, p, "100111");
    }

    public static void energyboom1001111(Location loc, Player p) {
        fluxBeamWave(loc, p, "1001111");
    }

    public static void energyboom10011111(Location loc, Player p) {
        fluxBeamWave(loc, p, "10011111");
    }

    // ------------------------------------------------------------------
    // energyboom312 / 313 / BeamImpact200 (beams.sk:257-296)
    // ------------------------------------------------------------------

    /** Skript: {@code energyboom312(loc: location, p: player)}. */
    public static void energyboom312(Location loc, Player p) {
        if (loc == null) {
            return;
        }
        final Location origin = loc.clone();
        final double[] fluxn = {1.0};
        final int[] i = {0};
        final int sid = session;
        final Runnable[] step = new Runnable[1];
        step[0] = () -> {
            if (i[0] >= 120) {
                return;
            }
            Location fluxloc = inFront(origin, fluxn[0]);
            drawDustTrans(fluxloc, 40, 2, 2, 2, DUST_TRANS_4);
            fluxn[0] += 1.1;
            i[0]++;
            if (i[0] < 120) {
                later(1L, sid, step[0]);
            }
        };
        step[0].run();
    }

    /** Skript: {@code energyboom313(loc: location, p: player)}. */
    public static void energyboom313(Location loc, Player p) {
        if (loc == null) {
            return;
        }
        double fluxn = 1.0;
        for (int i = 0; i < 440; i++) {
            Location fluxloc = inFront(loc, fluxn);
            drawEndRod(fluxloc, 3, 0, 0, 0, 0.03);
            fluxn += 0.3;
        }
    }

    /** Skript: {@code BeamImpact200(loc: location, p: player)}. */
    public static void beamImpact200(Location loc, Player p) {
        if (loc == null || p == null) {
            return;
        }
        Set<UUID> dontDmgAgain = new HashSet<>();
        double fluxn = 1.0;
        for (int i = 0; i < 440; i++) {
            Location fluxloc = inFront(loc, fluxn);
            fluxn += 0.3;
            for (Entity e : entitiesInRadius(fluxloc, 3.0)) {
                if (e.equals(p)) {
                    continue;
                }
                if (dontDmgAgain.contains(e.getUniqueId())) {
                    continue;
                }
                if (!isTrusted(p, e)) {
                    dontDmgAgain.add(e.getUniqueId());
                    Vars.setTemp("-fluxKiller", p);
                    fluxBeamDamage(p, e);
                } else {
                    fluxBeamDamage(p, e);
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // energyboom609 / 609999 / 607 / BeamImpact / 6077 (beams.sk:297-667)
    // ------------------------------------------------------------------

    /** Skript: {@code energyboom609(loc: location, p: player)}. */
    public static void energyboom609(Location loc, Player p) {
        if (loc == null || p == null) {
            return;
        }
        Set<UUID> dontDmgAgain = new HashSet<>();
        double fluxn = 1.0;
        double superfkux = 0.3;
        double flusyesye = 20.0;
        for (int i = 0; i < 50; i++) {
            Location fluxloc = inFront(loc, fluxn);
            flusyesye += 5.0;
            for (int k = 1; k <= 6; k++) {
                double angle = k * 60.0 + flusyesye;
                Vector v = SpeedGemFeature.sphericalV(superfkux, fluxloc.getYaw() - 90.0, angle);
                drawEndRod(fluxloc.clone().add(v), 1, 0, 0, 0, TINY_EXTRA);
            }
            fluxn += 0.8;
            superfkux += 0.01;
            scanEntitiesWithDura(fluxloc, p, dontDmgAgain);
        }
    }

    /** Skript: {@code energyboom609999(loc: location, p: player)}. */
    public static void energyboom609999(Location loc, Player p) {
        if (loc == null || p == null) {
            return;
        }
        final Location origin = loc.clone();
        final Set<UUID> dontDmgAgain = new HashSet<>();
        final double[] fluxn = {1.0};
        final double[] superfkux = {0.3};
        final double[] flusyesye = {20.0};
        final double[] deltas = {0.08, -0.05, 0.08, -0.05, 0.08, -0.05, 0.08, -0.05};
        final boolean[] scan = {true, true, true, true, true, true, true, false};
        final boolean[] waitAfter = {false, false, false, false, true, true, true, false};
        final int[] phase = {0};
        final int sid = session;

        final Runnable[] step = new Runnable[1];
        step[0] = () -> {
            while (phase[0] < 8) {
                int ph = phase[0];
                for (int i = 0; i < 6; i++) {
                    Location pl = inFront(origin, fluxn[0]);
                    flusyesye[0] += 5.0;
                    Vector lastV = new Vector();
                    for (int k = 1; k <= 8; k++) {
                        double angle = k * 45.0 + flusyesye[0];
                        lastV = SpeedGemFeature.sphericalV(superfkux[0], pl.getYaw() - 90.0, angle);
                        drawEndRod(pl.clone().add(lastV), 1, 0, 0, 0, TINY_EXTRA);
                    }
                    fluxn[0] += 0.8;
                    superfkux[0] += deltas[ph];
                    if (scan[ph]) {
                        Location scanLoc = pl.clone().add(lastV);
                        for (Player target : playersInRadius(scanLoc, 3.0)) {
                            if (target.equals(p)) {
                                continue;
                            }
                            if (dontDmgAgain.add(target.getUniqueId())) {
                                if (!isTrusted(p, target)) {
                                    String dmgKey = "-damaged::" + target.getUniqueId();
                                    Vars.setTemp(dmgKey, true);
                                    later(20L, sid, () -> Vars.deleteTemp(dmgKey));
                                }
                                fluxBeamDamage(p, target);
                            }
                        }
                    }
                }
                phase[0]++;
                if (waitAfter[ph]) {
                    later(1L, sid, step[0]);
                    return;
                }
            }
        };
        step[0].run();
    }

    /** Skript: {@code energyboom607(loc: location, p: player)}. */
    public static void energyboom607(Location loc, Player p) {
        if (loc == null || p == null) {
            return;
        }
        Set<UUID> dontDmgAgain = new HashSet<>();
        double fluxn = 1.0;
        double superfkux = 0.3;
        double flusyesye = 20.0;
        for (int i = 0; i < 80; i++) {
            Location fluxloc = inFront(loc, fluxn);
            flusyesye += 1.0;
            for (int k = 1; k <= 6; k++) {
                double angle = k * 60.0 + flusyesye;
                Vector v = SpeedGemFeature.sphericalV(superfkux, fluxloc.getYaw() - 90.0, angle);
                drawEndRod(fluxloc.clone().add(v), 1, 0.1, 0.1, 0.1, TINY_EXTRA);
            }
            fluxn += 0.2;
            superfkux += 0.03;
            scanEntitiesWithDura(fluxloc, p, dontDmgAgain);
        }
    }

    /** Skript: {@code BeamImpact(loc: location, p: player)}. */
    public static void beamImpact(Location loc, Player p) {
        if (loc == null || p == null) {
            return;
        }
        Set<UUID> dontDmgAgain = new HashSet<>();
        double fluxn = 1.0;
        for (int i = 0; i < 80; i++) {
            Location fluxloc = inFront(loc, fluxn);
            fluxn += 0.2;
            scanEntitiesWithDura(fluxloc, p, dontDmgAgain);
        }
    }

    /** Skript: {@code energyboom6077(loc: location)}. */
    public static void energyboom6077(Location loc) {
        if (loc == null) {
            return;
        }
        final Location origin = loc.clone();
        final double[] fluxn = {1.0};
        final double[] superfkux = {0.3};
        final double[] flusyesye = {20.0};
        final int sid = session;

        Runnable run20 = () -> {
            for (int i = 0; i < 20; i++) {
                Location fluxloc = inFront(origin, fluxn[0]);
                flusyesye[0] += 1.0;
                for (int k = 1; k <= 60; k++) {
                    double angle = k * 6.0 + flusyesye[0];
                    Vector v = SpeedGemFeature.sphericalV(superfkux[0], fluxloc.getYaw() - 90.0, angle);
                    drawDustTrans(fluxloc.clone().add(v), 1, 0.3, 0.3, 0.3, DUST_TRANS_1);
                }
                fluxn[0] += 0.2;
                superfkux[0] += 0.04;
            }
        };
        // 3 phases of 20 synchronously, wait 1 tick, then 4th phase of 20
        run20.run();
        run20.run();
        run20.run();
        later(1L, sid, run20);
    }

    // ------------------------------------------------------------------
    // energyboom654 / 65444 / 659 / 651 (beams.sk:668-827)
    // ------------------------------------------------------------------

    /** Skript: {@code energyboom654(loc: location, p: player)}. */
    public static void energyboom654(Location loc, Player p) {
        if (loc == null || p == null) {
            return;
        }
        Set<UUID> dontDmgAgain = new HashSet<>();
        double fluxn = 1.0;
        double superfkux = 0.3;
        double flusyesye = ThreadLocalRandom.current().nextDouble(1.0, 60.0);
        for (int i = 0; i < 25; i++) {
            Location fluxloc = inFront(loc, fluxn);
            flusyesye += 5.0;
            for (int k = 1; k <= 12; k++) {
                double angle = k * 30.0 + flusyesye;
                Vector v = SpeedGemFeature.sphericalV(superfkux, fluxloc.getYaw() - 90.0, angle);
                drawEndRod(fluxloc.clone().add(v), 1, 0, 0, 0, TINY_EXTRA);
            }
            fluxn += 0.4;
            superfkux += 0.07;
            scanEntitiesWithDura(fluxloc, p, dontDmgAgain);
        }
    }

    /** Skript: {@code energyboom65444(loc: location, p: player)}. */
    public static void energyboom65444(Location loc, Player p) {
        if (loc == null || p == null) {
            return;
        }
        Set<UUID> dontDmgAgain = new HashSet<>();
        double fluxn = 1.0;
        Location fluxloc = loc;
        double superfkux = 0.3;
        double flusyesye = ThreadLocalRandom.current().nextDouble(1.0, 60.0);
        for (int i = 0; i < 20; i++) {
            fluxloc = inFront(loc, fluxn);
            flusyesye += 5.0;
            for (int k = 1; k <= 4; k++) {
                double angle = k * 90.0 + flusyesye;
                Vector v = SpeedGemFeature.sphericalV(superfkux, fluxloc.getYaw() - 90.0, angle);
                drawEndRod(fluxloc.clone().add(v), 1, 0.1, 0.1, 0.1, TINY_EXTRA);
            }
            fluxn += 0.4;
            superfkux += 0.07;
        }
        // Faithful: entity scan runs once after the 20-iteration loop at final {_fluxloc}.
        // Trailing "wait 5 ticks; loop {_dontdmgagain::*}: add loop-value to {_dontdmgagain::*}"
        // only mutates a local variable before function exit (no observable effect).
        scanEntitiesWithDura(fluxloc, p, dontDmgAgain);
    }

    /** Skript: {@code energyboom659(loc: location, p: player)}. */
    public static void energyboom659(Location loc, Player p) {
        if (loc == null || p == null) {
            return;
        }
        Set<UUID> dontDmgAgain = new HashSet<>();
        double fluxn = 1.0;
        double superfkux = 0.3;
        double flusyesye = ThreadLocalRandom.current().nextDouble(1.0, 60.0);
        for (int i = 0; i < 20; i++) {
            Location fluxloc = inFront(loc, fluxn);
            flusyesye += 5.0;
            for (int k = 1; k <= 8; k++) {
                double angle = k * 45.0 + flusyesye;
                Vector v = SpeedGemFeature.sphericalV(superfkux, fluxloc.getYaw() - 90.0, angle);
                drawEndRod(fluxloc.clone().add(v), 1, 0.1, 0.1, 0.1, TINY_EXTRA);
            }
            fluxn += 0.4;
            superfkux += 0.07;
            scanEntitiesWithDura(fluxloc, p, dontDmgAgain);
        }
    }

    /** Skript: {@code energyboom651(loc: location, p: player)}. */
    public static void energyboom651(Location loc, Player p) {
        if (loc == null || p == null) {
            return;
        }
        Set<UUID> dontDmgAgain = new HashSet<>();
        double fluxn = 1.0;
        Location fluxloc = loc;
        double superfkux = 0.3;
        double flusyesye = ThreadLocalRandom.current().nextDouble(1.0, 60.0);
        for (int i = 0; i < 12; i++) {
            fluxloc = inFront(loc, fluxn);
            flusyesye += 5.0;
            for (int k = 1; k <= 8; k++) {
                double angle = k * 45.0 + flusyesye;
                Vector v = SpeedGemFeature.sphericalV(superfkux, fluxloc.getYaw() - 90.0, angle);
                drawEndRod(fluxloc.clone().add(v), 1, 0.1, 0.1, 0.1, TINY_EXTRA);
            }
            fluxn += 0.4;
            superfkux += 0.22;
        }
        // Faithful: entity scan runs once after loop with fixed helmet-based subtracts 20/25/25/35.
        for (Entity e : entitiesInRadius(fluxloc, 3.0)) {
            if (e.equals(p)) {
                continue;
            }
            if (dontDmgAgain.contains(e.getUniqueId())) {
                continue;
            }
            if (!isTrusted(p, e)) {
                dontDmgAgain.add(e.getUniqueId());
                Vars.setTemp("-fluxKiller", p);
                fluxBeamDamage(p, e);
                applyHelmetBasedArmorDurability(e, 20.0, 25.0, 25.0, 35.0);
            } else {
                fluxBeamDamage(p, e);
            }
        }
    }

    // ------------------------------------------------------------------
    // energyboom6544844 / 654444 / 6544 / 60999 / 6099 (beams.sk:828-1163)
    // ------------------------------------------------------------------

    private static void runThreePhaseDustRing(Location loc, double initRadius,
                                              int n1, int c1, double d1,
                                              int n2, int c2, double d2,
                                              int n3, int c3, double d3,
                                              Particle.DustTransition trans) {
        if (loc == null) {
            return;
        }
        final Location origin = loc.clone();
        final double[] fluxn = {1.0};
        final double[] superfkux = {initRadius};
        final double[] flusyesye = {20.0};
        final int sid = session;

        // Phase 1
        for (int i = 0; i < n1; i++) {
            Location fluxloc = inFront(origin, fluxn[0]);
            flusyesye[0] += 5.0;
            for (int k = 1; k <= 24; k++) {
                double angle = k * 15.0 + flusyesye[0];
                Vector v = SpeedGemFeature.sphericalV(superfkux[0], fluxloc.getYaw() - 90.0, angle);
                drawDustTrans(fluxloc.clone().add(v), c1, 0.3, 0.3, 0.3, trans);
            }
            fluxn[0] += 0.8;
            superfkux[0] += d1;
        }
        // Phase 2
        for (int i = 0; i < n2; i++) {
            Location fluxloc = inFront(origin, fluxn[0]);
            flusyesye[0] += 5.0;
            for (int k = 1; k <= 24; k++) {
                double angle = k * 15.0 + flusyesye[0];
                Vector v = SpeedGemFeature.sphericalV(superfkux[0], fluxloc.getYaw() - 90.0, angle);
                drawDustTrans(fluxloc.clone().add(v), c2, 0.3, 0.3, 0.3, trans);
            }
            fluxn[0] += 0.8;
            superfkux[0] += d2;
        }
        // wait 1 tick, then Phase 3
        later(1L, sid, () -> {
            for (int i = 0; i < n3; i++) {
                Location fluxloc = inFront(origin, fluxn[0]);
                flusyesye[0] += 5.0;
                for (int k = 1; k <= 24; k++) {
                    double angle = k * 15.0 + flusyesye[0];
                    Vector v = SpeedGemFeature.sphericalV(superfkux[0], fluxloc.getYaw() - 90.0, angle);
                    drawDustTrans(fluxloc.clone().add(v), c3, 0.3, 0.3, 0.3, trans);
                }
                fluxn[0] += 0.8;
                superfkux[0] += d3;
            }
        });
    }

    /** Skript: {@code energyboom6544844(loc: location)}. */
    public static void energyboom6544844(Location loc) {
        runThreePhaseDustRing(loc, 0.5, 2, 2, 0.2, 3, 4, 0.7, 3, 2, 0.5, DUST_TRANS_1);
    }

    /** Skript: {@code energyboom654444(loc: location)}. */
    public static void energyboom654444(Location loc) {
        runThreePhaseDustRing(loc, 0.3, 2, 2, 0.1, 3, 2, 0.4, 6, 2, 0.15, DUST_TRANS_1);
    }

    /** Skript: {@code energyboom6544(loc: location)}. */
    public static void energyboom6544(Location loc) {
        runThreePhaseDustRing(loc, 0.3, 2, 5, 0.1, 5, 5, 0.5, 7, 5, 0.15, DUST_TRANS_1_5);
    }

    /** Skript: {@code energyboom60999(loc: location)}. */
    public static void energyboom60999(Location loc) {
        if (loc == null) {
            return;
        }
        final Location origin = loc.clone();
        final double[] fluxn = {1.0};
        final double[] superfkux = {0.3};
        final double[] flusyesye = {20.0};
        final double[] deltas = {0.1, -0.03, 0.1, -0.1, 0.1, -0.03, 0.15, -0.01};
        final double[] offsets = {0.3, 0.3, 0.3, 0.3, 0.3, 0.3, 0.4, 0.3};
        final boolean[] waitAfter = {false, false, false, false, true, true, true, false};
        final int[] phase = {0};
        final int sid = session;

        final Runnable[] step = new Runnable[1];
        step[0] = () -> {
            while (phase[0] < 8) {
                int ph = phase[0];
                double off = offsets[ph];
                for (int i = 0; i < 6; i++) {
                    Location fluxloc = inFront(origin, fluxn[0]);
                    flusyesye[0] += 5.0;
                    for (int k = 1; k <= 8; k++) {
                        double angle = k * 45.0 + flusyesye[0];
                        Vector v = SpeedGemFeature.sphericalV(superfkux[0], fluxloc.getYaw() - 90.0, angle);
                        drawDustTrans(fluxloc.clone().add(v), 5, off, off, off, DUST_TRANS_1_5);
                    }
                    fluxn[0] += 0.8;
                    superfkux[0] += deltas[ph];
                }
                phase[0]++;
                if (waitAfter[ph]) {
                    later(1L, sid, step[0]);
                    return;
                }
            }
        };
        step[0].run();
    }

    /** Skript: {@code energyboom6099(loc: location)}. */
    public static void energyboom6099(Location loc) {
        if (loc == null) {
            return;
        }
        double fluxn = 1.0;
        double supervectoirvalue = 0.15;
        for (int i = 0; i < 49; i++) {
            Location fluxloc = inFront(loc, fluxn);
            supervectoirvalue += 0.01;
            for (int j = 0; j < 10; j++) {
                drawDustTrans(fluxloc, 4, supervectoirvalue, supervectoirvalue, supervectoirvalue,
                        DUST_TRANS_1_5);
            }
            fluxn += 0.8;
        }
    }

    // ------------------------------------------------------------------
    // energyboom314* / 315* (beams.sk:1164-1327)
    // ------------------------------------------------------------------

    /** Skript: {@code energyboom314dmg(loc: location, p: player)}. */
    public static void energyboom314dmg(Location loc, Player p) {
        if (loc == null || p == null) {
            return;
        }
        Set<UUID> dontDmgAgain = new HashSet<>();
        double fluxn = 1.0;
        for (int i = 0; i < 70; i++) {
            Location fluxloc = inFront(loc, fluxn);
            fluxn += 1.0;
            scanEntitiesWithDura(fluxloc, p, dontDmgAgain);
        }
    }

    /** Skript: {@code energyboom314(loc: location, p: player)}. */
    public static void energyboom314(Location loc, Player p) {
        if (loc == null) {
            return;
        }
        double fluxn = 1.0;
        for (int i = 0; i < 70; i++) {
            Location fluxloc = inFront(loc, fluxn);
            drawDustTrans(fluxloc, 40, 0.5, 0.5, 0.5, DUST_TRANS_2_5);
            fluxn += 1.0;
        }
    }

    /**
     * Skript: {@code energyboom3144dmg(loc: location, p: player)}.
     * Faithful quirk: {@code {_fluxloc}} is never reassigned inside the 80-step loop,
     * so all scans occur at {@code loc}.
     */
    public static void energyboom3144dmg(Location loc, Player p) {
        if (loc == null || p == null) {
            return;
        }
        Set<UUID> dontDmgAgain = new HashSet<>();
        for (int i = 0; i < 80; i++) {
            scanEntitiesWithDura(loc, p, dontDmgAgain);
        }
    }

    /** Skript: {@code energyboom3144(loc: location, p: player)}. */
    public static void energyboom3144(Location loc, Player p) {
        if (loc == null) {
            return;
        }
        double fluxn = 1.0;
        for (int i = 0; i < 80; i++) {
            Location fluxloc = inFront(loc, fluxn);
            drawDustTrans(fluxloc, 40, 0.7, 0.7, 0.7, DUST_TRANS_2_5);
            fluxn += 1.0;
        }
    }

    /** Skript: {@code energyboom31444dmg(loc: location, p: player)}. */
    public static void energyboom31444dmg(Location loc, Player p) {
        if (loc == null || p == null) {
            return;
        }
        Set<UUID> dontDmgAgain = new HashSet<>();
        double fluxn = 1.0;
        for (int i = 0; i < 80; i++) {
            Location fluxloc = inFront(loc, fluxn);
            fluxn += 1.0;
            scanEntitiesWithDura(fluxloc, p, dontDmgAgain);
        }
    }

    /** Skript: {@code energyboom31444(loc: location, p: player)}. */
    public static void energyboom31444(Location loc, Player p) {
        if (loc == null) {
            return;
        }
        double fluxn = 1.0;
        for (int i = 0; i < 80; i++) {
            Location fluxloc = inFront(loc, fluxn);
            drawDustTrans(fluxloc, 40, 0.7, 0.7, 0.7, DUST_TRANS_3_5);
            fluxn += 1.0;
        }
    }

    /** Skript: {@code energyboom3155(loc: location)}. */
    public static void energyboom3155(Location loc) {
        if (loc == null) {
            return;
        }
        double fluxn = 1.0;
        for (int i = 0; i < 250; i++) {
            Location fluxloc = inFront(loc, fluxn);
            drawEndRod(fluxloc, 3, 0, 0, 0, 0.03);
            fluxn += 0.3;
        }
    }

    /** Skript: {@code energyboom3155dmg(loc: location, p: player)}. */
    public static void energyboom3155dmg(Location loc, Player p) {
        if (loc == null || p == null) {
            return;
        }
        Set<UUID> dontDmgAgain = new HashSet<>();
        double fluxn = 1.0;
        for (int i = 0; i < 250; i++) {
            Location fluxloc = inFront(loc, fluxn);
            scanLivingBasic(fluxloc, p, dontDmgAgain);
            drawEndRod(fluxloc, 3, 0, 0, 0, 0.03);
            fluxn += 0.3;
        }
    }

    /** Skript: {@code energyboom315(loc: location)}. */
    public static void energyboom315(Location loc) {
        if (loc == null) {
            return;
        }
        double fluxn = 1.0;
        for (int i = 0; i < 230; i++) {
            Location fluxloc = inFront(loc, fluxn);
            drawEndRod(fluxloc, 3, 0, 0, 0, 0.03);
            fluxn += 0.3;
        }
    }

    /** Skript: {@code energyboom315dmg(loc: location, p: player)}. */
    public static void energyboom315dmg(Location loc, Player p) {
        if (loc == null || p == null) {
            return;
        }
        Set<UUID> dontDmgAgain = new HashSet<>();
        double fluxn = 1.0;
        for (int i = 0; i < 230; i++) {
            Location fluxloc = inFront(loc, fluxn);
            scanLivingBasic(fluxloc, p, dontDmgAgain);
            drawEndRod(fluxloc, 3, 0, 0, 0, 0.03);
            fluxn += 0.3;
        }
    }

    // ------------------------------------------------------------------
    // energyboom316* / 317* / 318 (beams.sk:1328-1629)
    // ------------------------------------------------------------------

    /**
     * Pattern for {@code energyboom316}, {@code 317}, {@code 318}:
     * outer loop gated on {@code {fluxShootingBeam.<uuid>}}:
     * loop 4 (with living scan + delta1) -> wait 1 tick -> loop 2 (with living scan + delta2).
     */
    private static void runGatedSplitBeamDmg(Location loc, Player p, double initRadius,
                                             int outerCount, double delta4, double delta2) {
        if (loc == null || p == null) {
            return;
        }
        final Location origin = loc.clone();
        final Set<UUID> dontDmgAgain = new HashSet<>();
        final double[] fluxn = {1.0};
        final double[] superfkux = {initRadius};
        final int[] outer = {0};
        final int sid = session;

        final Runnable[] step = new Runnable[1];
        step[0] = () -> {
            while (outer[0] < outerCount) {
                if (!isShootingBeam(p)) {
                    outer[0]++;
                    continue;
                }
                for (int i = 0; i < 4; i++) {
                    Location fluxloc = inFront(origin, fluxn[0]);
                    scanLivingBasic(fluxloc, p, dontDmgAgain);
                    for (int k = 1; k <= 2; k++) {
                        double angle = k * 220.0 + 120.0;
                        Vector v = SpeedGemFeature.sphericalV(
                                superfkux[0], fluxloc.getYaw() - 90.0, angle);
                        drawEndRod(fluxloc.clone().add(v), 1, 0, 0, 0, TINY_EXTRA);
                    }
                    fluxn[0] += 0.3;
                    superfkux[0] += delta4;
                }
                later(1L, sid, () -> {
                    for (int i = 0; i < 2; i++) {
                        Location fluxloc = inFront(origin, fluxn[0]);
                        scanLivingBasic(fluxloc, p, dontDmgAgain);
                        for (int k = 1; k <= 2; k++) {
                            double angle = k * 220.0 + 120.0;
                            Vector v = SpeedGemFeature.sphericalV(
                                    superfkux[0], fluxloc.getYaw() - 90.0, angle);
                            drawEndRod(fluxloc.clone().add(v), 1, 0, 0, 0, TINY_EXTRA);
                        }
                        fluxn[0] += 0.3;
                        superfkux[0] += delta2;
                    }
                    outer[0]++;
                    step[0].run();
                });
                return;
            }
        };
        step[0].run();
    }

    /**
     * Pattern for {@code energyboom3166}, {@code 31766}, {@code 31666}, {@code 316666}:
     * outer loop gated on {@code {fluxShootingBeam.<uuid>}}:
     * loop 2 (delta2) -> loop 4 (delta4) -> wait 1 tick.
     */
    private static void runGatedVisualBeam(Location loc, Player p, int outerCount,
                                           double stepDeg, double offsetDeg,
                                           double delta2, double delta4) {
        if (loc == null || p == null) {
            return;
        }
        final Location origin = loc.clone();
        final double[] fluxn = {1.0};
        final double[] superfkux = {1.5};
        final int[] outer = {0};
        final int sid = session;

        final Runnable[] step = new Runnable[1];
        step[0] = () -> {
            while (outer[0] < outerCount) {
                if (!isShootingBeam(p)) {
                    outer[0]++;
                    continue;
                }
                for (int i = 0; i < 2; i++) {
                    Location fluxloc = inFront(origin, fluxn[0]);
                    for (int k = 1; k <= 2; k++) {
                        double angle = k * stepDeg + offsetDeg;
                        Vector v = SpeedGemFeature.sphericalV(
                                superfkux[0], fluxloc.getYaw() - 90.0, angle);
                        drawEndRod(fluxloc.clone().add(v), 1, 0, 0, 0, TINY_EXTRA);
                    }
                    fluxn[0] += 0.3;
                    superfkux[0] += delta2;
                }
                for (int i = 0; i < 4; i++) {
                    Location fluxloc = inFront(origin, fluxn[0]);
                    for (int k = 1; k <= 2; k++) {
                        double angle = k * stepDeg + offsetDeg;
                        Vector v = SpeedGemFeature.sphericalV(
                                superfkux[0], fluxloc.getYaw() - 90.0, angle);
                        drawEndRod(fluxloc.clone().add(v), 1, 0, 0, 0, TINY_EXTRA);
                    }
                    fluxn[0] += 0.3;
                    superfkux[0] += delta4;
                }
                outer[0]++;
                later(1L, sid, step[0]);
                return;
            }
        };
        step[0].run();
    }

    /** Skript: {@code energyboom316(loc: location, p: player)}. */
    public static void energyboom316(Location loc, Player p) {
        runGatedSplitBeamDmg(loc, p, 1.5, 40, -0.11, 0.21);
    }

    /** Skript: {@code energyboom3166(loc: location, p: player)}. */
    public static void energyboom3166(Location loc, Player p) {
        runGatedVisualBeam(loc, p, 40, 220.0, 120.0, 0.41, -0.2);
    }

    /** Skript: {@code energyboom31766(loc: location, p: player)}. */
    public static void energyboom31766(Location loc, Player p) {
        runGatedVisualBeam(loc, p, 40, 220.0, 300.0, 0.41, -0.2);
    }

    /** Skript: {@code energyboom31666(loc: location, p: player)}. */
    public static void energyboom31666(Location loc, Player p) {
        runGatedVisualBeam(loc, p, 60, 20.0, 240.0, 0.21, -0.11);
    }

    /** Skript: {@code energyboom316666(loc: location, p: player)}. */
    public static void energyboom316666(Location loc, Player p) {
        runGatedVisualBeam(loc, p, 60, 20.0, 60.0, 0.21, -0.11);
    }

    /** Skript: {@code energyboom317(loc: location, p: player)}. */
    public static void energyboom317(Location loc, Player p) {
        runGatedSplitBeamDmg(loc, p, 2.0, 60, -0.1, 0.22);
    }

    /** Skript: {@code energyboom318(loc: location, p: player)}. */
    public static void energyboom318(Location loc, Player p) {
        runGatedSplitBeamDmg(loc, p, 2.5, 60, -0.1, 0.22);
    }

    // ------------------------------------------------------------------
    // energyBeam100Waves & every 1 tick animator (beams.sk:1630-1704)
    // ------------------------------------------------------------------

    /** Skript: {@code energyBeam100Waves(loc: location, p: player)}. */
    public static void energyBeam100Waves(Location loc, Player p) {
        if (loc == null || p == null) {
            return;
        }
        Vector direction = p.getLocation().getDirection();
        if (direction.length() <= 0.001) {
            return;
        }
        direction.normalize();
        Vector right = new Vector(-direction.getZ(), 0.0, direction.getX());
        if (right.length() <= 0.001) {
            right = new Vector(1.0, 0.0, 0.0);
        } else {
            right.normalize();
        }
        String id = p.getUniqueId().toString();
        Vars.set("EnergyBeam100WaveOrigin::" + id,
                loc.clone().add(direction.clone().multiply(-0.35)));
        Vars.set("EnergyBeam100WaveDirection::" + id, direction.clone());
        Vars.set("EnergyBeam100WaveRight::" + id, right.clone());
        Vars.set("EnergyBeam100WaveSlashOrigin::" + id, loc.clone());

        Vector slashOne = direction.clone().multiply(0.35)
                .add(right.clone().multiply(0.85))
                .add(new Vector(0.0, 0.28, 0.0)).normalize();
        Vector slashTwo = direction.clone().multiply(0.35)
                .add(right.clone().multiply(-0.85))
                .add(new Vector(0.0, -0.22, 0.0)).normalize();
        Vector slashThree = direction.clone().multiply(-0.80)
                .add(right.clone().multiply(0.28))
                .add(new Vector(0.0, 0.32, 0.0)).normalize();

        Vars.set("EnergyBeam100WaveSlash::" + id + "::1", slashOne);
        Vars.set("EnergyBeam100WaveSlash::" + id + "::2", slashTwo);
        Vars.set("EnergyBeam100WaveSlash::" + id + "::3", slashThree);
        Vars.set("EnergyBeam100WaveTick::" + id, 0);

        if (!listContains("EnergyBeam100WavePlayers::*", id)) {
            listAdd("EnergyBeam100WavePlayers::*", id);
        }
    }

    private static void clearWave100(String waveId) {
        Vars.delete("EnergyBeam100WaveOrigin::" + waveId);
        Vars.delete("EnergyBeam100WaveDirection::" + waveId);
        Vars.delete("EnergyBeam100WaveRight::" + waveId);
        Vars.delete("EnergyBeam100WaveTick::" + waveId);
        Vars.delete("EnergyBeam100WaveSlashOrigin::" + waveId);
        Vars.delete("EnergyBeam100WaveSlash::" + waveId + "::*");
        listRemove("EnergyBeam100WavePlayers::*", waveId);
    }

    private static void tickEnergyBeam100Waves() {
        List<Object> raw = Vars.getList("EnergyBeam100WavePlayers::*");
        if (raw == null || raw.isEmpty()) {
            return;
        }
        List<Object> snapshot = new ArrayList<>(raw);
        for (Object entry : snapshot) {
            String waveId;
            Player wavePlayer = null;
            if (entry instanceof Player pl) {
                wavePlayer = pl;
                waveId = pl.getUniqueId().toString();
            } else {
                waveId = String.valueOf(entry);
                try {
                    wavePlayer = Bukkit.getPlayer(UUID.fromString(waveId));
                } catch (IllegalArgumentException ignored) {
                    wavePlayer = null;
                }
            }
            if (wavePlayer == null || !wavePlayer.isOnline()) {
                clearWave100(waveId);
                continue;
            }
            int tick = Vars.getInt("EnergyBeam100WaveTick::" + waveId, 0) + 1;
            Vars.set("EnergyBeam100WaveTick::" + waveId, tick);
            double progress = Math.min(1.0, tick / 18.0);
            Object dirObj = Vars.get("EnergyBeam100WaveDirection::" + waveId);
            Location slashOrigin = Vars.getLocation("EnergyBeam100WaveSlashOrigin::" + waveId);
            if (dirObj instanceof Vector direction && slashOrigin != null) {
                for (int lineIndex = 1; lineIndex <= 3; lineIndex++) {
                    Object svObj = Vars.get("EnergyBeam100WaveSlash::" + waveId + "::" + lineIndex);
                    if (!(svObj instanceof Vector slashVector)) {
                        continue;
                    }
                    double slashWidth = 0.20 + (progress * 3.60);
                    double slashForward = 0.35 + (progress * 6.40);
                    double slashBulge = 0.18 + (progress * 0.82);
                    for (int ptIdx = 1; ptIdx <= 25; ptIdx++) {
                        double slashAcross = ((ptIdx - 1) / 24.0) * 2.0 - 1.0;
                        double slashCurve = 1.0 - (slashAcross * slashAcross);
                        double slashDistance = slashForward + (slashCurve * slashBulge);
                        Location slashPoint = slashOrigin.clone()
                                .add(direction.clone().multiply(slashDistance))
                                .add(slashVector.clone().multiply(slashAcross * slashWidth));
                        double yOff = Math.sin(Math.toRadians((slashAcross + 1.0) * 90.0))
                                * (0.10 + (progress * 0.34));
                        slashPoint.setY(slashPoint.getY() + yOff);
                        drawEndRod(slashPoint, 2, 0, 0, 0, TINY_EXTRA);
                    }
                }
            }
            if (tick >= 18) {
                clearWave100(waveId);
            }
        }
    }

    // ------------------------------------------------------------------
    // energyboom1002 (beams.sk:1705-1734)
    // ------------------------------------------------------------------

    /** Skript: {@code energyboom1002(loc: location, p: player)}. */
    public static void energyboom1002(Location loc, Player p) {
        if (loc == null || p == null) {
            return;
        }
        final Location origin = loc.clone();
        final String pUUID = p.getUniqueId().toString();
        final Set<UUID> dontDmgAgain = new HashSet<>();
        final double[] fluxn = {1.0};
        final int[] outer = {0};
        final int sid = session;

        final Runnable[] step = new Runnable[1];
        step[0] = () -> {
            while (outer[0] < 35) {
                if (!isShootingBeam(p)) {
                    outer[0]++;
                    continue;
                }
                for (int i = 0; i < 4; i++) {
                    Location fluxloc = inFront(origin, fluxn[0]);
                    scanLivingBasic(fluxloc, p, dontDmgAgain);
                    drawSonicBoom(fluxloc, 1);
                    if ("100".equals(Vars.getString("fluxBandMode::" + pUUID))) {
                        drawDust(fluxloc, 32, 1.35, 1.35, 1.35, DUST_OPT_1_1);
                    }
                    fluxn[0] += 0.5;
                }
                outer[0]++;
                later(1L, sid, step[0]);
                return;
            }
        };
        step[0].run();
    }

    // ------------------------------------------------------------------
    // fluxBeamSpiral & energyboom500..5132 (beams.sk:1840-1928)
    // ------------------------------------------------------------------

    /** Skript: {@code fluxBeamSpiral(loc: location, p: player, id: text)}. */
    public static void fluxBeamSpiral(Location loc, Player p, String id) {
        SpiralConfig cfg = SPIRAL_CONFIGS.get(id);
        if (cfg == null || loc == null || p == null) {
            return;
        }
        final Location origin = loc.clone();
        final boolean is50 = id.startsWith("50");
        final Set<UUID> dontDmgAgain = new HashSet<>();
        final double[] fluxn = {1.0};
        final double[] superfkux = {cfg.init()};
        final int[] outer = {0};
        final int[] sIdx = {0}; // 0..25 -> s = 1..26
        final int sid = session;

        final Runnable[] step = new Runnable[1];
        step[0] = () -> {
            while (outer[0] < 20) {
                int s = sIdx[0] + 1; // 1..26
                if (isShootingBeam(p)) {
                    Location fluxloc = inFront(origin, fluxn[0]);
                    if (is50) {
                        scanLivingBasic(fluxloc, p, dontDmgAgain);
                    }
                    for (int k = 1; k <= cfg.iter(); k++) {
                        double angle = (k * cfg.step()) + cfg.off();
                        Vector v = SpeedGemFeature.sphericalV(
                                superfkux[0], fluxloc.getYaw() - 90.0, angle);
                        drawEndRod(fluxloc.clone().add(v), 1, 0, 0, 0, TINY_EXTRA);
                    }
                    if (s < 26 || !cfg.noadv26()) {
                        fluxn[0] += 0.3;
                        if (s - 1 < cfg.d().length) {
                            superfkux[0] += cfg.d()[s - 1];
                        }
                    }
                }
                sIdx[0]++;
                if (sIdx[0] >= 26) {
                    sIdx[0] = 0;
                    outer[0]++;
                }
                if (cfg.w().contains(s)) {
                    later(1L, sid, step[0]);
                    return;
                }
            }
        };
        step[0].run();
    }

    public static void energyboom500(Location loc, Player p) {
        fluxBeamSpiral(loc, p, "500");
    }

    public static void energyboom501(Location loc, Player p) {
        fluxBeamSpiral(loc, p, "501");
    }

    public static void energyboom502(Location loc, Player p) {
        fluxBeamSpiral(loc, p, "502");
    }

    public static void energyboom503(Location loc, Player p) {
        fluxBeamSpiral(loc, p, "503");
    }

    public static void energyboom504(Location loc, Player p) {
        fluxBeamSpiral(loc, p, "504");
    }

    public static void energyboom505(Location loc, Player p) {
        fluxBeamSpiral(loc, p, "505");
    }

    public static void energyboom506(Location loc, Player p) {
        fluxBeamSpiral(loc, p, "506");
    }

    public static void energyboom507(Location loc, Player p) {
        fluxBeamSpiral(loc, p, "507");
    }

    public static void energyboom508(Location loc, Player p) {
        fluxBeamSpiral(loc, p, "508");
    }

    public static void energyboom509(Location loc, Player p) {
        fluxBeamSpiral(loc, p, "509");
    }

    public static void energyboom510(Location loc, Player p) {
        fluxBeamSpiral(loc, p, "510");
    }

    public static void energyboom511(Location loc, Player p) {
        fluxBeamSpiral(loc, p, "511");
    }

    public static void energyboom512(Location loc, Player p) {
        fluxBeamSpiral(loc, p, "512");
    }

    public static void energyboom513(Location loc, Player p) {
        fluxBeamSpiral(loc, p, "513");
    }

    public static void energyboom5102(Location loc, Player p) {
        fluxBeamSpiral(loc, p, "5102");
    }

    public static void energyboom5112(Location loc, Player p) {
        fluxBeamSpiral(loc, p, "5112");
    }

    public static void energyboom5132(Location loc, Player p) {
        fluxBeamSpiral(loc, p, "5132");
    }
}
