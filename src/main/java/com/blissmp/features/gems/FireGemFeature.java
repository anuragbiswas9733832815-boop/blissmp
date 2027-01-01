package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.features.BlissGemOps;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.AbstractWindCharge;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Fireball;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Item;
import org.bukkit.entity.LargeFireball;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.ArmorStand;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPhysicsEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import io.papermc.paper.datacomponent.DataComponentTypes;
import org.bukkit.inventory.CookingRecipe;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Java port of {@code Gems/fire.sk} — the Fire gem: 15% ignite on hit/shoot,
 * crisp cooking (recipe-map smelting of ground items and pickups), the Crisp
 * nether-zone block conversion, the charging Fireball power (boss-bar charge
 * over fire blocks, charge display, force-scaled explosions), the Meteor
 * Shower, and the Cozy Campfire with its orbit/expansion display.
 */
public class FireGemFeature implements Feature {

    static BlissMP plugin;

    /* Meteor shower option ({@meteor-shower-enabled} is unset in Skript → false) */
    static final boolean METEOR_SHOWER_ENABLED = false;

    /* ---------------- Crisp cooking ---------------- */
    static final Map<String, ItemStack> CRISP_RESULT = new ConcurrentHashMap<>();
    static boolean CRISP_FALLBACK;
    static final Map<String, ItemStack> SMELT_CACHE = new ConcurrentHashMap<>();
    static final Set<UUID> CRISPED = ConcurrentHashMap.newKeySet();
    static final Set<UUID> CRISPED_PLAYERS = ConcurrentHashMap.newKeySet();
    static final Set<UUID> CRISP_ACTIVE = ConcurrentHashMap.newKeySet();       // uuid → active zone
    static final Set<UUID> CRISP_ACTIVE_PLAYERS = ConcurrentHashMap.newKeySet();
    static final Map<UUID, Location> CRISP_LOC = new ConcurrentHashMap<>();
    static volatile boolean crispActiveGlobal;
    static FireCrispLifecycle crispLifecycle;
    static Player crisper;

    /* ---------------- Fireball ---------------- */
    static final Set<UUID> FIREBALL_CHARGING = ConcurrentHashMap.newKeySet();
    static final Set<UUID> VOW_FIREBALL_CHARGING = ConcurrentHashMap.newKeySet();
    static final Map<UUID, Integer> FIREBALL_CAST_TICK = new ConcurrentHashMap<>();
    static final Set<UUID> INVULN_PLAYERS = ConcurrentHashMap.newKeySet();
    static final Map<UUID, BossBar> FIREBALL_BARS = new ConcurrentHashMap<>();
    static final Map<UUID, Double> LAUNCHED_FIREBALLS = new ConcurrentHashMap<>();
    static final Set<UUID> METEOR_FIREBALLS = ConcurrentHashMap.newKeySet();
    static final Map<UUID, ItemDisplay> FIRE_DISPLAYS = new ConcurrentHashMap<>();
    static final Map<UUID, Integer> FIRE_CD = new ConcurrentHashMap<>();
    static final Map<UUID, Long> FIRE_DBC = new ConcurrentHashMap<>();
    static final Set<UUID> FIRE_HIT_COOLDOWN = ConcurrentHashMap.newKeySet();
    static volatile Player fireballOwner;
    static volatile double activeFireballPct;
    static final Set<UUID> METEOR_VICTIMS = ConcurrentHashMap.newKeySet();
    static volatile Player meteorCaster;
    static final Map<UUID, Location> METEOR_LOC = new ConcurrentHashMap<>();

    /**
     * Returns {@code true} only for real {@link LargeFireball} entities and
     * strictly {@code false} for {@link AbstractWindCharge} (including player
     * {@code WindCharge} and {@code BreezeWindCharge}, which extend
     * {@link Fireball} in Paper 1.21+).
     */
    public static boolean isBlissFireballEntity(Entity entity) {
        return entity instanceof LargeFireball && !(entity instanceof AbstractWindCharge);
    }

    /** Maps a Fireball charge percentage (0..100) to explosion power. */
    public static float fireballExplosionForce(double pct) {
        if (pct < 10) return 3.0f;
        if (pct < 20) return 3.5f;
        if (pct < 30) return 4.0f;
        if (pct < 40) return 4.5f;
        if (pct < 50) return 5.0f;
        if (pct < 60) return 5.5f;
        if (pct < 70) return 6.0f;
        if (pct < 80) return 7.5f;
        return 8.0f;
    }

    /* ---------------- Campfire ---------------- */
    static final Map<UUID, ArmorStand> CAMP_STAND = new ConcurrentHashMap<>();
    static final Map<UUID, Location> CAMP_LOC = new ConcurrentHashMap<>();
    static final Map<UUID, Integer> CAMP_TASKS = new ConcurrentHashMap<>();

    static final Color FIRE_ORANGE = Color.fromRGB(254, 129, 32);
    private Listener listener;
    private FireGemPickup firePickup;
    private final List<org.bukkit.scheduler.BukkitTask> scheduledTasks = new ArrayList<>();

    @Override
    public String name() {
        return "Gems/fire.sk";
    }

