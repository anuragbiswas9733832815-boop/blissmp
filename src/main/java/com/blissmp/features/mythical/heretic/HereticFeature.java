package com.blissmp.features.mythical.heretic;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.features.ActionBarsFeature;
import com.blissmp.features.gems.speed.SpeedGemFeature;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Firework;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Conversion of {@code Mythical/heretic.sk} — the Heretic Mythic Gem:
 * <ul>
 *   <li>2-charge Blood Saw left-click projectile with 4 bounces, spinning
 *       {@link ItemDisplay} (CMD 22), mist aura, and 0.28s double-click
 *       charged Blood Saw that triggers a Blood Fountain on bounce/hit;</li>
 *   <li>Blood Fountain (300-tick arena with core vortex, viewer-facing
 *       4-strand soul-flame helix, 6-lobe shockwave rings, inward flames,
 *       puddle, 2-block bleeding zone, and 6-block arcing blood-throw
 *       projectiles);</li>
 *   <li>Blood Crash &amp; Blood Link right-click chain ({@link HereticBloodLink});</li>
 *   <li>Offhand passives: Enduring Strength (16m Strength I / 8m Strength II),
 *       Bleeding (+50% melee damage), Ground Crit (+50% melee damage + 48
 *       crit particles), and Hardening (caps incoming hit damage at 6.5 hearts).</li>
 * </ul>
 */
public final class HereticFeature implements Feature {

    private static final BlockData REDSTONE_DATA =
            Material.REDSTONE_BLOCK.createBlockData();

    private BlissMP plugin;
    private HereticBloodLink bloodLink;
    private final List<BukkitTask> tasks = new ArrayList<>();

    // Enduring Strength tracking (uuid -> last seen amplifier)
    private final Map<UUID, Integer> enduringStrengthAmp = new HashMap<>();

    // Bleeding state (uuid -> seconds remaining)
    private final Map<UUID, Integer> bleedingSeconds = new HashMap<>();
    private final Set<UUID> bleedingFountainRefresh = new HashSet<>();
    private final Map<UUID, UUID> bleedFountainOwner = new HashMap<>();

    // Blood Saw projectiles (saw entity uuid -> state)
    private final Map<UUID, BloodSawState> activeSaws = new HashMap<>();
    private final Map<UUID, UUID> lastSawByOwner = new HashMap<>();
    private final Map<UUID, Long> lastSawAtMs = new HashMap<>();
    private final Set<UUID> fountainArmed = new HashSet<>();

    // Blood Fountains (owner uuid -> state)
    private final Map<UUID, FountainState> activeFountains = new HashMap<>();
    private final Set<UUID> fountainDamageLock = new HashSet<>();

    @Override
    public String name() {
        return "Mythical/heretic.sk";
    }

    private Listener listener;

    @Override
    public void enable(BlissMP plugin) {
        this.plugin = plugin;
        this.bloodLink = new HereticBloodLink(plugin, this);

        for (Player p : Bukkit.getOnlinePlayers()) {
            initPlayerVars(p, false);
        }

        this.listener = new HereticListener();
        plugin.getServer().getPluginManager().registerEvents(
                this.listener, plugin);

        tasks.add(Bukkit.getScheduler().runTaskTimer(plugin, this::tick1, 1L, 1L));
        tasks.add(Bukkit.getScheduler().runTaskTimer(plugin, this::tick2, 2L, 2L));
        tasks.add(Bukkit.getScheduler().runTaskTimer(plugin, this::tick5, 5L, 5L));
        tasks.add(Bukkit.getScheduler().runTaskTimer(plugin, this::tick20, 20L, 20L));
    }

    @Override
    public void disable() {
        if (listener != null) {
            HandlerList.unregisterAll(listener);
            listener = null;
        }
        for (BukkitTask t : tasks) {
            t.cancel();
        }
        tasks.clear();
        for (UUID sawId : new ArrayList<>(activeSaws.keySet())) {
            cleanupBloodSaw(sawId);
        }
        for (UUID ownerId : new ArrayList<>(activeFountains.keySet())) {
            cleanupFountain(ownerId);
        }
        if (bloodLink != null) {
            bloodLink.cleanupAll();
        }
        bleedingSeconds.clear();
        bleedingFountainRefresh.clear();
        bleedFountainOwner.clear();
        enduringStrengthAmp.clear();
        fountainArmed.clear();
        fountainDamageLock.clear();
    }

    // ==================================================================
    // Persistent variable helpers (keyed by player name matching ActionBarsFeature)
    // ==================================================================

    private static void initPlayerVars(Player p, boolean includeMin4) {
        String n = p.getName();
        if (!Vars.isSet("HereticCharges::" + n)) {
            Vars.set("HereticCharges::" + n, 2);
        }
        int charges = getInt("HereticCharges::" + n, 2);
        if (charges < 2) {
            if (!Vars.isSet("HereticSec1." + n) || getInt("HereticSec1." + n, 0) <= 0) {
                Vars.set("HereticSec1." + n, 15);
            }
        }
        ensureInt("HereticMin1." + n, 0);
        ensureInt("HereticSec1." + n, 0);
        ensureInt("HereticMin2." + n, 0);
        ensureInt("HereticSec2." + n, 0);
        ensureInt("HereticMin3." + n, 0);
        ensureInt("HereticSec3." + n, 0);
        if (includeMin4) {
            ensureInt("HereticMin4." + n, 0);
            ensureInt("HereticSec4." + n, 0);
        }
    }

    private static void ensureInt(String key, int def) {
        if (!Vars.isSet(key)) {
            Vars.set(key, def);
        }
    }

    private static int getInt(String key, int def) {
        Object v = Vars.get(key);
        return v instanceof Number num ? num.intValue() : def;
    }

    boolean isCooldown2(Player p) {
        return Boolean.TRUE.equals(Vars.get("Heretic.cooldown2::" + p.getName()));
    }

    void setCooldown2(Player p, boolean active, int min, int sec) {
        String n = p.getName();
        Vars.set("Heretic.cooldown2::" + n, active);
        Vars.set("HereticMin2." + n, min);
        Vars.set("HereticSec2." + n, sec);
    }

    void setCooldown2Time(Player p, int min, int sec) {
        String n = p.getName();
        Vars.set("HereticMin2." + n, min);
        Vars.set("HereticSec2." + n, sec);
    }

    private static boolean isCooldown3(Player p) {
        return Boolean.TRUE.equals(Vars.get("Heretic.cooldown3::" + p.getName()));
    }

    private static void setCooldown3(Player p, boolean active, int min, int sec) {
        String n = p.getName();
        Vars.set("Heretic.cooldown3::" + n, active);
        Vars.set("HereticMin3." + n, min);
        Vars.set("HereticSec3." + n, sec);
    }

    void clearLastBloodSaw(Player p) {
        UUID id = p.getUniqueId();
        lastSawByOwner.remove(id);
        lastSawAtMs.remove(id);
    }

    // ==================================================================
    // Core helper functions (also public for cross-feature compatibility)
    // ==================================================================

    public static Location hereticGround(Location loc) {
        Location g = loc.clone();
        for (int i = 0; i < 12; i++) {
            if (g.getBlock().getType().isSolid()) {
                break;
            }
            g.subtract(0, 1, 0);
        }
        if (!g.getBlock().getType().isSolid()) {
            return loc.clone();
        }
        return new Location(loc.getWorld(), loc.getX(),
                Math.floor(g.getY()) + 1.0, loc.getZ());
    }

    public static boolean hereticCanAffect(Player owner, Player target) {
        if (target == null || owner == null || target.equals(owner)) {
            return false;
        }
        return !Bliss.isTrusted(owner, target);
    }

    public static boolean hereticHasGemInHand(Player p) {
        if (p == null || !p.isOnline()) {
            return false;
        }
        return Bliss.mythicIsGem(p.getInventory().getItemInMainHand(), "heretic")
                || Bliss.mythicIsGem(p.getInventory().getItemInOffHand(), "heretic");
    }

    public static String mythicGemType(ItemStack item) {
        if (Bliss.mythicIsGem(item, "heretic")) {
            return "heretic";
        }
        if (Bliss.mythicIsGem(item, "auratus")) {
            return "auratus";
        }
        return "none";
    }

    public void applyBleeding(Player target, int seconds) {
        if (target == null || !target.isOnline() || seconds <= 0) {
            return;
        }
        UUID id = target.getUniqueId();
        Integer cur = bleedingSeconds.get(id);
        if (cur != null && cur > seconds) {
            return;
        }
        bleedingSeconds.put(id, seconds);
    }

    void clearBleeding(Player target) {
        UUID id = target.getUniqueId();
        bleedingSeconds.remove(id);
        bleedingFountainRefresh.remove(id);
        bleedFountainOwner.remove(id);
    }

    void clearBleedFountain(Player target) {
        bleedFountainOwner.remove(target.getUniqueId());
    }

    public static void hereticBloodsawArmorDamage(Player target, int amount) {
        ItemStack[] armor = target.getInventory().getArmorContents();
        boolean changed = false;
        for (int i = 0; i < armor.length; i++) {
            ItemStack piece = armor[i];
            if (piece == null || piece.getType().isAir()) {
                continue;
            }
            ItemMeta meta = piece.getItemMeta();
            if (meta instanceof Damageable dmg) {
                int max = piece.getType().getMaxDurability();
                if (max > 0) {
                    int next = dmg.getDamage() + amount;
                    if (next >= max) {
                        next = Math.max(0, max - 6);
                    }
                    dmg.setDamage(next);
                    piece.setItemMeta(meta);
                    changed = true;
                }
            }
        }
        if (changed) {
            target.getInventory().setArmorContents(armor);
        }
    }

    // ==================================================================
    // Periodic tasks (20t, 5t, 2t, 1t)
    // ==================================================================

    private void tick20() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            String n = p.getName();
            if (!Vars.isSet("HereticSec1." + n)) {
                Vars.set("HereticSec1." + n, 0);
            }
            if (!Vars.isSet("HereticCharges::" + n)) {
                Vars.set("HereticCharges::" + n, 2);
            }
            int charges = getInt("HereticCharges::" + n, 2);
            int sec1 = getInt("HereticSec1." + n, 0);

            if (charges < 2) {
                if (sec1 <= 0) {
                    Vars.set("HereticSec1." + n, 15);
                    if (!isCooldown3(p)) {
                        ActionBarsFeature.cooldownReset(p, 15);
                    }
                } else {
                    sec1--;
                    Vars.set("HereticSec1." + n, sec1);
                    if (sec1 <= 0) {
                        charges++;
                        Vars.set("HereticCharges::" + n, charges);
                        if (charges < 2) {
                            Vars.set("HereticSec1." + n, 15);
                            if (!isCooldown3(p)) {
                                ActionBarsFeature.cooldownReset(p, 15);
                            }
                        } else {
                            Vars.set("HereticSec1." + n, 0);
                        }
                    }
                }
            } else {
                Vars.set("HereticSec1." + n, 0);
            }

            // Cooldown 2 (Blood Link)
            int min2 = getInt("HereticMin2." + n, 0);
            int sec2 = getInt("HereticSec2." + n, 0);
            if (sec2 > 0) {
                sec2--;
            }
            if (min2 > 0 && sec2 <= 0) {
                min2--;
                if (min2 > 0) {
                    sec2 = 59;
                }
            }
            Vars.set("HereticMin2." + n, min2);
            Vars.set("HereticSec2." + n, sec2);
            if (min2 <= 0 && sec2 <= 0) {
                Vars.set("Heretic.cooldown2::" + n, false);
            }

            // Cooldown 3 (Blood Fountain)
            int min3 = getInt("HereticMin3." + n, 0);
            int sec3 = getInt("HereticSec3." + n, 0);
            if (sec3 > 0) {
                sec3--;
            }
            if (min3 > 0 && sec3 <= 0) {
                min3--;
                if (min3 > 0) {
                    sec3 = 59;
                }
            }
            Vars.set("HereticMin3." + n, min3);
            Vars.set("HereticSec3." + n, sec3);
            if (min3 <= 0 && sec3 <= 0) {
                Vars.set("Heretic.cooldown3::" + n, false);
                fountainArmed.remove(p.getUniqueId());
            }