    @Override
    public void enable(BlissMP p) {
        plugin = p;
        Vars.setTemp("-FireGemMeteorShowerEnabled", METEOR_SHOWER_ENABLED);

        // Rebuild on feature reload rather than retaining stale recipes or fallback results.
        CRISP_RESULT.clear();
        SMELT_CACHE.clear();
        CRISP_FALLBACK = false;
        // on load: cooking recipe map (Java scans synchronously — no Skript waits needed)
        Iterator<Recipe> it = Bukkit.recipeIterator();
        while (it.hasNext()) {
            Recipe recipe = it.next();
            if (recipe instanceof CookingRecipe<?> cooking) {
                org.bukkit.inventory.RecipeChoice choice = cooking.getInputChoice();
                if (choice == null) {
                    CRISP_FALLBACK = true;
                } else if (choice instanceof org.bukkit.inventory.RecipeChoice.MaterialChoice mc) {
                    for (Material input : mc.getChoices()) {
                        CRISP_RESULT.putIfAbsent(input.name(), cooking.getResult().clone());
                    }
                } else {
                    CRISP_FALLBACK = true;
                }
            }
        }

        listener = new Handler();
        Bukkit.getPluginManager().registerEvents(listener, plugin);
        firePickup = new FireGemPickup(plugin);
        firePickup.enable();

        // Every three seconds: drain previously crisped players near the active owner's center.
        scheduledTasks.add(Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (UUID owner : List.copyOf(CRISP_ACTIVE_PLAYERS)) {
                try {
                    Player caster = Bukkit.getPlayer(owner);
                    Location center = CRISP_LOC.get(owner);
                    if (caster == null || !caster.isOnline() || !CRISP_ACTIVE.contains(owner)
                            || center == null || center.getWorld() == null
                            || !center.getWorld().isChunkLoaded(center.getBlockX() >> 4, center.getBlockZ() >> 4)) continue;
                    for (UUID id : List.copyOf(CRISPED_PLAYERS)) {
                        try {
                            Player target = Bukkit.getPlayer(id);
                            if (target == null || !target.isOnline() || !CRISPED.contains(id)) {
                                CRISPED_PLAYERS.remove(id);
                                continue;
                            }
                            boolean sameWorld = center.getWorld().equals(target.getWorld());
                            double distanceSquared = sameWorld ? target.getLocation().distanceSquared(center) : Double.NaN;
                            if (FireCrispPulseRules.canDrain(true, true, sameWorld, distanceSquared))
                                target.setFoodLevel(FireCrispPulseRules.drainedFood(target.getFoodLevel()));
                        } catch (RuntimeException ex) { plugin.getLogger().warning("Crisp hunger pulse failed: " + ex); }
                    }
                } catch (RuntimeException ex) { plugin.getLogger().warning("Crisp hunger scan failed: " + ex); }
            }
        }, 60L, 60L));

        // Every eight ticks: transform only plain, single-stack ground inputs.
        scheduledTasks.add(Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (UUID owner : List.copyOf(CRISP_ACTIVE_PLAYERS)) {
                try {
                    Player pl = Bukkit.getPlayer(owner);
                    if (pl == null || !pl.isOnline() || !CRISP_ACTIVE.contains(owner)) {
                        CRISP_ACTIVE_PLAYERS.remove(owner);
                        continue;
                    }
                    Location loc = CRISP_LOC.get(owner);
                    if (loc == null || loc.getWorld() == null
                            || !loc.getWorld().isChunkLoaded(loc.getBlockX() >> 4, loc.getBlockZ() >> 4)) continue;
                    for (Entity e : loc.getWorld().getNearbyEntities(
                            new BoundingBox(loc.getX() - 5, loc.getY() - 5, loc.getZ() - 5,
                                    loc.getX() + 5, loc.getY() + 5, loc.getZ() + 5))) {
                        if (!(e instanceof Item drop)) continue;
                        try {
                            if (!drop.isValid() || drop.isDead() || !drop.isOnGround()
                                    || !drop.getWorld().equals(loc.getWorld())
                                    || drop.getLocation().distanceSquared(loc) > 25) continue;
                            smeltGroundItem(drop);
                        } catch (RuntimeException ex) {
                            plugin.getLogger().warning("Crisp ground item failed: " + ex);
                        }
                    }
                } catch (RuntimeException ex) { plugin.getLogger().warning("Crisp ground scan failed: " + ex); }
            }
        }, 8L, 8L));

        // Every two ticks: burn eligible entities inside the spherical Crisp zone.
        scheduledTasks.add(Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (UUID owner : List.copyOf(CRISP_ACTIVE_PLAYERS)) {
                try {
                    Player caster = Bukkit.getPlayer(owner);
                    if (caster == null || !caster.isOnline() || !CRISP_ACTIVE.contains(owner)) {
                        CRISP_ACTIVE_PLAYERS.remove(owner);
                        continue;
                    }
                    Location center = CRISP_LOC.get(owner);
                    if (center == null || center.getWorld() == null
                            || !center.getWorld().isChunkLoaded(center.getBlockX() >> 4, center.getBlockZ() >> 4)) continue;
                    for (Entity entity : center.getWorld().getNearbyEntities(
                            new BoundingBox(center.getX() - 5, center.getY() - 5, center.getZ() - 5,
                                    center.getX() + 5, center.getY() + 5, center.getZ() + 5))) {
                        try {
                            if (!(entity instanceof LivingEntity victim)) continue;
                            boolean sameWorld = center.getWorld().equals(victim.getWorld());
                            double distanceSquared = sameWorld ? victim.getLocation().distanceSquared(center) : Double.NaN;
                            boolean trusted = victim instanceof Player target && Bliss.isTrusted(caster, target);
                            if (!FireCrispPulseRules.canBurn(true, victim instanceof ArmorStand,
                                    victim.getUniqueId().equals(owner), trusted, victim.isValid(), victim.isDead(),
                                    sameWorld, distanceSquared)) continue;
                            CRISPED.add(victim.getUniqueId());
                            if (victim instanceof Player) CRISPED_PLAYERS.add(victim.getUniqueId());
                            victim.setFireTicks(40);
                        } catch (RuntimeException ex) { plugin.getLogger().warning("Crisp burn pulse failed: " + ex); }
                    }
                } catch (RuntimeException ex) { plugin.getLogger().warning("Crisp burn scan failed: " + ex); }
            }
        }, 2L, 2L));

        // every 1 tick: fireball charging loop
        scheduledTasks.add(Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (FIREBALL_CHARGING.isEmpty()) return;
            for (UUID uuid : List.copyOf(FIREBALL_CHARGING)) {
                Player pl = Bukkit.getPlayer(uuid);
                if (pl == null || !pl.isOnline()) { cancelFireballCharge(uuid, pl); continue; }
                if (!Boolean.TRUE.equals(Vars.getTemp("-ChargingFireball::" + uuid))
                        || !FireVowRules.canContinue(VOW_FIREBALL_CHARGING.contains(uuid),
                                isHoldingFireGem(pl), hasFireVow(pl))) {
                    cancelFireballCharge(uuid, pl);
                } else {
                    fireballCharge(pl);
                    if (Boolean.TRUE.equals(Vars.getTemp("-ChargingFireball::" + uuid))) {
                        ItemDisplay disp = FIRE_DISPLAYS.get(uuid);
                        if (disp != null && disp.isValid()) {
                            disp.teleport(pl.getLocation().add(0, 3, 0));
                        }
                    }
                }
            }
        }, 1L, 1L));

        // every 3 ticks: campfire stand maintenance
        scheduledTasks.add(Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (CAMP_STAND.isEmpty()) return;
            for (Map.Entry<UUID, ArmorStand> en : List.copyOf(CAMP_STAND.entrySet())) {
                UUID uuid = en.getKey();
                ArmorStand stand = en.getValue();
                if (stand == null || !stand.isValid()) { CAMP_STAND.remove(uuid); continue; }
                Location camp = CAMP_LOC.get(uuid);
                if (camp == null || camp.getWorld() == null
                        || camp.getBlock().getType() != Material.SOUL_CAMPFIRE) {
                    stand.remove();
                    CAMP_STAND.remove(uuid);
                    CAMP_LOC.remove(uuid);
                }
            }
        }, 3L, 3L));
    }

    @Override
    public void disable() {
        if (crispLifecycle != null) crispLifecycle.finish();
        if (firePickup != null) { firePickup.disable(); firePickup = null; }
        if (listener != null) {
            ((Handler) listener).active = false;
            HandlerList.unregisterAll(listener);
            listener = null;
        }
        for (org.bukkit.scheduler.BukkitTask t : scheduledTasks) {
            if (t != null && !t.isCancelled()) t.cancel();
        }
        scheduledTasks.clear();
        killAllDisplays();
        for (UUID invId : List.copyOf(INVULN_PLAYERS)) {
            Player invPlayer = Bukkit.getPlayer(invId);
            if (invPlayer != null) {
                invPlayer.setInvulnerable(false);
            }
        }
        INVULN_PLAYERS.clear();
        for (BossBar b : FIREBALL_BARS.values()) {
            for (Player v : Bukkit.getOnlinePlayers()) b.removeViewer(v);
        }
        FIREBALL_BARS.clear();
        LAUNCHED_FIREBALLS.clear();
        METEOR_FIREBALLS.clear();
        for (UUID uuid : List.copyOf(FIREBALL_CHARGING)) Vars.deleteTemp("-ChargingFireball::" + uuid);
        FIREBALL_CHARGING.clear();
        VOW_FIREBALL_CHARGING.clear();
        FIREBALL_CAST_TICK.clear();
        FIRE_CD.clear();
        FIRE_DBC.clear();
        FIRE_HIT_COOLDOWN.clear();
        CRISPED.clear();
        CRISPED_PLAYERS.clear();
        CRISP_ACTIVE.clear();
        CRISP_ACTIVE_PLAYERS.clear();
        CRISP_LOC.clear();
        METEOR_VICTIMS.clear();
        METEOR_LOC.clear();
        for (int id : CAMP_TASKS.values()) Bukkit.getScheduler().cancelTask(id);
        CAMP_TASKS.clear();
        for (ArmorStand s : CAMP_STAND.values()) if (s.isValid()) s.remove();
        CAMP_STAND.clear();
        CAMP_LOC.clear();
        crisper = null;
        meteorCaster = null;
        fireballOwner = null;
        activeFireballPct = 0.0;
        crispActiveGlobal = false;
    }

    /* ------------------------------------------------------------------ */
    /* Small helpers                                                       */
    /* ------------------------------------------------------------------ */

    static double pct(BossBar bar) {
        return bar.progress() * 100.0;
    }

    static void setPct(BossBar bar, double v) {
        bar.progress((float) Math.max(0.0, Math.min(1.0, v / 100.0)));
    }

    static void addPct(BossBar bar, double delta) {
        setPct(bar, pct(bar) + delta);
    }

    /** Skript {@code spherical vector with radius r, yaw a, pitch 0}. */
    static Vector spherical(double r, double skriptYaw) {
        double yaw = skriptYaw > 270 ? skriptYaw - 270 : skriptYaw + 90;
        double phi = Math.toRadians(90);
        double theta = Math.toRadians(yaw);
        return new Vector(
                r * Math.sin(phi) * Math.cos(theta),
                r * Math.cos(phi),
                r * Math.sin(phi) * Math.sin(theta));
    }

    static String particleLevel(Player viewer) {
        Object o = Vars.get("particlelvl::" + viewer.getUniqueId());
        String lvl = o instanceof String s ? s : null;
        return lvl != null ? lvl : "default";
    }

    static boolean isHoldingFireGem(Player p) {
        if (Bliss.isWieldingGemOrGold(p.getInventory().getItemInOffHand(), "fire")) return true;
        return Bliss.isWieldingGemOrGold(p.getInventory().getItemInMainHand(), "fire");
    }

    static void killDisplay(UUID uuid) {
        ItemDisplay d = FIRE_DISPLAYS.remove(uuid);
        if (d != null && d.isValid()) d.remove();
    }

    static void killAllDisplays() {
        for (ItemDisplay d : FIRE_DISPLAYS.values()) if (d.isValid()) d.remove();
        FIRE_DISPLAYS.clear();
    }

    /**
     * Key for Skript's {@code {-unbreakable::<block>}} style flags. The
     * still-unconverted prog.sk / life.sk writers must use this same helper.
     */
    public static String unbreakableKey(Block b) {
        return "-unbreakable::" + blockString(b);
    }

    /** Skript {@code %block%} string used in {-unbreakableN::<block>} keys. */
    public static String blockString(Block b) {
        return b.getType().name() + " at " + b.getX() + ", " + b.getY() + ", " + b.getZ()
                + " in " + b.getWorld().getName();
    }

    /* ------------------------------------------------------------------ */
    /* Crisp cooking                                                       */
    /* ------------------------------------------------------------------ */

    private static void smeltGroundItem(Item drop) {
        ItemStack original = drop.getItemStack().clone();
        if (!FireGemPickup.plain(original)) return;
        ItemStack output = crispSmelt(original);
        if (output == null || output.getType().isAir() || output.isSimilar(original)) return;
        int amount = FireGemSmeltRules.groundOutput(original.getAmount(), output.getAmount(), output.getMaxStackSize());
        if (amount == 0 || !original.equals(drop.getItemStack())) return;
        output.setAmount(amount);
        try {
            drop.setItemStack(output);
            if (!output.equals(drop.getItemStack())) throw new IllegalStateException("ground item verification did not match");
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("Crisp ground item " + drop.getUniqueId()
                    + " is unconfirmed; inspect nearby items before replacing them: " + ex);
            return;
        }
        try {
            Location at = drop.getLocation().add(0, .25, 0);
            at.getWorld().playSound(at, "block.fire.extinguish", 1.5f, 1f);
        } catch (RuntimeException ex) { plugin.getLogger().warning("Crisp ground sound failed: " + ex); }
        try {
            Location at = drop.getLocation().add(0, .25, 0);
            at.getWorld().spawnParticle(Particle.FLAME, at, 0, 0, .20, 0, 1, null, true);
            at.getWorld().spawnParticle(Particle.FLAME, at, 0, .05, .15, .02, 1, null, true);
            at.getWorld().spawnParticle(Particle.FLAME, at, 0, -.04, .12, -.03, 1, null, true);
        } catch (RuntimeException ex) { plugin.getLogger().warning("Crisp ground particles failed: " + ex); }
    }

    /** crispSmelt */
    public static ItemStack crispSmelt(ItemStack stack) {
        if (stack == null || stack.getType() == Material.AIR) return new ItemStack(Material.AIR);
        String materialKey = stack.getType().name();
        if (!CRISP_FALLBACK) {
            ItemStack result = CRISP_RESULT.get(materialKey);
            return result != null ? result.clone() : new ItemStack(Material.AIR);
        }
        ItemMeta meta = stack.getItemMeta();
        String cacheKey = materialKey + "-" + (meta != null ? meta.hashCode() : 0);
        ItemStack cached = SMELT_CACHE.get(cacheKey + "::result");
        if (Boolean.TRUE.equals(SMELT_CACHE.containsKey(cacheKey + "::checked"))) {
            return cached != null ? cached.clone() : new ItemStack(Material.AIR);
        }
        Iterator<Recipe> it = Bukkit.recipeIterator();
        while (it.hasNext()) {
            Recipe recipe = it.next();
            if (recipe instanceof CookingRecipe<?> cooking) {
                org.bukkit.inventory.RecipeChoice choice = cooking.getInputChoice();
                if (choice != null && choice.test(stack)) {
                    ItemStack result = cooking.getResult().clone();
                    SMELT_CACHE.put(cacheKey + "::result", result);
                    SMELT_CACHE.put(cacheKey + "::checked", result); // marker
                    return result.clone();
                }
            }
        }
        SMELT_CACHE.put(cacheKey + "::checked", new ItemStack(Material.AIR)); // marker
        SMELT_CACHE.put(cacheKey + "::result", new ItemStack(Material.AIR));
        return new ItemStack(Material.AIR);
    }

    /* ------------------------------------------------------------------ */
    /* Fireball charge                                                     */
    /* ------------------------------------------------------------------ */

    private static boolean hasFireVow(Player player) {
        return !Bliss.isDisabled(player)
                && "fire".equalsIgnoreCase(Vars.getString("vow::of::" + player.getUniqueId(), ""));
    }

    private static void cancelFireballCharge(UUID uuid, Player player) {
        FIREBALL_CHARGING.remove(uuid);
        VOW_FIREBALL_CHARGING.remove(uuid);
        Vars.deleteTemp("-ChargingFireball::" + uuid);
        FIRE_CD.remove(uuid);
        killDisplay(uuid);
        BossBar bar = FIREBALL_BARS.remove(uuid);
        if (bar != null && player != null) bar.removeViewer(player);
    }

    public static void castVowFireball(Player player) {
        if (hasFireVow(player)) castFireball(player, true);
    }

    private static void castFireball(Player p, boolean vow) {
        UUID uuid = p.getUniqueId();
        int tick = Bukkit.getCurrentTick();
        if (FireVowRules.duplicateTick(FIREBALL_CAST_TICK.get(uuid), tick)) return;
        FIREBALL_CAST_TICK.put(uuid, tick);
        if (VOW_FIREBALL_CHARGING.contains(uuid) && !hasFireVow(p)) {
            cancelFireballCharge(uuid, p);
            return;
        }
        String key = "Fireball::" + uuid;
        if (!Bliss.canUsePower(key)) {
            String fb = Bliss.getActionBarCooldown(key);
            p.sendMessage(Text.mm("<##FE8120>🔮 <##FF686F>Your &f🧨<##FE8120>Fireball &cis on cooldown for &e" + fb));
            return;
        }
        if (Boolean.TRUE.equals(Vars.getTemp("-ChargingFireball::" + uuid))) {
            Bliss.blissSetCooldown(key, 60_000L, p);
            p.sendMessage(Text.mm("<##FE8120>🔮 <##B8FFFB>You have launched a <##FE8120>fireball!"));
            Vars.setTemp("-ChargingFireball::" + uuid, false);
            FIREBALL_CHARGING.remove(uuid);
            VOW_FIREBALL_CHARGING.remove(uuid);
            BossBar bar = FIREBALL_BARS.remove(uuid);
            double chargedPct = bar != null ? pct(bar) : 0.0;
            if (bar != null) bar.removeViewer(p);
            // Vow casts do not toggle global invulnerability owned by other plugins.
            boolean grantInvulnerability = !vow && !p.isInvulnerable();
            if (grantInvulnerability) {
                p.setInvulnerable(true);
                INVULN_PLAYERS.add(uuid);
            }
            Location eye = p.getEyeLocation();
            Vector dir = eye.getDirection();
            LargeFireball fb = eye.getWorld().spawn(eye, LargeFireball.class);
            fb.setShooter(p);
            fb.setSilent(true);
            fb.setDirection(dir);
            fb.setVelocity(dir.clone().multiply(4));
            UUID fbId = fb.getUniqueId();
            LAUNCHED_FIREBALLS.put(fbId, chargedPct);
            killDisplay(uuid);
            if (grantInvulnerability) Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (INVULN_PLAYERS.remove(uuid) && p.isOnline()) p.setInvulnerable(false);
            }, 2L);
            Bukkit.getScheduler().runTaskLater(plugin, () -> LAUNCHED_FIREBALLS.remove(fbId), 200L);
        } else {
            p.sendMessage(Text.mm("<##FE8120>🔮 <##B8FFFB>Charging &f🧨<##FE8120>fireball"));
            Vars.setTemp("-ChargingFireball::" + uuid, true);
            FIREBALL_CHARGING.add(uuid);
            if (vow) VOW_FIREBALL_CHARGING.add(uuid);
            else VOW_FIREBALL_CHARGING.remove(uuid);
            BossBar bar = BossBar.bossBar(Text.mm("Fireball Power"), 0f,
                    BossBar.Color.RED, BossBar.Overlay.PROGRESS);
            FIREBALL_BARS.put(uuid, bar);
            bar.addViewer(p);
            FIRE_CD.remove(uuid);
            Location above = p.getLocation().add(0, 3, 0);
            ItemDisplay disp = above.getWorld().spawn(above, ItemDisplay.class);
            disp.setPersistent(false);
            disp.setItemStack(new ItemStack(Material.FIRE_CHARGE));
            disp.setTransformation(new Transformation(
                    new Vector3f(0, 0, 0), new AxisAngle4f(0, 0, 0, 1),
                    new Vector3f(1, 1, 1), new AxisAngle4f(0, 0, 0, 1)));
            FIRE_DISPLAYS.put(uuid, disp);
        }
    }

    static boolean fireBlockBelow(Player p) {
        Material m = p.getLocation().subtract(0, 1, 0).getBlock().getType();
        return m == Material.OBSIDIAN || m == Material.FIRE || m == Material.LAVA
                || m == Material.NETHERRACK || m == Material.MAGMA_BLOCK;
    }

    /** fireaballCharge (Skript typo preserved in comment) */
    static void fireballCharge(Player p) {
        UUID uuid = p.getUniqueId();
        if (Bliss.isDisabled(p)) return;
        if (!Boolean.TRUE.equals(Vars.getTemp("-ChargingFireball::" + uuid))) return;
        BossBar bar = FIREBALL_BARS.get(uuid);
        if (bar == null) return;
        Integer fireCd = FIRE_CD.get(uuid);
        double progress = pct(bar);
        boolean ground = fireBlockBelow(p);

        if (progress < 99) {
            if (!Integer.valueOf(8).equals(fireCd)) {
                addPct(bar, ground ? 0.24 : 0.12);
                chargeParticles(p);
            } else {
                if (ground) {
                    addPct(bar, 0.12);
                    chargeParticles(p);
                    if (fireCd != null && fireCd > 0) FIRE_CD.put(uuid, fireCd - 1);
                } else {
                    addPct(bar, -0.85);
                    FIRE_CD.put(uuid, 8);
                }
            }
        }
        progress = pct(bar);
        if (progress > 99) {
            if (fireCd == null) FIRE_CD.put(uuid, 1);
            fireCd = FIRE_CD.get(uuid);
            if (!Integer.valueOf(8).equals(fireCd)) {
                FIRE_CD.put(uuid, (fireCd == null ? 1 : fireCd) + 1);
            } else {
                if (ground) {
                    addPct(bar, 2.77);
                    chargeParticlesBig(p);
                    if (fireCd > 0) FIRE_CD.put(uuid, fireCd - 1);
                } else {
                    addPct(bar, -0.85);
                    FIRE_CD.put(uuid, 8);
                }
            }
        }
        progress = pct(bar);
        if (progress < 1) {
            if (Integer.valueOf(8).equals(FIRE_CD.get(uuid))) {
                p.sendMessage(Text.mm("<##FE8120>🔮 <##B8FFFB>Your &f🧨<##FE8120>Fireball &cran out!"));
                FIRE_CD.remove(uuid);
                killDisplay(uuid);
                Vars.setTemp("-ChargingFireball::" + uuid, false);
                bar.removeViewer(p);
                FIREBALL_BARS.remove(uuid);
                FIREBALL_CHARGING.remove(uuid);
                VOW_FIREBALL_CHARGING.remove(uuid);
                Bliss.blissSetCooldown("Fireball::" + uuid, 60_000L, p);
            }
        }
    }

    static void chargeParticles(Player p) {
        Location above = p.getLocation().add(0, 1, 0);
        above.getWorld().spawnParticle(Particle.DUST, above, 2,
                0.4, 0.4, 0.4, 0, new Particle.DustOptions(FIRE_ORANGE, 1f));
        above.getWorld().spawnParticle(Particle.SMOKE, above, 1,
                0.5, 0.5, 0.5, 0);
    }

    static void chargeParticlesBig(Player p) {
        Location above = p.getLocation().add(0, 1, 0);
        above.getWorld().spawnParticle(Particle.DUST, above, 10,
                0.4, 0.4, 0.4, 0, new Particle.DustOptions(FIRE_ORANGE, 1f));
        above.getWorld().spawnParticle(Particle.SMOKE, above, 4,
                0.5, 0.5, 0.5, 0);
    }

    /* ------------------------------------------------------------------ */
    /* Campfire                                                            */
    /* ------------------------------------------------------------------ */

    static void removeCampfireStand(Player p) {
        UUID uuid = p.getUniqueId();
        ArmorStand stand = CAMP_STAND.remove(uuid);
        if (stand != null && stand.isValid()) stand.remove();
    }

    static void removeCurrentCampfire(Player p) {
        UUID uuid = p.getUniqueId();
        Location old = CAMP_LOC.get(uuid);
        if (old != null && old.getBlock().getType() == Material.SOUL_CAMPFIRE) {
            old.getBlock().setType(Material.AIR);
        }
        removeCampfireStand(p);
        CAMP_LOC.remove(uuid);
    }

    static void removeCampfire(Player p, Block b) {
        UUID uuid = p.getUniqueId();
        Location camp = CAMP_LOC.get(uuid);
        if (camp != null && camp.getBlockX() == b.getX() && camp.getBlockY() == b.getY()
                && camp.getBlockZ() == b.getZ() && camp.getWorld().equals(b.getWorld())) {
            removeCampfireStand(p);
            CAMP_LOC.remove(uuid);
        }
    }

    /** cleanupCampfireLocation */
    static void cleanupCampfireLocation(Location l) {
        for (Map.Entry<UUID, Location> en : List.copyOf(CAMP_LOC.entrySet())) {
            Location v = en.getValue();
            if (v != null && v.getWorld() != null && v.getWorld().equals(l.getWorld())
                    && v.getBlockX() == l.getBlockX() && v.getBlockY() == l.getBlockY()
                    && v.getBlockZ() == l.getBlockZ()) {
                UUID owner = en.getKey();
                ArmorStand stand = CAMP_STAND.remove(owner);
                if (stand != null && stand.isValid()) stand.remove();
                CAMP_LOC.remove(owner);
            }
        }
    }

    /** cosyTimer — heal eligible players around the campfire every 20 ticks. */
    static void cosyTimer(Player owner, double radius, FireVisualGuard visuals) {
        UUID uuid = owner.getUniqueId();
        ArmorStand stand = CAMP_STAND.get(uuid);
        Location camp = CAMP_LOC.get(uuid);
        if (stand == null || !stand.isValid() || camp == null) return;
        String key = "CampfireActive::" + uuid;
        if (Bliss.canUsePower(key)) {
            removeCampfireStand(owner);
            return;
        }
        String message = BlissGemOps.getCampfireCooldown(key);
        stand.customName(Text.mm("&a" + message));
        stand.setCustomNameVisible(true);
        for (Player nearby : camp.getWorld().getNearbyPlayers(camp, radius)) {
            boolean eligible = nearby.getUniqueId().equals(uuid)
                    || Bliss.isTrusted(owner, nearby);
            if (!eligible) continue;
            if (!nearby.isValid()) continue;
            visuals.run(() -> {
                Location above = nearby.getLocation().add(0, 1, 0);
                above.getWorld().spawnParticle(Particle.DUST, above, 2,
                        0.3, 0.4, 0.3, 0, new Particle.DustOptions(FIRE_ORANGE, 1f), true);
                above.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, above, 2,
                        0.3, 0.4, 0.3, 0, null, true);
            });
            nearby.addPotionEffect(new org.bukkit.potion.PotionEffect(
                    org.bukkit.potion.PotionEffectType.REGENERATION, 60, 2));
            nearby.addPotionEffect(new org.bukkit.potion.PotionEffect(
                    org.bukkit.potion.PotionEffectType.SATURATION, 60, 2));
        }
    }

    static void campfireOrbit(Location l, double age) {
        double rotation = ((age * 1.10) % 360 + 360) % 360;
        for (Player viewer : l.getWorld().getNearbyPlayers(l, 32)) {
            for (int n = 1; n <= 4; n++) {
                double angle = ((rotation + (n - 1) * 90) % 360 + 360) % 360;
                Vector offset = spherical(4, angle);
                Location point = l.clone().add(offset);
                viewer.spawnParticle(Particle.DUST, point, 1,
                        0.02, 0.03, 0.02, 0, new Particle.DustOptions(Color.fromRGB(255, 132, 28), 1.68f), true);
                Location happy = point.clone().add(0, 0.08, 0);
                viewer.spawnParticle(Particle.HAPPY_VILLAGER, happy, 1,
                        0.035, 0.035, 0.035, 0, null, true);
            }
        }
    }

    static void campfireCircleExpansion(Location l, double r) {
        if (r <= 0) return;
        int n = (int) Math.floor((2 * Math.PI * r) / 0.15);
        if (n < 16) n = 16;
        for (Player viewer : l.getWorld().getNearbyPlayers(l, 32)) {
            for (int i = 1; i <= n; i++) {
                double angle = (i - 1) * 360.0 / n;
                Vector v = spherical(r, angle);
                Location point = l.clone().add(v);
                viewer.spawnParticle(Particle.DUST, point, 1,
                        0, 0, 0, 0, new Particle.DustOptions(Color.fromRGB(255, 184, 64), 0.78f), true);
            }
        }
    }

    /* ------------------------------------------------------------------ */
    /* Crisp circle visuals                                                */
    /* ------------------------------------------------------------------ */

    static int crispParticleCount(double radius, double spacing) {
        return Math.max(16, (int) Math.floor((2 * Math.PI * radius) / spacing));
    }

    /** Updated Crisp expansion pulse, flat at the casting height. */
    static void crispPulse(double radius, Location center) {
        World world = center.getWorld();
        if (world == null) return;
        int count = crispParticleCount(radius, 0.2);
        Particle.DustOptions orange = new Particle.DustOptions(Color.fromRGB(255, 166, 98), 0.8f);
        for (int i = 1; i <= count; i++) {
            Location point = center.clone().add(spherical(radius, i * 360.0 / count));
            if (!world.isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4)) continue;
            world.spawnParticle(Particle.DUST, point.clone().add(0, 0.4, 0), 1, 0, 0, 0, 0, orange, true);
            if (ThreadLocalRandom.current().nextInt(100) < 30) {
                world.spawnParticle(Particle.LAVA, point.clone().add(0, 0.6, 0), 1, 0.3, 0.3, 0.3, 0, null, true);
            }
        }
    }

    /** Updated rotating ash and fire ring, flat at the casting height. */
    static void crispRing(double radius, Location center, double spin) {
        World world = center.getWorld();
        if (world == null) return;
        int count = crispParticleCount(radius, 0.3);
        Particle.DustOptions dark = new Particle.DustOptions(Color.fromRGB(15, 15, 15), 2.2f);
        Particle.DustOptions ash = new Particle.DustOptions(Color.fromRGB(74, 74, 74), 1.8f);
        for (int i = 1; i <= count; i++) {
            Location point = center.clone().add(spherical(radius, spin + i * 360.0 / count));
            if (!world.isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4)) continue;
            Location top = point.clone().add(0, 0.35, 0);
            world.spawnParticle(Particle.DUST, point, 1, 0.04, 0.02, 0.04, 0, dark, true);
            world.spawnParticle(Particle.DUST, point, 1, 0.06, 0.04, 0.06, 0, ash, true);
            world.spawnParticle(Particle.FLAME, top, 1, 0.1, 0.12, 0.1, 0.004, null, true);
            if (ThreadLocalRandom.current().nextInt(100) < 35) {
                world.spawnParticle(Particle.SMALL_FLAME, top, 1, 0.12, 0.08, 0.12, 0, null, true);
            }
        }
    }

    /* ------------------------------------------------------------------ */
    /* Events                                                              */
    /* ------------------------------------------------------------------ */

    static final class Handler implements Listener {
        private boolean active = true;

        /* --- 15% ignite on melee hit (offhand fire gem) --- */
        @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
        public void onDamageIgnite(EntityDamageByEntityEvent e) {
            if (!(e.getDamager() instanceof Player attacker)) return;
            if (attacker.getUniqueId().equals(e.getEntity().getUniqueId())) return;
            if (Bliss.isDisabled(attacker)) return;
            ItemStack off = attacker.getInventory().getItemInOffHand();
            if (!Bliss.isWieldingGemOrGold(off, "fire") || !Bliss.gemNotBroken(off)) return;
            if (ThreadLocalRandom.current().nextInt(100) >= 15) return;
            FireGemIgnition.schedule(plugin, () -> active, e, e.getEntity());
        }

        /* --- block-explosion fireball damage --- */
        @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
        public void onFireballExplosionDamage(EntityDamageEvent e) {
            if (e.getCause() != EntityDamageEvent.DamageCause.BLOCK_EXPLOSION) return;
            Player owner = fireballOwner;
            if (owner == null) return;
            e.setCancelled(true);
            if (!(e.getEntity() instanceof Player victim)) return;
            if (victim.getUniqueId().equals(owner.getUniqueId())) return;
            if (Bliss.isTrusted(owner, victim)) return;
            UUID vuuid = victim.getUniqueId();
            if (FIRE_HIT_COOLDOWN.contains(vuuid)) return;
            double barPct = activeFireballPct;
            double dmg;
            if (barPct < 10) dmg = 0.5;
            else if (barPct < 20) dmg = 1;
            else if (barPct < 30) dmg = 1.5;
            else if (barPct < 40) dmg = 2;
            else if (barPct < 50) dmg = 2.5;
            else if (barPct < 60) dmg = 2.75;
            else if (barPct < 70) dmg = 3;
            else if (barPct < 80) dmg = 3.25;
            else if (barPct < 90) dmg = 3.45;
            else dmg = 3.5;
            Bliss.tDamage(owner, victim, dmg, "normal", 60);
            FIRE_HIT_COOLDOWN.add(vuuid);
            Bukkit.getScheduler().runTaskLater(plugin,
                    () -> FIRE_HIT_COOLDOWN.remove(vuuid), 40L);
        }

        /* --- Meteor Shower summon on hit --- */
        @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
        public void onDamageMeteor(EntityDamageByEntityEvent e) {
            // Skript bare condition {-fire::shower} gates the following statement
            if (!Boolean.TRUE.equals(Vars.getTemp("-fire::shower"))) return;
            if (!(e.getDamager() instanceof Player attacker)) return;
            if (!(e.getEntity() instanceof Player victim)) return;
            if (Bliss.isDisabled(attacker)) return;
            UUID auuid = attacker.getUniqueId();
            if (Boolean.TRUE.equals(Vars.getTemp("-ChargingFireball::" + auuid))) return;
            ItemStack held = attacker.getInventory().getItemInMainHand();
            if (!Bliss.isWieldingGemOrGold(held, "fire") || Bliss.getTier(held) != 2) return;
            if (!Bliss.gemNotBroken(held)) return;
            if (Bliss.isTrusted(attacker, victim)) return;
            String key = "Fireball::" + auuid;
            if (!Bliss.canUsePower(key)) {
                attacker.sendMessage(Text.mm("<##FE8120>🔮 <##FF686F>Your &f🧨<##FE8120>Meteor Shower &cis on cooldown for &e"
                        + Bliss.getActionBarCooldown(key)));
                return;
            }
            if (!attacker.isInvisible()) {
                victim.sendMessage(Text.mm("<##FE8120>🔮 " + attacker.getName()
                        + " <##B8FFFB>is raining a <##FE8120>Meteor Shower <##B8FFFB>on you!"));
            } else {
                victim.sendMessage(Text.mm("<##FE8120>🔮 &k??? <##B8FFFB>is raining a <##FE8120>Meteor Shower <##B8FFFB>on you!"));
            }
            if (!victim.isInvisible()) {
                attacker.sendMessage(Text.mm("<##FE8120>🔮 <##B8FFFB>You have summoned a <##FE8120>Meteor Shower <##B8FFFB>on "
                        + victim.getName() + "!"));
            } else {
                attacker.sendMessage(Text.mm("<##FE8120>🔮 <##B8FFFB>You have summoned a <##FE8120>Meteor Shower <##B8FFFB>on &k???<##B8FFFB>!"));
            }

            METEOR_VICTIMS.add(victim.getUniqueId());
            meteorCaster = attacker;
            int energy = Bliss.energyOrZero(held);
            long cd;
            if (energy > 9) cd = ms(1, 45);
            else if (energy > 7) cd = ms(2, 30);
            else if (energy > 5) cd = ms(3, 45);
            else if (energy > 2) cd = ms(4, 25);
            else if (energy > 0) cd = ms(5, 30);
            else cd = ms(5, 30);
            if (Bliss.isGoldGem(held)) cd = ms(1, 45);
            Bliss.blissSetCooldown(key, cd, attacker);

            // 50 meteors, one every 0.5s while the victim lives
            UUID vuuid = victim.getUniqueId();
            new org.bukkit.scheduler.BukkitRunnable() {
                int i = 0;

                @Override
                public void run() {
                    i++;
                    if (!victim.isValid() || i > 50) {
                        cancel();
                        METEOR_LOC.remove(vuuid);
                        METEOR_VICTIMS.remove(vuuid);
                        meteorCaster = null;
                        return;
                    }
                    double r1 = ThreadLocalRandom.current().nextDouble(0, 1.5);
                    double r2 = ThreadLocalRandom.current().nextDouble(0, 1.5);
                    double r3 = ThreadLocalRandom.current().nextDouble(0, 1.5);
                    double r4 = ThreadLocalRandom.current().nextDouble(0, 1.5);
                    Vector dir = victim.getLocation().getDirection().setY(0);
                    if (dir.lengthSquared() < 1e-6) { dir.setX(0); dir.setY(0); dir.setZ(1); }
                    dir.normalize();
                    Vector left = new Vector(dir.getZ(), 0, -dir.getX());
                    Vector right = left.clone().multiply(-1);
                    Location spawnAt = victim.getLocation().add(0, 12, 0)
                            .add(left.multiply(r1))
                            .add(right.multiply(r2))
                            .add(dir.clone().multiply(r3))
                            .add(dir.clone().multiply(-r4));
                    LargeFireball fb = spawnAt.getWorld().spawn(spawnAt, LargeFireball.class);
                    fb.setShooter(attacker);
                    fb.setSilent(true);
                    fb.setIsIncendiary(false);
                    Vector down = new Vector(0, -1, 0);
                    fb.setDirection(down);
                    fb.setVelocity(down.clone());
                    UUID fbId = fb.getUniqueId();
                    METEOR_FIREBALLS.add(fbId);
                    Vars.setTemp("-MeteorProjectileVictim::" + fbId, victim);
                    Bukkit.getScheduler().runTaskLater(plugin, () -> {
                        METEOR_FIREBALLS.remove(fbId);
                        Vars.deleteTemp("-MeteorProjectileVictim::" + fbId);
                    }, 200L);
                }
            }.runTaskTimer(plugin, 10L, 10L);
        }

        static long ms(int min, int sec) {
            return min * 60_000L + sec * 1000L;
        }

        /* --- arrow ignite on shoot --- */
        @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
        public void onShootIgnite(ProjectileLaunchEvent e) {
            if (!(e.getEntity().getShooter() instanceof Player shooter)) return;
            if (Bliss.isDisabled(shooter)) return;
            if (!(e.getEntity() instanceof Arrow)) return;
            ItemStack off = shooter.getInventory().getItemInOffHand();
            if (!Bliss.isWieldingGemOrGold(off, "fire") || !Bliss.gemNotBroken(off)) return;
            if (ThreadLocalRandom.current().nextInt(100) < 15) {
                FireGemIgnition.schedule(plugin, () -> active, e, e.getEntity());
            }
        }

        /* --- silent large fireballs (never silence WindCharge / BreezeWindCharge!) --- */
        @EventHandler(priority = EventPriority.MONITOR)
        public void onShootFireball(ProjectileLaunchEvent e) {
            if (isBlissFireballEntity(e.getEntity())) {
                ((LargeFireball) e.getEntity()).setSilent(true);
            }
        }

        /* --- fireball explosion force by charge (tracked Fire Gem LargeFireballs ONLY) --- */
        @EventHandler(priority = EventPriority.HIGH)
        public void onFireballHit(ProjectileHitEvent e) {
            if (!isBlissFireballEntity(e.getEntity())) return;
            UUID projId = e.getEntity().getUniqueId();
            Double chargedPct = LAUNCHED_FIREBALLS.remove(projId);
            if (chargedPct == null) return;
            if (!(e.getEntity().getShooter() instanceof Player shooter)) return;
            float force = fireballExplosionForce(chargedPct);
            boolean breakBlocks = !Boolean.FALSE.equals(Vars.getTemp("-Options::Fireball::BreakBlocks"));
            Location at = e.getEntity().getLocation();
            fireballOwner = shooter;
            activeFireballPct = chargedPct;
            try {
                at.getWorld().createExplosion(at, force, breakBlocks, breakBlocks);
            } finally {
                fireballOwner = null;
                activeFireballPct = 0.0;
            }
        }

        /* --- meteor shower safe explosion (tracked Meteor LargeFireballs ONLY) --- */
        @EventHandler(priority = EventPriority.HIGH)
        public void onFireballSafeHit(ProjectileHitEvent e) {
            if (!isBlissFireballEntity(e.getEntity())) return;
            UUID projectileId = e.getEntity().getUniqueId();
            if (!METEOR_FIREBALLS.remove(projectileId)) return;
            Location at = e.getEntity().getLocation();
            at.getWorld().createExplosion(at, 1.21f, false, false);
        }

        /* --- meteor victim damage on hit (tracked Meteor LargeFireballs ONLY) --- */
        @EventHandler(priority = EventPriority.HIGH)
        public void onMeteorHit(ProjectileHitEvent e) {
            if (!isBlissFireballEntity(e.getEntity())) return;
            UUID projectileId = e.getEntity().getUniqueId();
            Object targetObj = Vars.getTemp("-MeteorProjectileVictim::" + projectileId);
            if (!(targetObj instanceof Entity target)) return;
            if (Boolean.TRUE.equals(Vars.getTemp("-FireGemMeteorShowerEnabled"))
                    || METEOR_SHOWER_ENABLED) {
                if (target.isValid()) {
                    org.bukkit.projectiles.ProjectileSource src = e.getEntity().getShooter();
                    Entity shooter = src instanceof Entity se ? se : null;
                    if (shooter == null || !shooter.getUniqueId().equals(target.getUniqueId())) {
                        Bukkit.getScheduler().runTaskLater(plugin, () -> {
                            if (target instanceof LivingEntity le) {
                                le.setNoDamageTicks(0);
                                le.damage(1.0); // 0.5 hearts
                                le.setNoDamageTicks(0);
                            }
                            if (target instanceof Player vp) {
                                buffArmor(vp.getInventory().getHelmet());
                                buffArmor(vp.getInventory().getChestplate());
                                buffArmor(vp.getInventory().getLeggings());
                                buffArmor(vp.getInventory().getBoots());
                            }
                            Location at = target.getLocation();
                            at.getWorld().spawnParticle(Particle.FLAME, at, 8,
                                    0.2, 0.2, 0.2, 0);
                            at.getWorld().spawnParticle(Particle.SMOKE, at, 4,
                                    0.25, 0.25, 0.25, 0);
                        }, 1L);
                    }
                } else {
                    Location at = e.getEntity().getLocation();
                    at.getWorld().spawnParticle(Particle.SMOKE, at, 4,
                            0.25, 0.25, 0.25, 0);
                }
            }
            Vars.deleteTemp("-MeteorProjectileVictim::" + projectileId);
            Vars.deleteTemp("-MeteorShowerProjectile::" + projectileId);
        }

        /** add 1 to damage value of armor (damage component += 1), clamped safely. */
        static void buffArmor(ItemStack armor) {
            if (armor == null || armor.getType() == Material.AIR) return;
            int maxDur = armor.getType().getMaxDurability();
            if (maxDur <= 0) return;
            Integer dmg = armor.getData(DataComponentTypes.DAMAGE);
            armor.setData(DataComponentTypes.DAMAGE,
                    Math.min(maxDur, (dmg == null ? 0 : dmg) + 1));
        }

        /* --- death handlers (source order) --- */
        @EventHandler(priority = EventPriority.MONITOR)
        public void onDeath(PlayerDeathEvent e) {
            if (!(e.getEntity() instanceof Player victim)) return;
            Player attacker = e.getEntity().getKiller();

            // 1) crisp death message
            if (crisper != null && CRISPED.contains(victim.getUniqueId()) && attacker == null) {
                if (!victim.isInvisible()) {
                    if (!crisper.isInvisible()) {
                        e.deathMessage(Text.parse(victim.getName() + " was set ablaze by " + crisper.getName()));
                    } else {
                        e.deathMessage(Text.parse(victim.getName() + " was set ablaze by &k???"));
                    }
                } else {
                    if (!crisper.isInvisible()) {
                        e.deathMessage(Text.parse("&k??? &fwas set ablaze by " + crisper.getName()));
                    } else {
                        e.deathMessage(Text.parse("&k??? &fwas set ablaze by &k???"));
                    }
                }
            }

            // 2) meteor shower death message
            Player caster = meteorCaster;
            if (caster != null && METEOR_VICTIMS.contains(victim.getUniqueId()) && attacker == null) {
                if (!victim.isInvisible()) {
                    if (!caster.isInvisible()) {
                        e.deathMessage(Text.parse(victim.getName() + " was caught in " + caster.getName() + "'s meteor shower"));
                    } else {
                        e.deathMessage(Text.parse(victim.getName() + " was caught in &k???&f's meteor shower"));
                    }
                } else {
                    if (!caster.isInvisible()) {
                        e.deathMessage(Text.parse("&k??? &fwas caught in " + caster.getName() + "'s meteor shower"));
                    } else {
                        e.deathMessage(Text.parse("&k??? &fwas caught in &k???&f's meteor shower"));
                    }
                }
            }

            // 3) fireball charge cleanup
            UUID vuuid = victim.getUniqueId();
            BossBar bar = FIREBALL_BARS.remove(vuuid);
            if (bar != null) bar.removeViewer(victim);
            Vars.setTemp("-ChargingFireball::" + vuuid, false);
            FIREBALL_CHARGING.remove(vuuid);
            VOW_FIREBALL_CHARGING.remove(vuuid);
            FIREBALL_CAST_TICK.remove(vuuid);
            killDisplay(vuuid);

            // 4) meteor flags cleanup
            METEOR_VICTIMS.remove(vuuid);
            METEOR_LOC.remove(vuuid);

            // 5) fireball eater message
            if (attacker == null) {
                Player owner = fireballOwner;
                if (owner != null) {
                    if (!owner.isInvisible()) {
                        e.deathMessage(Text.parse(victim.getName() + " ate a fireball from " + owner.getName()));
                    } else {
                        e.deathMessage(Text.parse(victim.getName() + " ate a fireball from &k???"));
                    }
                }
            }
        }

        /* --- join: reset crisp state --- */
        @EventHandler(priority = EventPriority.MONITOR)
        public void onJoin(PlayerJoinEvent e) {
            UUID uuid = e.getPlayer().getUniqueId();
            CRISPED.remove(uuid);
            CRISPED_PLAYERS.remove(uuid);
            FIRE_CD.remove(uuid);
        }

        /* --- left click: fireball charge/launch --- */
        @EventHandler(priority = EventPriority.HIGH)
        public void onLeftClick(PlayerInteractEvent e) {
            if (e.getAction() != Action.LEFT_CLICK_AIR && e.getAction() != Action.LEFT_CLICK_BLOCK) return;
            if (e.getHand() != org.bukkit.inventory.EquipmentSlot.HAND) return;
            Player p = e.getPlayer();
            if (Bliss.isDisabled(p)) return;
            ItemStack held = p.getInventory().getItemInMainHand();
            if (!Bliss.isWieldingGemOrGold(held, "fire") || Bliss.getTier(held) != 2) return;
            if (!Bliss.gemNotBroken(held)) return;
            castFireball(p, false);
        }

        /* --- right click: campfire placement, then crisp activation --- */
        @EventHandler(priority = EventPriority.HIGH)
        public void onRightClick(PlayerInteractEvent e) {
            if (!Bliss.isPrimaryRightClick(e)) return;
            Player p = e.getPlayer();
            if (Bliss.isDisabled(p)) return;
            ItemStack held = p.getInventory().getItemInMainHand();
            boolean fireHeld = Bliss.isWieldingGemOrGold(held, "fire");

            // 1) Cozy Campfire (tier 2, held)
            if (fireHeld && Bliss.getTier(held) == 2 && Bliss.gemNotBroken(held)) {
                String key = "Campfire::" + p.getUniqueId();
                if (Bliss.canUsePower(key) && e.getClickedBlock() != null) {
                    RayTraceResult trace = p.rayTraceBlocks(5);
                    Block tb = trace != null ? trace.getHitBlock() : null;
                    if (tb != null) {
                        Block ground = tb;
                        Block cb = tb.getRelative(BlockFace.UP);
                        Material tm = tb.getType();
                        if (isPlant(tm)) {
                            cb = tb;
                            ground = tb.getRelative(BlockFace.DOWN);
                        }
                        if (isPlant(ground.getType())) {
                            cb = ground;
                            ground = ground.getRelative(BlockFace.DOWN);
                        }
                        if (ground.getType().isSolid() && isAirOrPlant(cb.getType())) {
                            removeCurrentCampfire(p);
                            cb.setType(Material.SOUL_CAMPFIRE);
                            p.sendMessage(Text.mm("<##FE8120>🔮 <##B8FFFB>You have used &f🥾<##FE8120>Cozy Campfire <##B8FFFB>skill!"));
                            Bliss.blissSetCooldown(key, 120_000L, p);

                            String activeKey = "CampfireActive::" + p.getUniqueId();
                            Bliss.setDCooldown(activeKey, 600_000L);
                            String message = BlissGemOps.getCampfireCooldown(activeKey);

                            Location standLoc = cb.getLocation().add(0, -1.5, 0);
                            ArmorStand stand = standLoc.getWorld().spawn(standLoc, ArmorStand.class);
                            CAMP_STAND.put(p.getUniqueId(), stand);
                            stand.customName(Text.mm("&a" + message));
                            stand.setGravity(false);
                            stand.setVisible(false);
                            stand.setMarker(true);
                            stand.setPersistent(false);
                            stand.setCustomNameVisible(true);
                            stand.setInvulnerable(true);
                            CAMP_LOC.put(p.getUniqueId(), cb.getLocation());

                            Location pl = cb.getLocation().add(0.5, 0.01, 0.5);
                            startCampfireLoop(p, cb, pl);
                        }
                    }
                }
            }

            // 2) Crisp activation (offhand fire gem, double click)
            if (Bliss.isWieldingGemOrGold(p.getInventory().getItemInOffHand(), "fire")) {
                String crispKey = "Crisp::" + p.getUniqueId();
                if (Bliss.canUsePower(crispKey)
                        && Bliss.gemNotBroken(p.getInventory().getItemInOffHand())
                        && Bliss.handCheck(held)) {
                    UUID uuid = p.getUniqueId();
                    Long last = FIRE_DBC.get(uuid);
                    long now = System.currentTimeMillis();
                    if (FireCrispRules.doubleClick(last, now)) {
                        FIRE_DBC.remove(uuid);
                        startCrisp(p);
                    } else {
                        FIRE_DBC.put(uuid, now);
                    }
                } else if (!Bliss.canUsePower(crispKey)) {
                    p.sendMessage(Text.mm("<##FE8120>🔮 &f🥾<##FF686F>Crisp is on cooldown for "
                            + Bliss.getCooldownSeconds(crispKey) + "s"));
                }
            }
        }

        static boolean isPlant(Material m) {
            return m == Material.SHORT_GRASS || m == Material.TALL_GRASS
                    || m == Material.FERN || m == Material.LARGE_FERN
                    || m == Material.DEAD_BUSH || m == Material.SEAGRASS;
        }

        static boolean isAirOrPlant(Material m) {
            return m == Material.AIR || isPlant(m);
        }

        /* --- crisp activation sequence --- */
        void startCrisp(Player player) {
            if (crispActiveGlobal) {
                Text.send(player, "&cA Crisp effect is already active. Please wait for it to finish.");
                return;
            }
            UUID uuid = player.getUniqueId();
            Bliss.setDCooldown("Crisp::" + uuid, 50_000L);
            crisper = player;
            player.sendMessage(Text.mm("<##FE8120>🔮<##FF686F> You used &f🥾<##FE8120>Crisp Ability"));
            player.playSound(player.getLocation(), Sound.ENTITY_FIREWORK_ROCKET_BLAST, 1f, 0.1f);
            Location loc = player.getLocation();
            loc.setX(Math.floor(loc.getX()) + 0.5);
            loc.setZ(Math.floor(loc.getZ()) + 0.5);
            CRISP_LOC.put(uuid, loc);
            CRISP_ACTIVE.add(uuid);
            if (!CRISP_ACTIVE_PLAYERS.contains(uuid)) CRISP_ACTIVE_PLAYERS.add(uuid);
            double circleRadius = 5;
            crispActiveGlobal = true;

            int frames = 14;
            int shellsPerBlock = 3;
            int totalShells = (int) (5 * shellsPerBlock);
            int scanRadius = 6;

            // scan blocks into shells/categories
            Map<Integer, List<Block>> stepBlocks = new HashMap<>();
            Map<String, String> cat = new HashMap<>();
            Map<String, BlockData> origData = new HashMap<>();
            Map<String, BlockData> writtenData = new HashMap<>();
            Map<String, String> protectedName = new HashMap<>();
            List<Location> allCrispBlocks = new ArrayList<>();
            int[] conversionErrors = {0};
            FireCrispLifecycle lifecycle = new FireCrispLifecycle(() -> {
                // restore blocks
                CRISPED.clear();
                CRISPED_PLAYERS.clear();
                int skipped = 0, errors = 0;
                for (Location blockLoc : allCrispBlocks) {
                    String blockKey = blockLoc.getBlockX() + "," + blockLoc.getBlockY() + "," + blockLoc.getBlockZ();
                    try {
                        BlockData written = writtenData.get(blockKey);
                        if (written != null) {
                            World world = blockLoc.getWorld();
                            if (world.isChunkLoaded(blockLoc.getBlockX() >> 4, blockLoc.getBlockZ() >> 4)
                                    && FireCrispBlockRules.mayWrite(true, written, blockLoc.getBlock().getBlockData())) {
                                blockLoc.getBlock().setBlockData(origData.get(blockKey), false);
                            } else skipped++;
                        }
                    } catch (RuntimeException ex) { errors++; }
                    try {
                        String name = protectedName.get(blockKey);
                        if (name != null) Vars.setTemp(name, false);
                    } catch (RuntimeException ex) { errors++; }
                }
                crisper = null;
                CRISP_LOC.remove(uuid);
                CRISP_ACTIVE.remove(uuid);
                CRISP_ACTIVE_PLAYERS.remove(uuid);
                crispActiveGlobal = false;
                crispLifecycle = null;
                Bliss.blissSetCooldown("Crisp::" + uuid, 30_000L, player);
                if (skipped > 0 || errors > 0 || conversionErrors[0] > 0) {
                    plugin.getLogger().warning("Fire Crisp for " + uuid + " skipped " + skipped
                            + " changed/unloaded restoration blocks; conversion errors: " + conversionErrors[0]
                            + ", cleanup errors: " + errors + ". Review the area.");
                    try { if (player.isOnline()) Text.send(player, "&cCrisp could not fully confirm restoration. Ask an operator to review the area."); }
                    catch (RuntimeException ex) { plugin.getLogger().warning("Crisp warning failed: " + ex.getMessage()); }
                }
            }, ex -> plugin.getLogger().warning("Fire Crisp cleanup failed: " + ex.getMessage()));
            crispLifecycle = lifecycle;
            try {
                World w = loc.getWorld();
                for (int x = -scanRadius; x <= scanRadius; x++) {
                    for (int y = -scanRadius; y <= scanRadius; y++) {
                        for (int z = -scanRadius; z <= scanRadius; z++) {
                            int bx = loc.getBlockX() + x, bz = loc.getBlockZ() + z;
                            if (!w.isChunkLoaded(bx >> 4, bz >> 4)) continue;
                            Block block = w.getBlockAt(bx, loc.getBlockY() + y, bz);
                            Location blockLoc = block.getLocation();
                            double dx = (Math.floor(blockLoc.getX()) + 0.5) - loc.getX();
                            double dy = (Math.floor(blockLoc.getY()) + 0.5) - loc.getY();
                            double dz = (Math.floor(blockLoc.getZ()) + 0.5) - loc.getZ();
                            double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
                            int shell = (int) Math.ceil(distance * shellsPerBlock);
                            if (shell < 1) shell = 1;
                            if (shell > totalShells) continue;
                            String blockKey = block.getX() + "," + block.getY() + "," + block.getZ();
                            protectedName.put(blockKey, unbreakableKey(block));
                            allCrispBlocks.add(blockLoc);
                            Vars.setTemp(unbreakableKey(block), true);
                            if (block.getType() == Material.AIR) continue;
                            String c = categorize(block);
                            if (c.isEmpty()) continue;
                            cat.put(blockKey, c);
                            origData.put(blockKey, block.getBlockData());
                            int step = (int) Math.ceil((shell * (double) frames) / totalShells);
                            stepBlocks.computeIfAbsent(step, k -> new ArrayList<>()).add(block);
                        }
                    }
                }

                Location loc2 = loc.clone().add(0, 0.2, 0);
                FireVisualGuard visuals = new FireVisualGuard(ex -> plugin.getLogger().warning(
                        "Fire Crisp particles stopped for " + uuid + ": " + ex.getMessage()));
                // 14 conversion frames, 1 tick each
                var conversionTask = new org.bukkit.scheduler.BukkitRunnable() {
                    int step = 0;

                    @Override
                    public void run() {
                        try { advance(); }
                        catch (RuntimeException ex) {
                            plugin.getLogger().warning("Fire Crisp conversion stopped: " + ex.getMessage());
                            lifecycle.finish();
                        }
                    }
                    private void advance() {
                        step++;
                        List<Block> blocks = stepBlocks.get(step);
                        if (blocks != null) {
                            for (Block block : blocks) {
                                String blockKey = block.getX() + "," + block.getY() + "," + block.getZ();
                                try {
                                    String c = cat.get(blockKey);
                                    if (c == null || !block.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4)
                                            || !FireCrispBlockRules.mayWrite(true, origData.get(blockKey), block.getBlockData())) continue;
                                    switch (c) {
                                        case "water" -> block.setType(Material.AIR);
                                        case "plant" -> block.setType(Math.random() < 0.5
                                                ? Material.CRIMSON_ROOTS : Material.WARPED_ROOTS);
                                        case "tall" -> block.setType(Math.random() < 0.5
                                                ? Material.TWISTING_VINES : Material.WEEPING_VINES);
                                        case "leaves" -> block.setType(Math.random() < 0.5
                                                ? Material.NETHER_WART_BLOCK : Material.WARPED_WART_BLOCK);
                                        case "ground" -> {
                                            int roll = ThreadLocalRandom.current().nextInt(1, 101);
                                            if (roll <= 45) block.setType(Material.NETHERRACK);
                                            else if (roll <= 75) block.setType(Material.MAGMA_BLOCK);
                                            else block.setType(Material.BASALT);
                                        }
                                        case "wood" -> block.setType(Math.random() < 0.5
                                                ? Material.CRIMSON_STEM : Material.WARPED_STEM);
                                        default -> { }
                                    }
                                    writtenData.put(blockKey, block.getBlockData().clone());
                                } catch (RuntimeException ex) { conversionErrors[0]++; }
                            }
                        }
                        double curR = (circleRadius * (double) step) / frames;
                        visuals.run(() -> crispPulse(curR, loc2));
                        if (step >= frames) {
                            cancel();
                            // 225 rotating ring pulses, one every 2 ticks.
                            var ringTask = new org.bukkit.scheduler.BukkitRunnable() {
                                int ring = 0;

                                @Override
                                public void run() {
                                    try { advanceRing(); }
                                    catch (RuntimeException ex) {
                                        plugin.getLogger().warning("Fire Crisp ring stopped: " + ex.getMessage());
                                        lifecycle.finish();
                                    }
                                }
                                private void advanceRing() {
                                    double spin = (ring * 3.0) % 360;
                                    visuals.run(() -> crispRing(circleRadius, loc2, spin));
                                    ring++;
                                    if (ring >= 225) {
                                        cancel();
                                        lifecycle.finish();
                                    }
                                }
                            };
                            try { lifecycle.track(ringTask.runTaskTimer(plugin, 2L, 2L)::cancel); }
                            catch (RuntimeException ex) {
                                plugin.getLogger().warning("Fire Crisp ring could not start: " + ex.getMessage());
                                lifecycle.finish();
                            }
                        }
                    }
                };
                lifecycle.track(conversionTask.runTaskTimer(plugin, 1L, 1L)::cancel);
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("Fire Crisp setup failed: " + ex.getMessage());
                lifecycle.finish();
            }
        }

        static String categorize(Block block) {
            Material m = block.getType();
            if (m == Material.WATER) return "water";
            String plant = FireCrispRules.plantCategory(m.name());
            if (!plant.isEmpty()) return plant;
            if (Tag.LEAVES.isTagged(block.getType())) return "leaves";
            if (m == Material.GRASS_BLOCK || m == Material.STONE || m == Material.DIRT
                    || m == Material.MUD || Tag.SAND.isTagged(block.getType())
                    || m == Material.GRAVEL || m == Material.DEEPSLATE) return "ground";
            if (Tag.LOGS.isTagged(block.getType()) || Tag.PLANKS.isTagged(block.getType())) return "wood";
            return "";
        }

        /* --- campfire placement loop (9000 ticks) --- */
        void startCampfireLoop(Player player, Block cb, Location pl) {
            UUID uuid = player.getUniqueId();
            double campRadius = 4;
            int growTicks = 40;
            FireVisualGuard visuals = new FireVisualGuard(ex -> plugin.getLogger().warning(
                    "Cozy Campfire particles stopped for " + uuid + ": " + ex.getMessage()));
            int taskId = new org.bukkit.scheduler.BukkitRunnable() {
                int t = 0;

                @Override
                public void run() {
                    ArmorStand stand = CAMP_STAND.get(uuid);
                    Location camp = CAMP_LOC.get(uuid);
                    if (stand == null || !stand.isValid()) { cancel(); CAMP_TASKS.remove(uuid); return; }
                    if (cb.getType() != Material.SOUL_CAMPFIRE || camp == null) {
                        stand.remove();
                        CAMP_STAND.remove(uuid);
                        CAMP_LOC.remove(uuid);
                        cancel();
                        CAMP_TASKS.remove(uuid);
                        return;
                    }
                    visuals.run(() -> campfireOrbit(pl, t));
                    double pulseRadius;
                    if (t < growTicks) {
                        double frame = t + 1;
                        pulseRadius = campRadius * (frame / 40.0);
                    } else {
                        int pulseTick = (t - growTicks) % 40;
                        double frame = pulseTick + 1;
                        pulseRadius = campRadius * (frame / 40.0);
                        if (t % 20 == 0) cosyTimer(player, campRadius, visuals);
                    }
                    visuals.run(() -> campfireCircleExpansion(pl, pulseRadius));
                    t++;
                    if (t >= 9000) {
                        cancel();
                        CAMP_TASKS.remove(uuid);
                    }
                }
            }.runTaskTimer(plugin, 1L, 1L).getTaskId();
            CAMP_TASKS.put(uuid, taskId);
        }

        /* --- campfire cleanup on break/explode/physics + unbreakable flags --- */
        @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
        public void onBreak(BlockBreakEvent e) {
            // 1) soul campfire broken → remove matching owner camps
            if (e.getBlock().getType() == Material.SOUL_CAMPFIRE) {
                for (Player pl : Bukkit.getOnlinePlayers()) removeCampfire(pl, e.getBlock());
            }
            // 2) meteor shower center: no breaking near it
            if (METEOR_SHOWER_ENABLED) {
                for (Player pl : Bukkit.getOnlinePlayers()) {
                    Object center = Vars.getTemp("-MeteorShowerCenter::" + pl.getUniqueId());
                    if (center instanceof Location c && c.getWorld() != null
                            && c.getWorld().equals(e.getBlock().getWorld())
                            && c.distance(e.getBlock().getLocation()) <= 13) {
                        e.setCancelled(true);
                        return;
                    }
                }
            }
            // 3) crisp/life unbreakable flags (Skript block keys)
            Block block = e.getBlock();
            if (block.getType() != Material.COBWEB) {
                if (Boolean.TRUE.equals(Vars.getTemp(unbreakableKey(block)))) {
                    if (crispActiveGlobal) {
                        e.setCancelled(true);
                    } else {
                        Vars.setTemp(unbreakableKey(block), false);
                    }
                }
                String k2 = legacyKey(block, 2);
                String k3 = legacyKey(block, 3);
                if (Boolean.TRUE.equals(Vars.getTemp(k2)) || Boolean.TRUE.equals(Vars.getTemp(k3))) {
                    // lifeActive flag ({-lifeActive}) — read by name; unset → false clears flag
                    if (Boolean.TRUE.equals(Vars.getTemp("-lifeActive"))) {
                        e.setCancelled(true);
                    } else {
                        if (Boolean.TRUE.equals(Vars.getTemp(k2))) Vars.setTemp(k2, false);
                        if (Boolean.TRUE.equals(Vars.getTemp(k3))) Vars.setTemp(k3, false);
                    }
                }
            }
            // 4) soul campfire broken → cleanup by location
            if (e.getBlock().getType() == Material.SOUL_CAMPFIRE) {
                cleanupCampfireLocation(e.getBlock().getLocation());
            }
        }

        /** Skript keys {-unbreakable2::%block%} / {-unbreakable3::%block%}. */
        static String legacyKey(Block b, int n) {
            return "-unbreakable" + n + "::" + blockString(b);
        }

        @EventHandler(priority = EventPriority.HIGH)
        public void onExplode(BlockExplodeEvent e) {
            for (Block block : e.blockList()) {
                if (block.getType() == Material.SOUL_CAMPFIRE) {
                    cleanupCampfireLocation(block.getLocation());
                }
            }
        }

        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        public void onPhysics(BlockPhysicsEvent e) {
            if (e.getBlock().getType() != Material.SOUL_CAMPFIRE) return;
            Block block = e.getBlock();
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (block.getType() != Material.SOUL_CAMPFIRE) {
                    cleanupCampfireLocation(block.getLocation());
                }
            }, 1L);
        }

        /* --- ignite protection near speed storms --- */
        @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
        public void onIgnite(BlockIgniteEvent e) {
            for (Player pl : Bukkit.getOnlinePlayers()) {
                Object loc = Vars.getTemp("-SpeedStormLoc::" + pl.getUniqueId());
                if (loc instanceof Location l && l.getWorld() != null
                        && l.getWorld().equals(e.getBlock().getWorld())
                        && l.distance(e.getBlock().getLocation()) <= 13) {
                    e.setCancelled(true);
                    return;
                }
            }
        }

        /* --- cleanup invulnerability, displays, and charging state on quit --- */
        @EventHandler
        public void onQuit(org.bukkit.event.player.PlayerQuitEvent e) {
            Player p = e.getPlayer();
            UUID uuid = p.getUniqueId();
            if (INVULN_PLAYERS.remove(uuid)) {
                p.setInvulnerable(false);
            }
            FIREBALL_CHARGING.remove(uuid);
            VOW_FIREBALL_CHARGING.remove(uuid);
            FIREBALL_CAST_TICK.remove(uuid);
            Vars.deleteTemp("-ChargingFireball::" + uuid);
            ItemDisplay disp = FIRE_DISPLAYS.remove(uuid);
            if (disp != null && disp.isValid()) {
                disp.remove();
            }
            BossBar bar = FIREBALL_BARS.remove(uuid);
            if (bar != null) {
                bar.removeViewer(p);
            }
        }


    }
}