            // Cooldown 4
            int min4 = getInt("HereticMin4." + n, 0);
            int sec4 = getInt("HereticSec4." + n, 0);
            if (sec4 > 0) {
                sec4--;
            }
            if (min4 > 0 && sec4 <= 0) {
                min4--;
                if (min4 > 0) {
                    sec4 = 59;
                }
            }
            Vars.set("HereticMin4." + n, min4);
            Vars.set("HereticSec4." + n, sec4);
        }

        // Bleeding countdown
        Iterator<Map.Entry<UUID, Integer>> bit = bleedingSeconds.entrySet().iterator();
        while (bit.hasNext()) {
            Map.Entry<UUID, Integer> e = bit.next();
            UUID id = e.getKey();
            Player p = Bukkit.getPlayer(id);
            if (p == null || !p.isOnline()) {
                bit.remove();
                bleedingFountainRefresh.remove(id);
                bleedFountainOwner.remove(id);
                continue;
            }
            if (bleedingFountainRefresh.remove(id)) {
                continue;
            }
            int next = e.getValue() - 1;
            if (next <= 0) {
                bit.remove();
                bleedFountainOwner.remove(id);
            } else {
                e.setValue(next);
            }
        }
    }

    private void tick5() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            UUID id = p.getUniqueId();
            if (!Bliss.mythicIsGem(p.getInventory().getItemInOffHand(), "heretic")) {
                enduringStrengthAmp.remove(id);
                continue;
            }
            PotionEffect active = p.getPotionEffect(PotionEffectType.STRENGTH);
            if (active == null) {
                enduringStrengthAmp.remove(id);
                continue;
            }
            int amp = active.getAmplifier();
            Integer prev = enduringStrengthAmp.get(id);
            if (prev != null && prev == amp) {
                continue;
            }
            if (amp == 0) {
                p.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH,
                        16 * 60 * 20, 0, active.isAmbient(), active.hasParticles(),
                        active.hasIcon()));
                enduringStrengthAmp.put(id, 0);
            } else if (amp == 1) {
                p.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH,
                        8 * 60 * 20, 1, active.isAmbient(), active.hasParticles(),
                        active.hasIcon()));
                enduringStrengthAmp.put(id, 1);
            } else {
                enduringStrengthAmp.put(id, amp);
            }
        }
    }

    private void tick2() {
        if (bleedingSeconds.isEmpty()) {
            return;
        }
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        Particle.DustOptions bright = new Particle.DustOptions(Color.fromRGB(255, 0, 18), 1.0f);
        Particle.DustOptions dark = new Particle.DustOptions(Color.fromRGB(190, 0, 12), 1.0f);

        Iterator<Map.Entry<UUID, Integer>> it = bleedingSeconds.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Integer> e = it.next();
            Player p = Bukkit.getPlayer(e.getKey());
            if (p == null || !p.isOnline() || e.getValue() <= 0) {
                it.remove();
                bleedFountainOwner.remove(e.getKey());
                continue;
            }
            Location base = p.getLocation();
            World w = base.getWorld();
            double by = base.getY() + 0.08;
            for (int i = 0; i < 4; i++) {
                double px = base.getX() + rng.nextDouble(-0.42, 0.42);
                double py = by + rng.nextDouble(0.12, 1.82);
                double pz = base.getZ() + rng.nextDouble(-0.42, 0.42);
                w.spawnParticle(Particle.DUST, px, py, pz, 1, 0, 0, 0, 0,
                        rng.nextInt(3) == 0 ? bright : dark);
                w.spawnParticle(Particle.BLOCK, px, py, pz, 1, 0, 0, 0, 0, REDSTONE_DATA);
            }
        }
    }

    private void tick1() {
        if (!activeSaws.isEmpty()) {
            for (UUID sawId : new ArrayList<>(activeSaws.keySet())) {
                updateBloodSaw(sawId);
            }
        }
        if (!activeFountains.isEmpty()) {
            for (UUID ownerId : new ArrayList<>(activeFountains.keySet())) {
                tickFountain(ownerId);
            }
        }
        bloodLink.tick();
    }

    // ==================================================================
    // Blood Saw subsystem
    // ==================================================================

    private static ItemStack sawParticleItem() {
        ItemStack it = new ItemStack(Material.COMMAND_BLOCK);
        ItemMeta meta = it.getItemMeta();
        if (meta != null) {
            Bliss.setCustomModelData(meta, 22);
            it.setItemMeta(meta);
        }
        return it;
    }

    private static ItemDisplay createBloodSawDisplay(Location loc, float scale) {
        ItemStack item = sawParticleItem();
        return loc.getWorld().spawn(loc, ItemDisplay.class, d -> {
            d.setPersistent(false);
            d.setItemStack(item);
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            d.setTransformation(new Transformation(
                    new Vector3f(0, 0, 0),
                    new Quaternionf(),
                    new Vector3f(scale, scale, scale),
                    new Quaternionf()));
            d.setInterpolationDuration(1);
            d.setInterpolationDelay(0);
            d.setTeleportDuration(1);
            d.setBrightness(new Display.Brightness(15, 15));
        });
    }

    private static void spinBloodSawDisplay(ItemDisplay display, float baseYaw,
                                            float basePitch, float spinDegrees) {
        if (display == null || display.isDead() || !display.isValid()) {
            return;
        }
        display.setRotation(baseYaw, basePitch);
        Transformation cur = display.getTransformation();
        display.setTransformation(new Transformation(
                cur.getTranslation(),
                new Quaternionf().fromAxisAngleDeg(0, 1, 0, spinDegrees),
                cur.getScale(),
                cur.getRightRotation()));
        display.setInterpolationDuration(2);
        display.setInterpolationDelay(0);
        display.setTeleportDuration(1);
    }

    private void launchBloodSaw(Player p) {
        if (!Bliss.mythicIsGem(p.getInventory().getItemInMainHand(), "heretic")) {
            return;
        }
        Location eye = p.getEyeLocation();
        Vector dir = HereticBloodLink.unitOrZ(eye.getDirection());
        Location loc = eye.clone().add(dir.clone().multiply(0.32)).subtract(0, 0.26, 0);

        ItemDisplay saw = createBloodSawDisplay(loc, 1.56f);
        UUID sawId = saw.getUniqueId();
        spinBloodSawDisplay(saw, yawOf(dir), pitchOf(dir), 0f);

        BloodSawState st = new BloodSawState(sawId, saw, p.getUniqueId(),
                dir.clone(), dir.clone(), loc.clone());
        activeSaws.put(sawId, st);
        lastSawByOwner.put(p.getUniqueId(), sawId);
        lastSawAtMs.put(p.getUniqueId(), System.currentTimeMillis());
    }

    private void cleanupBloodSaw(UUID sawId) {
        BloodSawState st = activeSaws.remove(sawId);
        if (st == null) {
            return;
        }
        if (sawId.equals(lastSawByOwner.get(st.ownerId))) {
            lastSawByOwner.remove(st.ownerId);
            lastSawAtMs.remove(st.ownerId);
        }
        if (st.entity != null && !st.entity.isDead()) {
            st.entity.remove();
        }
    }

    private static void applyBloodSawKnockback(LivingEntity target,
                                               Vector dir, int bounce) {
        Vector facing = HereticBloodLink.unitOrZ(dir);
        double strength = Math.min(2.50, 1.20 + bounce * 0.35);
        target.setVelocity(new Vector(
                facing.getX() * strength,
                facing.getY() * strength + 0.12,
                facing.getZ() * strength));
    }

    private void updateBloodSaw(UUID sawId) {
        BloodSawState st = activeSaws.get(sawId);
        if (st == null || st.entity == null || st.entity.isDead()
                || !st.entity.isValid() || st.life <= 0) {
            cleanupBloodSaw(sawId);
            return;
        }
        Player owner = Bukkit.getPlayer(st.ownerId);
        if (owner == null) {
            cleanupBloodSaw(sawId);
            return;
        }
        World w = st.loc.getWorld();
        if (w == null) {
            cleanupBloodSaw(sawId);
            return;
        }

        double micro = st.speed / 12.0;
        boolean fountainTriggered = false;
        boolean bounceLimitReached = false;
        Map<Long, Boolean> solidCache = new HashMap<>();
        ThreadLocalRandom rng = ThreadLocalRandom.current();

        for (int step = 0; step < 12; step++) {
            Location stepLoc = st.loc.clone().add(
                    st.dir.getX() * micro, st.dir.getY() * micro, st.dir.getZ() * micro);
            boolean hitX = isSolidCached(w, solidCache,
                    st.loc.getX() + st.dir.getX() * micro, st.loc.getY(), st.loc.getZ());
            boolean hitY = isSolidCached(w, solidCache,
                    st.loc.getX(), st.loc.getY() + st.dir.getY() * micro, st.loc.getZ());
            boolean hitZ = isSolidCached(w, solidCache,
                    st.loc.getX(), st.loc.getY(), st.loc.getZ() + st.dir.getZ() * micro);

            if (isSolidCached(w, solidCache, stepLoc.getX(), stepLoc.getY(), stepLoc.getZ())) {
                double ax = Math.abs(st.dir.getX());
                double ay = Math.abs(st.dir.getY());
                double az = Math.abs(st.dir.getZ());
                if (ax >= ay && ax >= az) {
                    hitX = true;
                } else if (ay >= az) {
                    hitY = true;
                } else {
                    hitZ = true;
                }
            }
            if (isSolidCached(w, solidCache, stepLoc.getX() + 0.30, stepLoc.getY(), stepLoc.getZ())
                    || isSolidCached(w, solidCache, stepLoc.getX() - 0.30, stepLoc.getY(), stepLoc.getZ())) {
                hitX = true;
            }
            if (isSolidCached(w, solidCache, stepLoc.getX(), stepLoc.getY(), stepLoc.getZ() + 0.30)
                    || isSolidCached(w, solidCache, stepLoc.getX(), stepLoc.getY(), stepLoc.getZ() - 0.30)) {
                hitZ = true;
            }
            if (isSolidCached(w, solidCache, stepLoc.getX(), stepLoc.getY() + 0.22, stepLoc.getZ())
                    || isSolidCached(w, solidCache, stepLoc.getX(), stepLoc.getY() - 0.22, stepLoc.getZ())) {
                hitY = true;
            }

            if (hitX || hitY || hitZ) {
                if (st.bounces >= st.maxBounces) {
                    cleanupBloodSaw(sawId);
                    bounceLimitReached = true;
                    break;
                }
                if (hitX) {
                    st.dir.setX(-st.dir.getX());
                }
                if (hitY) {
                    st.dir.setY(-st.dir.getY());
                }
                if (hitZ) {
                    st.dir.setZ(-st.dir.getZ());
                }
                if (st.dir.lengthSquared() > 0.0001) {
                    st.dir.normalize();
                }
                if (!st.charged) {
                    w.playSound(st.entity.getLocation(),
                            "bliss:strength.fracture.impact", 0.6f, 1.0f);
                    for (int i = 0; i < 26; i++) {
                        w.spawnParticle(Particle.SOUL_FIRE_FLAME, stepLoc, 0,
                                rng.nextDouble(-0.55, 0.55),
                                rng.nextDouble(-0.45, 0.55),
                                rng.nextDouble(-0.55, 0.55), 0.30);
                    }
                }
                st.bounces++;
                st.speed = Math.min(1.48, st.speed + 0.005);
                spinBloodSawDisplay(st.entity, yawOf(st.dir), pitchOf(st.dir), st.spin);
                st.loc.add(st.dir.clone().multiply(0.10));
                if (st.charged && fountainArmed.contains(st.ownerId)) {
                    if (startFountain(owner, st.loc, false)) {
                        burstBloodSawImpact(st.loc);
                        fountainTriggered = true;
                        fountainArmed.remove(st.ownerId);
                        break;
                    }
                }
                st.hitBounceByTarget.clear();
            } else {
                st.loc = stepLoc;
            }
        }

        if (fountainTriggered) {
            cleanupBloodSaw(sawId);
            return;
        }
        if (bounceLimitReached || st.entity.isDead() || !st.entity.isValid()) {
            cleanupBloodSaw(sawId);
            return;
        }

        Location segCenter = st.loc.clone().add(st.dir.clone().multiply(micro * 2.0));
        for (Entity e : w.getNearbyEntities(segCenter, 2.15, 2.15, 2.15)) {
            if (st.entity.isDead() || !st.entity.isValid()) {
                break;
            }
            if (!(e instanceof LivingEntity le) || le.equals(owner) || le.equals(st.entity)) {
                continue;
            }
            if (le.getLocation().distanceSquared(segCenter) > 2.15 * 2.15) {
                continue;
            }
            if (le instanceof Player tp && !hereticCanAffect(owner, tp)) {
                continue;
            }
            Integer prevBounce = st.hitBounceByTarget.get(le.getUniqueId());
            if (prevBounce == null || prevBounce != st.bounces) {
                st.hitBounceByTarget.put(le.getUniqueId(), st.bounces);
                le.damage(18.0, owner); // Skript "damage loop-entity by 9" = 9 hearts = 18 HP
                applyBloodSawKnockback(le, st.dir, st.bounces);
                if (st.charged && fountainArmed.contains(st.ownerId)) {
                    Location impactPoint = le.getLocation();
                    if (startFountain(owner, impactPoint, false)) {
                        burstBloodSawImpact(impactPoint);
                        fountainTriggered = true;
                        fountainArmed.remove(st.ownerId);
                        break;
                    }
                }
            }
        }

        if (fountainTriggered) {
            cleanupBloodSaw(sawId);
            return;
        }

        st.spin = (st.spin + 150f) % 360f;
        st.life--;
        w.playSound(st.entity.getLocation(), "bliss.bloodsaw", 0.1f, 1.0f);
        st.entity.teleport(st.loc);
        spinBloodSawDisplay(st.entity, yawOf(st.dir), pitchOf(st.dir), st.spin);
        drawBloodSawAura(st.loc, st.charged, st.originalDir);
    }

    private static boolean isSolidCached(World w, Map<Long, Boolean> cache,
                                         double x, double y, double z) {
        int bx = (int) Math.floor(x);
        int by = (int) Math.floor(y);
        int bz = (int) Math.floor(z);
        long key = (((long) bx & 0x3FFFFFFL) << 38)
                | (((long) bz & 0x3FFFFFFL) << 12)
                | ((long) by & 0xFFFL);
        Boolean hit = cache.get(key);
        if (hit == null) {
            hit = w.getBlockAt(bx, by, bz).getType().isSolid();
            cache.put(key, hit);
        }
        return hit;
    }

    private static void drawBloodSawAura(Location loc, boolean charged, Vector facing) {
        World w = loc.getWorld();
        if (w == null) {
            return;
        }
        ItemStack sawItem = sawParticleItem();
        Vector f = HereticBloodLink.horizontalUnit(facing);
        double leftX = -f.getZ();
        double leftZ = f.getX();
        ThreadLocalRandom rng = ThreadLocalRandom.current();

        int mistCount = charged ? 8 : 15;
        double mistWidth = charged ? 1.00 : 1.55;
        for (int i = 0; i < mistCount; i++) {
            double side = rng.nextDouble(-mistWidth, mistWidth);
            double py = loc.getY() + (charged ? 0.0 : rng.nextDouble(-0.08, 0.14));
            double px = loc.getX() + leftX * side;
            double pz = loc.getZ() + leftZ * side;
            if (rng.nextInt(100) >= 45 && rng.nextInt(100) >= 55) {
                w.spawnParticle(Particle.ITEM, px, py, pz, 0, 0, 0, 0, 0, sawItem);
            }
            w.spawnParticle(Particle.BLOCK, px, py, pz, 1, 0, 0, 0, 0.05, REDSTONE_DATA);
        }

        int innerCount = charged ? 5 : 8;
        double innerWidth = charged ? 0.62 : 0.88;
        for (int i = 0; i < innerCount; i++) {
            double side = rng.nextDouble(-innerWidth, innerWidth);
            double py = loc.getY() + (charged ? 0.0 : rng.nextDouble(-0.08, 0.14));
            double px = loc.getX() + leftX * side;
            double pz = loc.getZ() + leftZ * side;
            double push = 0;
            double spd = 0;
            if (rng.nextInt(100) < 45) {
                push = rng.nextDouble(0.12, 0.21);
                spd = 0.27;
            } else if (rng.nextInt(100) < 55) {
                push = rng.nextDouble(0.009, 0.022);
                spd = 0.013;
            }
            if (push != 0) {
                if (rng.nextBoolean()) {
                    push = -push;
                }
                w.spawnParticle(Particle.ITEM, px, py, pz, 0,
                        leftX * push, 0, leftZ * push, spd, sawItem);
            } else {
                w.spawnParticle(Particle.ITEM, px, py, pz, 0, 0, 0, 0, 0, sawItem);
            }
        }

        int outerCount = charged ? 4 : 7;
        double outerWidth = charged ? 1.50 : 2.10;
        for (int i = 0; i < outerCount; i++) {
            double side = rng.nextDouble(-outerWidth, outerWidth);
            double py = loc.getY() + (charged ? 0.0 : rng.nextDouble(-0.08, 0.14));
            double px = loc.getX() + leftX * side;
            double pz = loc.getZ() + leftZ * side;
            double push = 0;
            double spd = 0;
            if (rng.nextInt(100) < 45) {
                push = rng.nextDouble(0.18, 0.32);
                spd = 0.34;
            } else if (rng.nextInt(100) < 55) {
                push = rng.nextDouble(0.014, 0.035);
                spd = 0.018;
            }
            if (push != 0) {
                if (rng.nextBoolean()) {
                    push = -push;
                }
                w.spawnParticle(Particle.ITEM, px, py, pz, 0,
                        leftX * push, 0, leftZ * push, spd, sawItem);
            } else {
                w.spawnParticle(Particle.ITEM, px, py, pz, 0, 0, 0, 0, 0, sawItem);
            }
        }

        if (charged) {
            for (int i = 0; i < 10; i++) {
                double side = rng.nextDouble(-2.15, 2.15);
                w.spawnParticle(Particle.SOUL_FIRE_FLAME,
                        loc.getX() + leftX * side, loc.getY(),
                        loc.getZ() + leftZ * side, 1, 0, 0, 0, 0);
            }
        }
    }

    private static void burstBloodSawImpact(Location loc) {
        Location base = loc.clone().add(0, 0.08, 0);
        World w = base.getWorld();
        if (w == null) {
            return;
        }
        w.playSound(base, "entity.firework_rocket.blast", 0.08f, 1.0f);
        w.playSound(base, "block.amethyst_block.chime", 0.8f, 1.55f);
        FireworkEffect effect = FireworkEffect.builder()
                .with(FireworkEffect.Type.BALL)
                .withColor(Color.fromRGB(255, 0, 0))
                .withFade(Color.fromRGB(115, 0, 0))
                .build();
        Firework fw = w.spawn(base, Firework.class, f -> {
            FireworkMeta fm = f.getFireworkMeta();
            fm.addEffects(effect, effect, effect, effect);
            fm.setPower(0);
            f.setFireworkMeta(fm);
            f.setGravity(false);
            f.setVelocity(new Vector(0, 0, 0));
            f.setSilent(true);
        });
        fw.detonate();
    }

    // ==================================================================
    // Blood Fountain subsystem
    // ==================================================================

    public boolean createHereticFountain(Player owner, Location impact) {
        if (isCooldown3(owner)) {
            return false;
        }
        return startFountain(owner, impact, true);
    }

    private boolean startFountain(Player owner, Location impact, boolean snapGround) {
        UUID ownerId = owner.getUniqueId();
        cleanupFountain(ownerId);

        Location finalImpact = snapGround ? hereticGround(impact) : impact.clone();
        Location ground = snapGround ? finalImpact.clone() : hereticGround(finalImpact);

        if (snapGround) {
            setCooldown3(owner, true, 0, 25);
            ActionBarsFeature.cooldownReset(owner, 25);
        }

        ArmorStand stand = finalImpact.getWorld().spawn(finalImpact, ArmorStand.class, as -> {
            as.setPersistent(false);
            as.setVisible(false);
            as.setMarker(true);
            as.setSmall(true);
            as.setGravity(false);
            as.setSilent(true);
            as.setInvulnerable(true);
            as.addScoreboardTag("heretic-fountain");
        });

        FountainState fs = new FountainState(ownerId, stand, finalImpact, ground);
        activeFountains.put(ownerId, fs);
        return true;
    }

    private void cleanupFountain(UUID ownerId) {
        FountainState fs = activeFountains.remove(ownerId);
        if (fs == null) {
            return;
        }
        if (fs.stand != null && !fs.stand.isDead()) {
            fs.stand.remove();
        }
        if (fs.pendingBurstRocket != null && !fs.pendingBurstRocket.isDead()) {
            fs.pendingBurstRocket.remove();
        }
        for (ArmorStand proj : fs.throwProjectiles.values()) {
            if (proj != null && !proj.isDead()) {
                proj.remove();
            }
        }
        fs.throwProjectiles.clear();
        fs.throwFrames.clear();
        fs.waveAges.clear();
    }

    private void tickFountain(UUID ownerId) {
        FountainState fs = activeFountains.get(ownerId);
        Player owner = Bukkit.getPlayer(ownerId);
        if (fs == null || owner == null || fs.stand == null || fs.stand.isDead()) {
            cleanupFountain(ownerId);
            return;
        }
        if (fs.pendingBurstRocket != null) {
            if (!fs.pendingBurstRocket.isDead()) {
                fs.pendingBurstRocket.detonate();
            }
            fs.pendingBurstRocket = null;
        }
        if (fs.age >= 300) {
            cleanupFountain(ownerId);
            return;
        }

        World w = fs.ground.getWorld();
        if (w == null) {
            cleanupFountain(ownerId);
            return;
        }

        int t = fs.age;
        if (t >= 24) {
            if ((t - 24) % 10 == 0) {
                int pulse = ((t - 24) / 10) + 1;
                if (pulse < 20) {
                    fs.coreSpin = pulse * 15;
                }
            }
            int coreAge = (t - 24) % 10;
            if (coreAge % 2 == 0 && fs.coreSpin >= 0) {
                drawFountainCore(fs.ground, fs.coreSpin);
            }
            int helixFrame = (t - 24) % 20;
            if (helixFrame == 0) {
                w.playSound(fs.impact, "entity.ghast.warn", 1.0f, 1.16f);
                w.playSound(fs.impact, "block.respawn_anchor.deplete", 1.0f, 1.36f);
                w.playSound(fs.impact, "entity.ghast.shoot", 1.0f, 1.86f);
                w.playSound(fs.impact, "entity.guardian.hurt", 0.4f, 1.0f);
            }
            renderFountainHelixFrame(fs.ground, helixFrame);
            if (t % 4 == 0) {
                drawFountainFlames(fs.stand.getLocation());
            }
        }

        // Ambient pool dust + crimson spores
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        for (int i = 0; i < 8; i++) {
            double rad = Math.toRadians(rng.nextDouble(0, 360));
            double r = 5.5 * Math.sqrt(rng.nextDouble());
            int shade = rng.nextInt(1, 5);
            Color col = switch (shade) {
                case 1 -> Color.fromRGB(135, 0, 7);
                case 2 -> Color.fromRGB(198, 0, 12);
                case 3 -> Color.fromRGB(255, 12, 24);
                default -> Color.fromRGB(255, 72, 83);
            };
            w.spawnParticle(Particle.DUST,
                    fs.ground.getX() + Math.cos(rad) * r,
                    fs.ground.getY() + 0.04,
                    fs.ground.getZ() + Math.sin(rad) * r,
                    1, 0, 0, 0, 0, new Particle.DustOptions(col, 1.1f));
            if (rng.nextInt(100) < 12) {
                Vector spOff = SpeedGemFeature.sphericalV(
                        rng.nextDouble(0.2, 6.0), rng.nextDouble(0, 360), 0.0);
                w.spawnParticle(Particle.CRIMSON_SPORE,
                        fs.ground.getX() + spOff.getX(),
                        fs.ground.getY() + spOff.getY(),
                        fs.ground.getZ() + spOff.getZ(),
                        0, 0, 0, 0, 0);
            }
        }

        // Puddle dome every 4 ticks
        if (t % 4 == 0) {
            Particle.DustOptions puddleDust =
                    new Particle.DustOptions(Color.fromRGB(105, 0, 5), 1.6f);
            for (int i = 0; i < 70; i++) {
                double angDeg = rng.nextDouble(0, 360);
                double rad = Math.toRadians(angDeg);
                double shape = 1.0 + Math.sin(Math.toRadians(angDeg * 2.0)) * 0.025
                        + Math.cos(Math.toRadians(angDeg * 3.0)) * 0.02;
                double h = rng.nextDouble(0, 1.20);
                double ratio = h / 1.20;
                double spread = Math.sqrt(Math.max(0.0, 1.0 - ratio * ratio));
                double cap = 1.65 * spread;
                double radius = Math.min(cap,
                        1.65 * spread * Math.sqrt(rng.nextDouble()) * shape);
                double px = fs.ground.getX() + Math.cos(rad) * radius;
                double py = fs.ground.getY() + 0.035 + h + rng.nextDouble(-0.12, 0.20);
                double pz = fs.ground.getZ() + Math.sin(rad) * radius;
                double inward = spread * rng.nextDouble(0.018, 0.05);
                w.spawnParticle(Particle.DUST, px, py, pz, 0,
                        -Math.cos(rad) * inward,
                        rng.nextDouble(-0.12, 0.22),
                        -Math.sin(rad) * inward,
                        0.08, puddleDust);
            }
        }

        // Shockwave rings
        if (t >= 24) {
            if ((t - 24) % 20 == 15) {
                fs.waveAges.add(t);
            }
            Iterator<Integer> wit = fs.waveAges.iterator();
            while (wit.hasNext()) {
                int startAge = wit.next();
                int waveAge = t - startAge;
                if (waveAge < 18) {
                    drawFountainShockwave(fs.ground, waveAge);
                } else {
                    wit.remove();
                }
            }
        }

        // 2-block bleeding aura around fountain ground
        Particle.DustOptions nearBright = new Particle.DustOptions(Color.fromRGB(255, 0, 18), 1.0f);
        Particle.DustOptions nearDark = new Particle.DustOptions(Color.fromRGB(190, 0, 12), 1.0f);
        for (Player near : w.getPlayers()) {
            if (near.equals(owner) || near.getLocation().distanceSquared(fs.ground) > 4.0) {
                continue;
            }
            if (Bliss.isTrusted(owner, near)) {
                if (ownerId.equals(bleedFountainOwner.get(near.getUniqueId()))) {
                    clearBleeding(near);
                }
                continue;
            }
            Location nl = near.getLocation();
            for (int i = 0; i < 7; i++) {
                double bx = nl.getX() + rng.nextDouble(-1.0, 1.0);
                double by = nl.getY() + rng.nextDouble(0.02, 0.10);
                double bz = nl.getZ() + rng.nextDouble(-1.0, 1.0);
                w.spawnParticle(Particle.DUST, bx, by, bz, 1, 0, 0, 0, 0,
                        rng.nextInt(3) == 0 ? nearBright : nearDark);
                w.spawnParticle(Particle.BLOCK, bx, by, bz, 1, 0, 0, 0, 0, REDSTONE_DATA);
                w.spawnParticle(Particle.MYCELIUM, bx, by + 1.0, bz,
                        0, 0.025, -1.0, 0.025, 0.72);
            }
            applyBleeding(near, 2);
            bleedFountainOwner.put(near.getUniqueId(), ownerId);
            bleedingFountainRefresh.add(near.getUniqueId());
        }

        // 6-block blood throw wave initiation every 20 ticks
        if (t >= 24 && (t - 24) % 20 == 0) {
            for (Player near : w.getPlayers()) {
                if (near.equals(owner) || near.getLocation().distanceSquared(fs.ground) > 36.0) {
                    continue;
                }
                if (Bliss.isTrusted(owner, near)) {
                    continue;
                }
                fs.throwFrames.put(near.getUniqueId(), 1);
            }
        }

        // Advance active blood throws
        if (!fs.throwFrames.isEmpty()) {
            Particle.DustOptions hitDust = new Particle.DustOptions(Color.fromRGB(88, 0, 0), 1.6f);
            for (UUID targetId : new ArrayList<>(fs.throwFrames.keySet())) {
                Player target = Bukkit.getPlayer(targetId);
                boolean valid = false;
                if (target != null && target.isOnline()) {
                    if (Bliss.isTrusted(owner, target)) {
                        if (ownerId.equals(bleedFountainOwner.get(targetId))) {
                            clearBleeding(target);
                        }
                        cleanupThrowProjectile(fs, targetId);
                    } else if (target.getWorld() == w
                            && target.getLocation().distanceSquared(fs.ground) <= 36.0) {
                        valid = true;
                    }
                }
                if (!valid) {
                    cleanupThrowProjectile(fs, targetId);
                    continue;
                }
                int frame = fs.throwFrames.getOrDefault(targetId, 1);
                drawBloodThrow(fs, target, frame);
                if (frame >= 5) {
                    Location tl = target.getLocation();
                    for (int i = 0; i < 12; i++) {
                        w.spawnParticle(Particle.DUST,
                                tl.getX() + rng.nextDouble(-0.62, 0.62),
                                tl.getY() + rng.nextDouble(0.12, 1.82),
                                tl.getZ() + rng.nextDouble(-0.62, 0.62),
                                1, 0, 0, 0, 0, hitDust);
                    }
                    fountainDamageLock.add(targetId);
                    try {
                        target.damage(6.0, owner); // Skript "damage {_throwTarget} by 3" = 3 hearts = 6 HP
                    } finally {
                        fountainDamageLock.remove(targetId);
                    }
                    if (!target.isDead() && target.isValid()) {
                        applyBleeding(target, 2);
                    }
                    cleanupThrowProjectile(fs, targetId);
                } else {
                    fs.throwFrames.put(targetId, frame + 1);
                }
            }
        }

        fs.age++;
    }

    private static void drawFountainCore(Location ground, int spin) {
        World w = ground.getWorld();
        if (w == null) {
            return;
        }
        double keep = spin > 195 ? (255.0 - spin) / 60.0 : 1.0;
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        Particle.DustTransition trans = new Particle.DustTransition(
                Color.fromRGB(150, 10, 12), Color.fromRGB(80, 0, 0), 1.1f);
        for (int i = 0; i < 20; i++) {
            double r = 1.25 * Math.sqrt(rng.nextDouble());
            Vector v = SpeedGemFeature.sphericalV(r,
                    rng.nextDouble(0, 360), rng.nextDouble(0, 90));
            if (rng.nextDouble() < keep) {
                w.spawnParticle(Particle.DUST_COLOR_TRANSITION,
                        ground.getX() + v.getX(),
                        ground.getY() + Math.abs(v.getY()) * 0.72,
                        ground.getZ() + v.getZ(),
                        1, 0, 0, 0, 0, trans);
            }
        }
    }

    private static void renderFountainHelixFrame(Location ground, int frame) {
        int cycle = Math.floorMod(frame, 20);
        if (cycle >= 16) {
            return;
        }
        World w = ground.getWorld();
        if (w == null) {
            return;
        }
        double front = 10.0 * ((cycle + 1.0) / 16.0);
        double sectionStart = Math.max(0.0, front - 1.35);

        for (Player viewer : w.getPlayers()) {
            if (viewer.getLocation().distanceSquared(ground) > 48.0 * 48.0) {
                continue;
            }
            Location eye = viewer.getEyeLocation();
            double dx = eye.getX() - ground.getX();
            double dz = eye.getZ() - ground.getZ();
            double hLen = Math.sqrt(dx * dx + dz * dz);
            double rightX;
            double rightZ;
            if (hLen <= 0.001) {
                double rad = Math.toRadians(viewer.getLocation().getYaw());
                rightX = Math.cos(rad);
                rightZ = Math.sin(rad);
            } else {
                rightX = dz / hLen;
                rightZ = -dx / hLen;
            }

            double h = Math.floor(sectionStart / 0.18) * 0.18;
            while (h <= front) {
                double spread;
                if (h < 0.73) {
                    spread = 0.54;
                } else {
                    double prog, len, v0, m0, v1, m1;
                    if (h < 2.43) {
                        prog = (h - 0.73) / 1.70; len = 1.70;
                        v0 = 0.54; m0 = 0; v1 = 0; m1 = -0.36;
                    } else if (h < 5.27) {
                        prog = (h - 2.43) / 2.84; len = 2.84;
                        v0 = 0; m0 = -0.36; v1 = -0.72; m1 = 0;
                    } else if (h < 8.43) {
                        prog = (h - 5.27) / 3.16; len = 3.16;
                        v0 = -0.72; m0 = 0; v1 = 0; m1 = 0.36;
                    } else {
                        prog = (h - 8.43) / 1.17; len = 1.17;
                        v0 = 0; m0 = 0.36; v1 = 0.54; m1 = 0;
                    }
                    double t2 = prog * prog;
                    double t3 = t2 * prog;
                    spread = ((2 * t3 - 3 * t2 + 1) * v0)
                            + ((t3 - 2 * t2 + prog) * (len * m0))
                            + ((-2 * t3 + 3 * t2) * v1)
                            + ((t3 - t2) * (len * m1));
                }

                double y = ground.getY() + h + 0.15;
                for (int strand = 0; strand < 4; strand++) {
                    double sideX = (strand == 0 || strand == 3) ? -1.0 : 1.0;
                    double localX = sideX * spread;
                    double offY = strand < 2 ? -1.24 : 1.24;
                    viewer.spawnParticle(Particle.SOUL_FIRE_FLAME,
                            ground.getX() + rightX * localX, y,
                            ground.getZ() + rightZ * localX,
                            0, 0, offY, 0, 0.09);
                }
                viewer.spawnParticle(Particle.BLOCK,
                        ground.getX(), y, ground.getZ(),
                        1, 0, 0, 0, 0, REDSTONE_DATA);
                h += 0.18;
            }
        }
    }

    private static void drawFountainShockwave(Location ground, int frame) {
        if (frame < 0 || frame >= 18 || ground.getWorld() == null) {
            return;
        }
        World w = ground.getWorld();
        Location top = ground.clone().add(0, 9.6, 0);
        double p = frame / 17.0;
        double radius = 0.55 + 6.05 * p;
        double radialWave = radius * 0.06;
        double vWave = 1.12;
        double vSec = vWave * 0.08;
        double vTer = vWave * 0.025;

        if (frame == 0) {
            w.spawnParticle(Particle.FLASH, top, 2, 0, 0, 0, 0,
                    Color.fromRGB(255, 255, 255));
        }

        Particle.DustOptions dust = new Particle.DustOptions(Color.fromRGB(76, 0, 0), 1.20f);
        for (int i = 0; i < 240; i++) {
            double deg = i * (360.0 / 240.0);
            double r = radius + Math.sin(Math.toRadians(deg * 6.0)) * radialWave
                    + Math.sin(Math.toRadians(deg * 12.0 + 18.0)) * (radialWave * 0.03);
            r = Math.max(0.05, Math.min(6.6, r));
            Vector off = SpeedGemFeature.sphericalV(r, deg, 0.0);
            double dy = Math.sin(Math.toRadians(deg * 6.0)) * vWave
                    + Math.sin(Math.toRadians(deg * 12.0 + 18.0)) * vSec
                    + Math.cos(Math.toRadians(deg * 18.0 - 12.0)) * vTer;
            w.spawnParticle(Particle.DUST,
                    top.getX() + off.getX(), top.getY() + off.getY() + dy,
                    top.getZ() + off.getZ(), 1, 0, 0, 0, 0, dust);
        }
    }

    private static void drawFountainFlames(Location anchor) {
        World w = anchor.getWorld();
        if (w == null) {
            return;
        }
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        for (int i = 0; i < 3; i++) {
            double r = rng.nextDouble(2.75, 4.85);
            double rad = Math.toRadians(rng.nextDouble(0, 360));
            double h = rng.nextDouble(1.00, 3.85);
            Location pt = anchor.clone().add(Math.cos(rad) * r, h, Math.sin(rad) * r);
            Vector inward = anchor.toVector().subtract(pt.toVector());
            if (inward.lengthSquared() > 0.0001) {
                inward.normalize().multiply(0.46);
            }
            w.spawnParticle(Particle.SMALL_FLAME, pt, 0,
                    inward.getX(), inward.getY(), inward.getZ(), 0.36);
        }
    }

    private static void cleanupThrowProjectile(FountainState fs, UUID targetId) {
        ArmorStand proj = fs.throwProjectiles.remove(targetId);
        if (proj != null && !proj.isDead()) {
            proj.remove();
        }
        fs.throwFrames.remove(targetId);
    }

    private static void drawBloodThrow(FountainState fs, Player target, int frame) {
        if (!target.isOnline() || frame < 1) {
            return;
        }
        int f = Math.min(5, frame);
        Location from = fs.ground.clone().add(0, 0.18, 0);
        Location to = target.getLocation().clone().add(0, 0.82, 0);
        if (from.getWorld() != to.getWorld()) {
            cleanupThrowProjectile(fs, target.getUniqueId());
            return;
        }
        World w = from.getWorld();
        double prog = Math.max(0.0, Math.min(1.0, (f - 1.0) / 4.0));
        double dx = to.getX() - from.getX();
        double dy = to.getY() - from.getY();
        double dz = to.getZ() - from.getZ();
        double arc = 5.2 * prog * (1.0 - prog);
        Location head = new Location(w,
                from.getX() + dx * prog,
                from.getY() + dy * prog + arc,
                from.getZ() + dz * prog);

        ArmorStand carrier = fs.throwProjectiles.get(target.getUniqueId());
        if (carrier == null || carrier.isDead() || !carrier.isValid()) {
            carrier = w.spawn(head, ArmorStand.class, as -> {
                as.setPersistent(false);
                as.setVisible(false);
                as.setMarker(true);
                as.setSmall(true);
                as.setGravity(false);
                as.setSilent(true);
                as.setInvulnerable(true);
            });
            fs.throwProjectiles.put(target.getUniqueId(), carrier);
        } else {
            carrier.teleport(head);
        }

        Particle.DustOptions dust = new Particle.DustOptions(Color.fromRGB(148, 8, 20), 1.16f);
        if (f == 1) {
            w.spawnParticle(Particle.DUST, from, 12, 0.07, 0.07, 0.07, 0, dust);
        }
        w.spawnParticle(Particle.DUST, head, 8, 0.07, 0.07, 0.07, 0, dust);
        for (int i = 1; i <= 20; i++) {
            double tp = prog - i * 0.05;
            if (tp >= 0.0) {
                double tArc = 5.2 * tp * (1.0 - tp);
                w.spawnParticle(Particle.DUST,
                        from.getX() + dx * tp,
                        from.getY() + dy * tp + tArc,
                        from.getZ() + dz * tp,
                        2, 0.07, 0.07, 0.07, 0, dust);
            }
        }
        if (f == 5) {
            w.spawnParticle(Particle.DUST, to, 12, 0.07, 0.07, 0.07, 0, dust);
        }
    }

    // ==================================================================
    // Event listeners
    // ==================================================================

    private final class HereticListener implements Listener {

        @EventHandler
        public void onJoin(PlayerJoinEvent event) {
            initPlayerVars(event.getPlayer(), true);
        }

        @EventHandler
        public void onInteract(PlayerInteractEvent event) {
            if (event.getHand() != EquipmentSlot.HAND) {
                return;
            }
            Player player = event.getPlayer();
            Action action = event.getAction();
            boolean isLeft = action == Action.LEFT_CLICK_AIR || action == Action.LEFT_CLICK_BLOCK;
            boolean isRight = action == Action.RIGHT_CLICK_AIR || action == Action.RIGHT_CLICK_BLOCK;
            if (!isLeft && !isRight) {
                return;
            }

            UUID id = player.getUniqueId();
            ItemStack main = player.getInventory().getItemInMainHand();
            ItemStack off = player.getInventory().getItemInOffHand();

            // Block interactions with non-mythic items during Blood Link lock
            if (bloodLink.isLinkLocked(id)
                    && "none".equals(mythicGemType(main))
                    && "none".equals(mythicGemType(off))) {
                event.setCancelled(true);
                return;
            }

            if (isLeft && Bliss.mythicIsGem(main, "heretic")) {
                event.setCancelled(true);
                if (bloodLink.isLinkLocked(id)) {
                    return;
                }
                handleLeftClickSaw(player);
                return;
            }

            if (isRight && Bliss.mythicIsGem(main, "heretic")) {
                event.setCancelled(true);
                bloodLink.handleRightClick(player);
            }
        }

        private void handleLeftClickSaw(Player player) {
            UUID id = player.getUniqueId();
            String n = player.getName();
            boolean fountainActive = activeFountains.containsKey(id);

            if (!Vars.isSet("HereticCharges::" + n)) {
                Vars.set("HereticCharges::" + n, 2);
            }
            int charges = getInt("HereticCharges::" + n, 2);

            UUID prevSawId = lastSawByOwner.get(id);
            Long prevAt = lastSawAtMs.get(id);
            BloodSawState prevSaw = prevSawId != null ? activeSaws.get(prevSawId) : null;
            boolean pair = false;
            if (!fountainActive && prevSaw != null && prevAt != null
                    && (System.currentTimeMillis() - prevAt) <= 280L
                    && prevSaw.entity != null && !prevSaw.entity.isDead()) {
                pair = true;
            }

            if (charges <= 0) {
                return;
            }
            charges--;
            Vars.set("HereticCharges::" + n, charges);

            int sec1 = getInt("HereticSec1." + n, 0);
            if (sec1 <= 0) {
                Vars.set("HereticSec1." + n, 15);
                if (!fountainActive) {
                    ActionBarsFeature.cooldownReset(player, 15);
                }
            }

            player.getWorld().playSound(player.getLocation(),
                    "entity.zombie.attack_iron_door", 0.6f, 0.4f);

            if (pair && !fountainActive) {
                prevSaw.charged = true;
                fountainArmed.add(id);
                setCooldown3(player, true, 0, 25);
                ActionBarsFeature.cooldownReset(player, 25);
                clearLastBloodSaw(player);
                return;
            }

            launchBloodSaw(player);
            if (charges <= 0 && !pair && !isCooldown3(player)) {
                setCooldown3(player, true, 0, 6);
                ActionBarsFeature.cooldownReset(player, 6);
                fountainArmed.remove(id);
            }
        }

        @EventHandler
        public void onMove(PlayerMoveEvent event) {
            Player p = event.getPlayer();
            if (bloodLink.isGlideActive(p.getUniqueId()) && !Bliss.isOnGround(p)) {
                p.setGliding(true);
                Vector steer = HereticBloodLink.unitOrZ(
                        p.getLocation().getDirection()).multiply(2.45);
                p.setVelocity(steer);
                p.setFallDistance(0f);
            }
        }

        @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
        public void onDamageModifiers(EntityDamageEvent event) {
            Entity victim = event.getEntity();

            // No-fall protection during Blood Crash recovery
            if (victim instanceof Player vp
                    && event.getCause() == EntityDamageEvent.DamageCause.FALL
                    && bloodLink.hasNoFall(vp.getUniqueId())) {
                event.setCancelled(true);
                return;
            }

            if (!(event instanceof EntityDamageByEntityEvent byEntity)) {
                return;
            }
            if (!(byEntity.getDamager() instanceof Player attacker)) {
                return;
            }
            UUID aid = attacker.getUniqueId();

            // Cancel attacker's normal hits while Blood Crash is active (unless auto-damage)
            if (bloodLink.isCrashActive(aid)) {
                if (!bloodLink.isAutoDamageLocked(aid)) {
                    event.setCancelled(true);
                    return;
                }
            }

            // Offhand Heretic bleeding + ground-crit melee multiplier
            if (fountainDamageLock.contains(victim.getUniqueId())) {
                return;
            }
            if (event.getCause() == EntityDamageEvent.DamageCause.PROJECTILE) {
                return;
            }
            if (!Bliss.mythicIsGem(attacker.getInventory().getItemInOffHand(), "heretic")) {
                return;
            }

            double base = event.getDamage();
            double mult = 1.0;
            if (!bloodLink.isAutoDamageLocked(aid) && victim instanceof Player vp) {
                Integer bSec = bleedingSeconds.get(vp.getUniqueId());
                if (bSec != null && bSec > 0) {
                    mult += 0.5;
                }
            }
            if (Bliss.isOnGround(attacker)) {
                if (attacker.getAttackCooldown() <= 0.85f) {
                    if (mult > 1.0) {
                        event.setDamage(base * mult);
                    }
                    return;
                }
                mult += 0.5;
                event.setDamage(base * mult);
                spawnGroundCritParticles(victim);
                victim.getWorld().playSound(victim.getLocation(),
                        "entity.player.attack.crit", 1.0f, 1.06f);
            } else if (mult > 1.0) {
                event.setDamage(base * mult);
            }
        }

        @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
        public void onDamageBloodLink(EntityDamageEvent event) {
            if (!(event.getEntity() instanceof Player victim)) {
                return;
            }
            if (bloodLink.isReflectionLocked(victim.getUniqueId())) {
                return;
            }
            if (bloodLink.getGroupOfMember(victim.getUniqueId()) != null) {
                bloodLink.reflectDamage(victim, event.getDamage());
            }
        }

        @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
        public void onDamageHardening(EntityDamageEvent event) {
            if (!(event.getEntity() instanceof Player victim)) {
                return;
            }
            if (!Bliss.mythicIsGem(victim.getInventory().getItemInOffHand(), "heretic")) {
                return;
            }
            double dmg = event.getFinalDamage();
            double cap = 13.0; // 6.5 hearts * 2 HP
            if (dmg <= cap) {
                return;
            }
            // Scale base damage linearly so finalDamage == cap while preserving
            // knockback, hurt iframes, absorption, Totem of Undying, and killer credit.
            double base = event.getDamage();
            if (base > 0.0) {
                event.setDamage(base * (cap / dmg));
            }
        }

        @EventHandler
        public void onDeath(PlayerDeathEvent event) {
            Player victim = event.getEntity();
            UUID id = victim.getUniqueId();
            cleanupFountain(id);
            clearBleeding(victim);
            fountainDamageLock.remove(id);
            bloodLink.handleQuitOrDeath(victim, true);
        }

        @EventHandler
        public void onQuit(PlayerQuitEvent event) {
            Player player = event.getPlayer();
            UUID id = player.getUniqueId();
            enduringStrengthAmp.remove(id);
            cleanupFountain(id);
            clearBleeding(player);
            clearLastBloodSaw(player);
            bloodLink.handleQuitOrDeath(player, false);
        }
    }

    private static void spawnGroundCritParticles(Entity victim) {
        BoundingBox box = victim.getBoundingBox();
        double h = Math.max(0.25, box.getHeight());
        double minX = box.getMinX(), maxX = box.getMaxX();
        double minY = box.getMinY();
        double minZ = box.getMinZ(), maxZ = box.getMaxZ();
        double xLow = minX - 0.32, xHigh = maxX + 0.32;
        double zLow = minZ - 0.32, zHigh = maxZ + 0.32;
        World w = victim.getWorld();
        ThreadLocalRandom rng = ThreadLocalRandom.current();

        for (int i = 0; i < 48; i++) {
            int side = rng.nextInt(1, 5);
            double margin = rng.nextDouble(0.12, 0.34);
            double px, pz;
            switch (side) {
                case 1 -> { px = minX - margin; pz = rng.nextDouble(zLow, zHigh); }
                case 2 -> { px = maxX + margin; pz = rng.nextDouble(zLow, zHigh); }
                case 3 -> { pz = minZ - margin; px = rng.nextDouble(xLow, xHigh); }
                default -> { pz = maxZ + margin; px = rng.nextDouble(xLow, xHigh); }
            }
            double py = minY + h * rng.nextDouble(0.04, 1.02);
            w.spawnParticle(Particle.CRIT, px, py, pz, 1, 0, 0, 0, 0.00001);
        }
    }

    // ==================================================================
    // Math & state classes
    // ==================================================================

    private static float yawOf(Vector v) {
        return (float) Math.toDegrees(Math.atan2(-v.getX(), v.getZ()));
    }

    private static float pitchOf(Vector v) {
        double len = v.length();
        if (len < 0.0001) {
            return 0f;
        }
        double sin = Math.max(-1.0, Math.min(1.0, -v.getY() / len));
        return (float) Math.toDegrees(Math.asin(sin));
    }

    private static final class BloodSawState {
        final UUID sawId;
        final ItemDisplay entity;
        final UUID ownerId;
        final Vector dir;
        final Vector originalDir;
        Location loc;
        int life = 120;
        int bounces = 0;
        double speed = 1.25;
        int maxBounces = 4;
        float spin = 0f;
        boolean charged = false;
        final Map<UUID, Integer> hitBounceByTarget = new HashMap<>();

        BloodSawState(UUID sawId, ItemDisplay entity, UUID ownerId,
                      Vector dir, Vector originalDir, Location loc) {
            this.sawId = sawId;
            this.entity = entity;
            this.ownerId = ownerId;
            this.dir = dir;
            this.originalDir = originalDir;
            this.loc = loc;
        }
    }

    private static final class FountainState {
        final UUID ownerId;
        final ArmorStand stand;
        final Location impact;
        final Location ground;
        int age = 0;
        int coreSpin = -1;
        Firework pendingBurstRocket;
        final List<Integer> waveAges = new ArrayList<>();
        final Map<UUID, ArmorStand> throwProjectiles = new HashMap<>();
        final Map<UUID, Integer> throwFrames = new HashMap<>();

        FountainState(UUID ownerId, ArmorStand stand,
                      Location impact, Location ground) {
            this.ownerId = ownerId;
            this.stand = stand;
            this.impact = impact;
            this.ground = ground;
        }
    }
}
