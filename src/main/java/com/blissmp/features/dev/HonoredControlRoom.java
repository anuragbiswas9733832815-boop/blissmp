package com.blissmp.features.dev;

import com.blissmp.BlissMP;
import com.blissmp.commands.CommandManager;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.GameRules;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.WorldType;
import org.bukkit.block.Block;
import org.bukkit.block.structure.Mirror;
import org.bukkit.block.structure.StructureRotation;
import org.bukkit.command.CommandSender;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Display;
import org.bukkit.entity.EnderPearl;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDispenseEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.enchantment.EnchantItemEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityToggleGlideEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MerchantInventory;
import org.bukkit.inventory.meta.CompassMeta;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.potion.PotionType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;
import org.bukkit.structure.Structure;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.io.File;
import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Honored One + Control Room ({@code bliss_controlroom}) subsystem ported from
 * {@code Dev/blissdev.sk} lines 1–2858: void dimension, title &amp; aura,
 * tracking compasses, 3D interactive hologram stations (Enchants, Potions,
 * Armor/Kit shrine, World Border, Gem Abilities, Skybox), kit/rule
 * enforcement, cinematic VFX ({@code /hofx}), and {@code /assessment},
 * {@code /holoss}, {@code /sethonored}, {@code /delhonored}, {@code /crspawn}.
 */
public final class HonoredControlRoom {

    static final String WORLD_NAME = "bliss_controlroom";
    static final String GOLD = "<##FFE164>";
    static final long TITLE_MS = 1_873_800_000L;

    private static final Set<String> ENCH_SKIP = Set.of(
            "lure", "luck_of_the_sea", "bane_of_arthropods",
            "fire_protection", "smite", "projectile_protection");

    private static final int[] BORDER_STEPS = {3000, 5000, 10000, 15000};
    private static final List<String> ARMOR_PIECES = List.of(
            "HELMET", "CHESTPLATE", "LEGGINGS", "BOOTS");
    private static final List<String> ARMOR_TIERS = List.of(
            "LEATHER", "GOLDEN", "CHAINMAIL", "IRON", "DIAMOND", "NETHERITE");

    private static final List<String> ABIL_NAMES = List.of(
            "Dimensional Daggers", "Astral Projection", "Dimensional Drift",
            "Dash", "Double-Jump Stomp", "Breezy Bash",
            "Blur", "Speed Storm", "Thunder Step",
            "Kinetic Burst", "Kinetic Overdrive", "Energy Beam",
            "Nullify / Frailer", "Chad Strength", "Bounty Hunter",
            "Fireball", "Campfire", "Crisp",
            "Circle of Life", "Heart Lock", "Vitality Vortex", "Life Grow",
            "Rich Rush", "Unfortune", "Sky Hook");

    private static final List<String> ABIL_KEYS = List.of(
            "Daggers", "Astral", "Drift",
            "Dash", "DoubleJump", "BreezyBash",
            "Blur", "SpeedStorm", "Thunder",
            "KineticBurst", "KineticOverdrive", "EnergyBeam",
            "Frailer", "ChadStrength", "Bounty",
            "Fireball", "Campfire", "Crisp",
            "LifeCircle", "HeartLock", "Vitality", "LifeGrow",
            "RichRush", "Unfortunate", "SkyHook");

    private static final List<String> ABIL_GEMS = List.of(
            "astra", "astra", "astra",
            "puff", "puff", "puff",
            "speed", "speed", "speed",
            "flux", "flux", "flux",
            "strength", "strength", "strength",
            "fire", "fire", "fire",
            "life", "life", "life", "life",
            "wealth", "wealth", "astra");

    private static final NamespacedKey COMPASS_PDC_KEY =
            NamespacedKey.fromString("bliss:ho_compass");

    private final BlissMP plugin;
    private final List<BukkitTask> tasks = new ArrayList<>();

    // Nameplate & Aura runtime state
    private Interaction nameplateEntity;
    private int nameplateMountAt = 0;
    private String nameplateText;
    private Location auraLastLoc;
    private double auraWing = 0;
    private double auraHalo = 0;

    // Idle animation pools: kind -> state
    private final Map<String, IdlePool> idlePools = new HashMap<>();

    // Station runtime state
    private final Map<String, Integer> builtCounts = new HashMap<>();
    private int enchGen = 0;
    private boolean enchOpen = false;
    private String enchEditing;
    private int enchEditLevel = 1;
    private TextDisplay enchLevelText;

    private int potionGen = 0;
    private boolean potionOpen = false;
    private String potionEditing;
    private int potionEditLevel = 2;
    private TextDisplay potionLevelText;

    private int gemGen = 0;
    private boolean gemOpen = false;
    private String gemEditing;
    private int gemEditPct = 100;
    private boolean gemEditBan = false;
    private TextDisplay gemValueText;

    private ArmorStand armorStand;
    private final Map<String, TextDisplay> armorToggleTexts = new HashMap<>();
    private final Map<String, TextDisplay> armorDialTexts = new HashMap<>();
    private TextDisplay borderText;

    // Rule message & wind charge cooldown state
    private final Map<UUID, Integer> ruleMsgTick = new HashMap<>();
    private final Map<UUID, Long> windLastMs = new HashMap<>();

    HonoredControlRoom(BlissMP plugin) {
        this.plugin = plugin;
    }

    private org.bukkit.event.Listener listener;

    void enable() {
        nameplateClear();
        Vars.setTemp("-ho::worldName", WORLD_NAME);
        Vars.setTemp("-ho::gold", GOLD);
        Vars.setTemp("-ho::grey", "<##AAAAAA>");
        Vars.setTemp("-ho::titleMs", TITLE_MS);

        Vars.delete("ho::abil::ban::BloodRitual");
        Vars.delete("ho::abil::ban::BloodLinking");
        Vars.delete("ho::abil::ban::AuratusParry");
        Vars.delete("ho::abil::pct::BloodRitual");
        Vars.delete("ho::abil::pct::BloodLinking");
        Vars.delete("ho::abil::pct::AuratusParry");

        if (!Vars.isSet("ho::kit::prismatic")) {
            Vars.set("ho::kit::prismatic", true);
        }
        for (String piece : ARMOR_PIECES) {
            if (!Vars.isSet("ho::armorTier::" + piece)) {
                Vars.set("ho::armorTier::" + piece, 6);
            }
        }
        for (String a : List.of("DIAMOND", "NETHERITE", "TURTLE")) {
            if (!Vars.isSet("ho::kit::armor::" + a)) {
                Vars.set("ho::kit::armor::" + a, true);
            }
        }
        for (String k : List.of("turtleMaster", "cobwebs", "godApples",
                "elytra", "villagers", "shield")) {
            if (!Vars.isSet("ho::kit::" + k)) {
                Vars.set("ho::kit::" + k, true);
            }
        }
        if (!Vars.isSet("ho::kit::pearlMult")) {
            Vars.set("ho::kit::pearlMult", 1.0);
        }
        if (!Vars.isSet("ho::kit::pearlLimit")) {
            Vars.set("ho::kit::pearlLimit", -1);
        }
        if (!Vars.isSet("ho::kit::totemLimit")) {
            Vars.set("ho::kit::totemLimit", -1);
        }
        if (!Vars.isSet("ho::kit::potions")) {
            Vars.set("ho::kit::potions", "ALL");
        }
        if (!Vars.isSet("ho::kit::wind")) {
            Vars.set("ho::kit::wind", "ALLOWED");
        }
        if (!Vars.isSet("ho::kit::borderSize")) {
            Vars.set("ho::kit::borderSize", 0);
        }

        loadWorld();
        repairControlRoomLocations(hoWorld());
        rebuildAll();

        this.listener = new ControlRoomListener();
        plugin.getServer().getPluginManager().registerEvents(
                this.listener, plugin);

        plugin.getCommands().register(new HolossCommand(), "holoss");
        plugin.getCommands().register(new HofxCommand(), "hofx");
        plugin.getCommands().register(new AssessmentCommand(), "assessment", "ho");
        plugin.getCommands().register(this::setHonoredCmd, "sethonored");
        plugin.getCommands().register(this::delHonoredCmd, "delhonored");
        plugin.getCommands().register(new CrSpawnCommand(),
                "crspawn", "controlroomspawn", "setcrspawn");
        plugin.getCommands().register(new ControlRoomCommand(), "controlroom");

        tasks.add(Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (Vars.isSet("ho::uuid")) {
                nameplateTick();
                auraTick();
            }
        }, 1L, 1L));
        tasks.add(Bukkit.getScheduler().runTaskTimer(plugin, this::idleTick, 2L, 2L));
        tasks.add(Bukkit.getScheduler().runTaskTimer(plugin, this::voidCheckTick, 5L, 5L));
        tasks.add(Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (Vars.isSet("ho::uuid")) {
                aimCompasses();
                Object ends = Vars.get("ho::trialEndsAt");
                if (ends instanceof Number n && now() >= n.longValue()) {
                    Vars.delete("ho::trialEndsAt");
                }
            }
        }, 20L, 20L));
        tasks.add(Bukkit.getScheduler().runTaskTimer(plugin, this::enforceAllTick, 40L, 40L));
        tasks.add(Bukkit.getScheduler().runTaskTimer(plugin, this::ensureStations, 600L, 600L));
    }

    void disable() {
        if (listener != null) {
            org.bukkit.event.HandlerList.unregisterAll(listener);
            listener = null;
        }
        for (BukkitTask t : tasks) {
            t.cancel();
        }
        tasks.clear();
        nameplateClear();
    }

    // ==================================================================
    // Public cross-feature helpers
    // ==================================================================

    public static boolean pEdgeAllowed(Player p) {
        return !Boolean.FALSE.equals(Vars.get("ho::kit::prismatic"));
    }

    public static double hoAbilityMult(Player p) {
        String u = p.getUniqueId().toString();
        String last = Vars.getTempString("-ho::lastAbility::" + u, null);
        if (last == null) {
            return 1.0;
        }
        Object at = Vars.getTemp("-ho::lastAbilityAt::" + u);
        if (at instanceof Number n && (now() - n.longValue()) > 10_000L) {
            return 1.0;
        }
        return hoAbilPct(last) / 100.0;
    }

    // ==================================================================
    // Basic utilities
    // ==================================================================

    static long now() {
        return System.currentTimeMillis();
    }

    static String fmtDuration(long ms) {
        long clamped = Math.max(0L, ms);
        long s = clamped / 1000L;
        long h = s / 3600L;
        long m = (s % 3600L) / 60L;
        long sec = s % 60L;
        String mm = m < 10 ? "0" + m : String.valueOf(m);
        String ss = sec < 10 ? "0" + sec : String.valueOf(sec);
        return h > 0 ? h + "h " + mm + "m " + ss + "s" : m + "m " + ss + "s";
    }

    static String pretty(String key) {
        if (key == null || key.isEmpty()) {
            return "";
        }
        String[] parts = key.split("_");
        StringBuilder out = new StringBuilder();
        int i = 0;
        for (String part : parts) {
            i++;
            if (part.isEmpty()) {
                continue;
            }
            if (!out.isEmpty()) {
                out.append(' ');
            }
            if (i > 1 && ("of".equals(part) || "the".equals(part))) {
                out.append(part);
                continue;
            }
            out.append(Character.toUpperCase(part.charAt(0)))
                    .append(part.substring(1));
        }
        return out.toString();
    }

    static String fix1(double n) {
        long r = Math.round(n * 10.0);
        long w = Math.floorDiv(r, 10L);
        long f = Math.abs(r) % 10L;
        if (r < 0 && w == 0) {
            return "-0." + f;
        }
        return w + "." + f;
    }

    static String fix2(double n) {
        long r = Math.round(n * 100.0);
        long w = Math.floorDiv(r, 100L);
        long f = Math.floorMod(r, 100L);
        return w + "." + (f < 10 ? "0" + f : String.valueOf(f));
    }

    static World hoWorld() {
        return Bukkit.getWorld(WORLD_NAME);
    }

    void loadWorld() {
        if (Bukkit.getWorld(WORLD_NAME) != null) {
            return;
        }
        WorldCreator wc = new WorldCreator(WORLD_NAME);
        wc.environment(World.Environment.NORMAL);
        wc.type(WorldType.FLAT);
        wc.generateStructures(false);
        wc.generatorSettings("{\"layers\":[],\"biome\":\"minecraft:the_void\"}");
        World w = Bukkit.createWorld(wc);
        if (w != null) {
            w.setGameRule(GameRules.ADVANCE_TIME, false);
            w.setGameRule(GameRules.ADVANCE_WEATHER, false);
            w.setGameRule(GameRules.SPAWN_MOBS, false);
            w.setGameRule(GameRules.KEEP_INVENTORY, true);
            w.setGameRule(GameRules.FALL_DAMAGE, false);
            w.setTime(18000L);
        }
    }

    static Player hoPlayer() {
        Object uuid = Vars.get("ho::uuid");
        if (uuid == null) {
            return null;
        }
        String s = String.valueOf(uuid);
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getUniqueId().toString().equals(s)) {
                return p;
            }
        }
        return null;
    }

    static boolean isHonored(Player p) {
        Object uuid = Vars.get("ho::uuid");
        return uuid != null && p.getUniqueId().toString().equals(String.valueOf(uuid));
    }

    static long titleLeft() {
        Object ends = Vars.get("ho::trialEndsAt");
        if (ends instanceof Number n) {
            return Math.max(0L, n.longValue() - now());
        }
        return 0L;
    }

    void hoSet(Player p, String msg) {
        Object oldUuid = Vars.get("ho::uuid");
        if (oldUuid != null && !p.getUniqueId().toString().equals(String.valueOf(oldUuid))) {
            Object oldName = Vars.get("ho::name");
            if (oldName != null) {
                teamRemove(String.valueOf(oldName));
            }
        }
        Vars.set("ho::uuid", p.getUniqueId().toString());
        Vars.set("ho::name", p.getName());
        Vars.set("honoredone", p.getUniqueId().toString());
        long endAt = now() + TITLE_MS;
        Object meEnd = Vars.getTemp("-me::hoEnd");
        if (meEnd instanceof Number n && n.longValue() > now()) {
            endAt = n.longValue();
        }
        Vars.set("ho::trialEndsAt", endAt);
        teamAdd(p.getName());
        if (msg != null && !msg.isEmpty()) {
            broadcast(msg);
        }
        p.showTitle(Title.title(Text.mm("&6✦ Honored One ✦"),
                net.kyori.adventure.text.Component.empty(),
                Title.Times.times(Duration.ofMillis(500),
                        Duration.ofSeconds(3), Duration.ofSeconds(1))));
    }

    private static void teamAdd(String name) {
        Scoreboard sb = Bukkit.getScoreboardManager().getMainScoreboard();
        Team t = sb.getTeam("BlissHO");
        if (t == null) {
            t = sb.registerNewTeam("BlissHO");
            t.setOption(Team.Option.NAME_TAG_VISIBILITY, Team.OptionStatus.NEVER);
        }
        t.addEntry(name);
    }

    private static void teamRemove(String name) {
        if (name == null) {
            return;
        }
        Team t = Bukkit.getScoreboardManager().getMainScoreboard().getTeam("BlissHO");
        if (t != null) {
            t.removeEntry(name);
        }
    }

    void hoClear() {
        Object name = Vars.get("ho::name");
        if (name != null) {
            teamRemove(String.valueOf(name));
        }
        Vars.delete("ho::uuid");
        Vars.delete("ho::name");
        Vars.delete("ho::trialEndsAt");
        Vars.delete("honoredone");
        nameplateClear();
    }

    private void hoClaim(Player victim, Player killer) {
        if (killer == null || killer.equals(victim)) {
            return;
        }
        hoSet(killer, "&6✦ &e" + killer.getName()
                + " &6has claimed the title of &e&lHonored One&6 from &e"
                + victim.getName() + "&6!");
    }

    // ==================================================================
    // Compasses
    // ==================================================================

    static ItemStack hoCompass(String kind) {
        ItemStack stack = new ItemStack(Material.COMPASS);
        ItemMeta meta = stack.getItemMeta();
        if (meta instanceof CompassMeta cm) {
            if ("juggernaut".equals(kind)) {
                cm.displayName(Text.mm("<##ff5555>&lJuggernaut's Compass"));
                cm.lore(List.of(
                        Text.mm("&7Points to the <##ffcc00>Honored One"),
                        Text.mm("&7while the Assessment window is open.")));
            } else {
                cm.displayName(Text.mm("<##ffcc00>&lHonored One Compass"));
                cm.lore(List.of(Text.mm("&7Points to the <##ffcc00>Honored One&7.")));
            }
            cm.setLodestoneTracked(false);
            if (COMPASS_PDC_KEY != null) {
                cm.getPersistentDataContainer().set(
                        COMPASS_PDC_KEY, PersistentDataType.STRING, kind);
            }
            stack.setItemMeta(cm);
        }
        return stack;
    }

    static boolean isHoCompass(ItemStack it) {
        if (it == null || it.getType() != Material.COMPASS || !it.hasItemMeta()
                || COMPASS_PDC_KEY == null) {
            return false;
        }
        var meta = it.getItemMeta();
        return meta != null && meta.getPersistentDataContainer().has(COMPASS_PDC_KEY);
    }

    private static void aimCompasses() {
        Player ho = hoPlayer();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!p.getInventory().contains(Material.COMPASS)) {
                continue;
            }
            Location target = (ho != null && p.getWorld() == ho.getWorld())
                    ? ho.getLocation() : null;
            for (int i = 0; i < 41; i++) {
                ItemStack it = p.getInventory().getItem(i);
                if (isHoCompass(it) && aimCompass(it, target)) {
                    p.getInventory().setItem(i, it);
                }
            }
        }
    }

    private static boolean aimCompass(ItemStack it, Location target) {
        if (!(it.getItemMeta() instanceof CompassMeta cm)) {
            return false;
        }
        Location cur = cm.getLodestone();
        if (target == null) {
            if (cur == null) {
                return false;
            }
            cm.setLodestone(null);
        } else {
            if (cur != null && cur.getWorld() == target.getWorld()
                    && cur.distance(target) < 0.1) {
                return false;
            }
            cm.setLodestoneTracked(false);
            cm.setLodestone(target);
        }
        it.setItemMeta(cm);
        return true;
    }

    // ==================================================================
    // Nameplate & Aura
    // ==================================================================

    private void nameplateClear() {
        for (World w : Bukkit.getWorlds()) {
            for (Entity e : w.getEntities()) {
                if (e.getScoreboardTags().contains("BlissHONameplate")) {
                    e.remove();
                }
            }
        }
        nameplateEntity = null;
        nameplateText = null;
    }

    private void nameplateTick() {
        Player p = hoPlayer();
        if (p == null) {
            if (nameplateEntity != null) {
                nameplateClear();
            }
            return;
        }
        boolean fresh = nameplateEntity == null || nameplateEntity.isDead()
                || !nameplateEntity.isValid()
                || nameplateEntity.getWorld() != p.getWorld();
        if (fresh) {
            nameplateClear();
            Location spawnLoc = p.getLocation().clone().add(0, 1.8, 0);
            Interaction inter = p.getWorld().spawn(spawnLoc, Interaction.class, e -> {
                e.setInteractionWidth(0.0f);
                e.setInteractionHeight(0.3f);
                e.setResponsive(false);
                e.setPersistent(false);
                e.setCustomNameVisible(true);
                e.addScoreboardTag("BlissHONameplate");
            });
            nameplateEntity = inter;
            nameplateMountAt = 0;
            nameplateText = null;
        }
        Location target = p.getLocation().clone().add(0, 1.8, 0);
        if (!nameplateEntity.getWorld().equals(target.getWorld())
                || nameplateEntity.getLocation().distance(target) > 12.0) {
            nameplateEntity.teleport(target);
            nameplateMountAt = 39;
        }
        nameplateMountAt++;
        if (nameplateMountAt >= 40) {
            nameplateMountAt = 0;
            p.addPassenger(nameplateEntity);
        }
        long left = titleLeft();
        String txt = left <= 0 ? "" : "<##FFB024>" + fmtDuration(left);
        if (!txt.equals(nameplateText)) {
            nameplateText = txt;
            if (txt.isEmpty()) {
                nameplateEntity.setCustomNameVisible(false);
            } else {
                nameplateEntity.customName(Text.mm(txt));
                nameplateEntity.setCustomNameVisible(true);
            }
        }
    }

    private void auraTick() {
        Player p = hoPlayer();
        if (p == null) {
            return;
        }
        World w = p.getWorld();
        Location l = p.getLocation();
        Vector d = l.getDirection();
        double fx = d.getX(), fz = d.getZ();
        double len = Math.sqrt(fx * fx + fz * fz);
        if (len < 0.001) {
            fx = 0;
            fz = 1;
            len = 1;
        }
        fx /= len;
        fz /= len;
        double rx = -fz, rz = fx;
        boolean moved = auraLastLoc != null && auraLastLoc.getWorld() == w
                && auraLastLoc.distance(l) > 0.02;
        auraLastLoc = l.clone();

        if (!moved) {
            auraWing += 9.6;
            Location back = l.clone().add(fx * -0.7, 1.1, fz * -0.7);
            for (int i = 0; i < 2; i++) {
                double rad = Math.toRadians(auraWing + i * 180.0);
                w.spawnParticle(Particle.END_ROD, back, 0,
                        rx * Math.cos(rad), Math.sin(rad), rz * Math.cos(rad),
                        0.091, null, true);
            }
        }
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        double ang = Math.toRadians(rng.nextDouble(0, 360));
        double rad = 0.35 * Math.sqrt(rng.nextDouble());
        w.spawnParticle(Particle.DUST,
                l.getX() + Math.cos(ang) * rad, l.getY() + 0.15,
                l.getZ() + Math.sin(ang) * rad, 1, 0, 0, 0, 0,
                new Particle.DustOptions(Color.fromRGB(255, 184, 62), 1.0f), true);

        Location halo = l.clone().add(0, 1.9, 0);
        if (!moved) {
            auraHalo += 11.46;
        }
        double sin22 = Math.sin(Math.toRadians(22.0));
        double cos22 = Math.cos(Math.toRadians(22.0));
        Particle.DustOptions haloDust =
                new Particle.DustOptions(Color.fromRGB(255, 184, 62), 0.28f);
        for (int s = 1; s <= 2; s++) {
            double side = s == 2 ? -1.0 : 1.0;
            double nx = sin22 * side;
            double ny = cos22;
            if (moved) {
                for (int j = 0; j < 8; j++) {
                    drawHaloPoint(w, halo, nx, ny, j * 45.0, haloDust);
                }
            } else {
                double start = auraHalo + (s == 2 ? 180.0 : 0.0);
                for (int j = 0; j < 4; j++) {
                    drawHaloPoint(w, halo, nx, ny, start - 60.0 + (60.0 * j / 3.0), haloDust);
                }
            }
        }
    }

    private static void drawHaloPoint(World w, Location c, double nx, double ny,
                                      double tDeg, Particle.DustOptions dust) {
        double tr = Math.toRadians(tDeg);
        double x = Math.cos(tr) * 0.5 * ny;
        double y = Math.cos(tr) * 0.5 * (-nx);
        double z = Math.sin(tr) * 0.5;
        w.spawnParticle(Particle.DUST, c.getX() + x, c.getY() + y, c.getZ() + z,
                1, 0, 0, 0, 0, dust, true);
    }

    // ==================================================================
    // Hologram Display & Interaction helpers
    // ==================================================================

    private static TextDisplay spawnTextDisplay(Location l, String text,
                                                String tag, float scale) {
        Location sl = scale == 1f ? l.clone()
                : l.clone().add(0, -((scale - 1f) * 0.125) - 0.05, 0);
        return sl.getWorld().spawn(sl, TextDisplay.class, t -> {
            t.text(Text.mm(text));
            t.setBillboard(Display.Billboard.CENTER);
            t.setAlignment(TextDisplay.TextAlignment.CENTER);
            t.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            t.setShadowed(true);
            t.setSeeThrough(false);
            t.setDefaultBackground(false);
            t.setBrightness(new Display.Brightness(15, 15));
            t.setPersistent(false);
            t.addScoreboardTag(tag);
            if (scale != 1f) {
                Transformation cur = t.getTransformation();
                t.setTransformation(new Transformation(
                        cur.getTranslation(), cur.getLeftRotation(),
                        new Vector3f(scale, scale, scale), cur.getRightRotation()));
            }
        });
    }

    private static ItemDisplay spawnItemDisplay(Location l, ItemStack it,
                                                float scale, String tag,
                                                boolean fixed) {
        return l.getWorld().spawn(l, ItemDisplay.class, e -> {
            e.setItemStack(it);
            e.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.GROUND);
            if (fixed) {
                e.setBillboard(Display.Billboard.FIXED);
                e.setRotation(l.getYaw(), l.getPitch());
                e.setTeleportDuration(1);
            } else {
                e.setBillboard(Display.Billboard.CENTER);
            }
            e.setBrightness(new Display.Brightness(15, 15));
            e.setPersistent(false);
            Transformation cur = e.getTransformation();
            e.setTransformation(new Transformation(
                    cur.getTranslation(), cur.getLeftRotation(),
                    new Vector3f(scale, scale, scale), cur.getRightRotation()));
            e.addScoreboardTag(tag);
        });
    }

    private static Interaction spawnInteraction(Location l, float size,
                                                String tag, String action,
                                                String data) {
        Location sl = l.clone().add(0, -(size / 2.0), 0);
        return sl.getWorld().spawn(sl, Interaction.class, e -> {
            e.setInteractionWidth(size);
            e.setInteractionHeight(size);
            e.setResponsive(true);
            e.setPersistent(false);
            e.addScoreboardTag(tag);
            e.addScoreboardTag(action);
            if (data != null && !data.isEmpty()) {
                e.addScoreboardTag("hodata:" + data);
            }
        });
    }

    private static String hoData(Entity e) {
        for (String tag : e.getScoreboardTags()) {
            if (tag.startsWith("hodata:")) {
                return tag.substring(7);
            }
        }
        return "";
    }

    static void hoKill(String tag) {
        for (World w : Bukkit.getWorlds()) {
            for (Entity e : w.getEntities()) {
                if (e.getScoreboardTags().contains(tag)) {
                    e.remove();
                }
            }
        }
    }

    private static Vector hoFacing(Location l) {
        double rad = Math.toRadians(l.getYaw());
        return new Vector(-Math.cos(rad), 0, -Math.sin(rad));
    }

    private static ItemStack bookItem(boolean glint) {
        ItemStack s = new ItemStack(Material.ENCHANTED_BOOK);
        if (glint) {
            ItemMeta m = s.getItemMeta();
            m.setEnchantmentGlintOverride(true);
            s.setItemMeta(m);
        }
        return s;
    }

    private static ItemStack potionItem(int colorRgb, boolean glint) {
        ItemStack s = new ItemStack(Material.POTION);
        ItemMeta raw = s.getItemMeta();
        if (raw instanceof PotionMeta m) {
            if (colorRgb < 0) {
                m.setBasePotionType(PotionType.WATER);
            } else {
                m.setColor(Color.fromRGB(colorRgb));
                if (glint) {
                    m.setEnchantmentGlintOverride(true);
                }
            }
            s.setItemMeta(m);
        }
        return s;
    }

    private static List<String> enchList() {
        List<String> out = new ArrayList<>();
        RegistryAccess.registryAccess().getRegistry(RegistryKey.ENCHANTMENT).forEach(en -> {
            String k = en.getKey().getKey();
            if (!ENCH_SKIP.contains(k)) {
                out.add(k);
            }
        });
        Collections.sort(out);
        return out;
    }

    private static Enchantment getEnch(String key) {
        NamespacedKey nk = NamespacedKey.fromString("minecraft:" + key);
        return nk != null
                ? RegistryAccess.registryAccess().getRegistry(RegistryKey.ENCHANTMENT).get(nk)
                : null;
    }

    private static int enchCap(String key) {
        Object v = Vars.get("ho::enchCap::" + key);
        return v instanceof Number n ? n.intValue() : -1;
    }

    private static List<String> potionList() {
        List<String> out = new ArrayList<>();
        RegistryAccess.registryAccess().getRegistry(RegistryKey.MOB_EFFECT).forEach(eff -> {
            String k = eff.getKey().getKey();
            if (HonoredPotionRules.listed(k)) {
                out.add(k);
            }
        });
        Collections.sort(out);
        return out;
    }

    private static PotionEffectType getPotion(String key) {
        NamespacedKey nk = NamespacedKey.fromString("minecraft:" + key);
        return nk != null
                ? RegistryAccess.registryAccess().getRegistry(RegistryKey.MOB_EFFECT).get(nk)
                : null;
    }

    private static int potionCap(String key) {
        Object v = Vars.get("ho::potionCap::" + key);
        return v instanceof Number n ? n.intValue() : -1;
    }

    private static Location ringSpot(Location base, int index) {
        int ring = index / 12;
        int slot = index % 12;
        double rad = Math.toRadians((360.0 * slot / 12.0) + ((ring % 2) * 15.0));
        return base.clone().add(Math.cos(rad) * 6.0, 0.5 + ring * 1.5, Math.sin(rad) * 6.0);
    }

    private static String levelText(int n) {
        return n == 0 ? "Banned" : "Level " + n;
    }

    // ==================================================================
    // Idle display spinner
    // ==================================================================

    private void idleAdd(String kind, Display entity, String mode) {
        IdlePool pool = idlePools.computeIfAbsent(kind, k -> new IdlePool());
        pool.entries.add(new IdleEntry(entity, mode));
    }

    private void idleStart(String kind) {
        idlePools.computeIfAbsent(kind, k -> new IdlePool()).running = true;
    }

    private void idleClear(String kind) {
        idlePools.remove(kind);
    }

    private void idleTick() {
        World w = hoWorld();
        if (w == null || w.getPlayers().isEmpty()) {
            return;
        }
        for (String kind : List.of("ench", "potion", "armor", "gem")) {
            IdlePool pool = idlePools.get(kind);
            if (pool == null || !pool.running) {
                continue;
            }
            pool.spin = (pool.spin + 5.73f) % 360f;
            pool.tilt = (pool.tilt + 3.542f) % 360f;
            for (IdleEntry entry : pool.entries) {
                Display d = entry.display;
                if (d == null || d.isDead() || !d.isValid()) {
                    continue;
                }
                d.setInterpolationDelay(0);
                d.setInterpolationDuration(2);
                Transformation cur = d.getTransformation();
                if ("spin".equals(entry.mode)) {
                    d.setTransformation(new Transformation(
                            cur.getTranslation(),
                            new Quaternionf().fromAxisAngleDeg(0, 1, 0, pool.spin),
                            cur.getScale(),
                            new Quaternionf().fromAxisAngleDeg(1, 0, 0, pool.tilt)));
                } else if ("upright".equals(entry.mode)) {
                    d.setTransformation(new Transformation(
                            cur.getTranslation(),
                            new Quaternionf().fromAxisAngleDeg(0, 1, 0, pool.spin),
                            cur.getScale(),
                            cur.getRightRotation()));
                }
            }
        }
    }

    // ==================================================================
    // Control Room Stations (Enchants, Potions, Armor, Border, Gems, Sky)
    // ==================================================================

    private static int countTag(String tag) {
        int n = 0;
        for (World w : Bukkit.getWorlds()) {
            for (Entity e : w.getEntities()) {
                if (e.getScoreboardTags().contains(tag)) {
                    n++;
                }
            }
        }
        return n;
    }

    private void recordBuilt(String tag) {
        builtCounts.put(tag, countTag(tag));
    }

    boolean isStanding(String tag) {
        int n = countTag(tag);
        if (n == 0) {
            return false;
        }
        Integer expected = builtCounts.get(tag);
        return expected == null || n >= expected;
    }

    void rebuildAll() {
        if (Vars.getLocation("ho::cr::enchants") != null) {
            enchBuild();
        }
        if (Vars.getLocation("ho::cr::potions") != null) {
            potionBuild();
        }
        if (Vars.getLocation("ho::cr::armor") != null) {
            armorBuild();
        }
        if (Vars.getLocation("ho::cr::border") != null) {
            borderBuild();
        }
        if (Vars.getLocation("ho::cr::abilities") != null) {
            gemBuild();
        }
        if (Vars.getLocation("ho::cr::arrival") != null) {
            skyBuild();
        }
    }

    void ensureStations() {
        if (Vars.getLocation("ho::cr::enchants") != null && !isStanding("BlissEnchantLimit")) {
            enchBuild();
        }
        if (Vars.getLocation("ho::cr::potions") != null && !isStanding("BlissPotionLimit")) {
            potionBuild();
        }
        if (Vars.getLocation("ho::cr::armor") != null && !isStanding("BlissArmorLimit")) {
            armorBuild();
        }
        if (Vars.getLocation("ho::cr::border") != null && !isStanding("BlissWorldBorder")) {
            borderBuild();
        }
        if (Vars.getLocation("ho::cr::abilities") != null && !isStanding("BlissGemLimit")) {
            gemBuild();
        }
        if (Vars.getLocation("ho::cr::arrival") != null && !isStanding("BlissCRSky")) {
            skyBuild();
        }
    }

    // --- Enchant station ---

    void enchBuild() {
        enchTeardown();
        Location spot = Vars.getLocation("ho::cr::enchants");
        if (spot == null || spot.getWorld() == null) {
            return;
        }
        Location l = spot.clone().add(0, 1.2, 0);
        ItemDisplay book = spawnItemDisplay(l, bookItem(true), 1.54f, "BlissEnchantLimit", true);
        idleAdd("ench", book, "spin");
        spawnTextDisplay(l.clone().add(0, 0.77, 0), GOLD + "&lEnchantment Limit", "BlissEnchantLimit", 1f);
        spawnInteraction(l, 1.96f, "BlissEnchantLimit", "BlissEnchantLimitRoot", "");
        idleStart("ench");
        recordBuilt("BlissEnchantLimit");
    }

    void enchTeardown() {
        enchGen++;
        hoKill("BlissEnchantLimit");
        idleClear("ench");
        enchOpen = false;
        enchEditing = null;
        enchLevelText = null;
    }

    private void enchExpand() {
        List<String> list = enchList();
        Location spot = Vars.getLocation("ho::cr::enchants");
        if (list.isEmpty() || spot == null || spot.getWorld() == null) {
            return;
        }
        hoKill("BlissEnchantSpread");
        enchOpen = true;
        int gen = ++enchGen;
        Location base = spot.clone().add(0, 1.2, 0);
        for (int i = 0; i < list.size(); i++) {
            final int idx = i;
            final String key = list.get(i);
            long delay = idx / 3L;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (enchGen != gen) {
                    return;
                }
                Location target = ringSpot(spot, idx);
                ItemDisplay e = spawnItemDisplay(base, bookItem(false), 1.26f, "BlissEnchantLimit", false);
                e.addScoreboardTag("BlissEnchantSpread");
                e.setTeleportDuration(3);
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (enchGen != gen) {
                        return;
                    }
                    if (!e.isDead() && e.isValid()) {
                        e.teleport(target);
                    }
                }, 1L);
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (enchGen != gen) {
                        return;
                    }
                    int cap = enchCap(key);
                    String label = pretty(key) + (cap >= 0 ? " [" + cap + "]" : "");
                    TextDisplay td = spawnTextDisplay(target.clone().add(0, 0.77, 0),
                            GOLD + "&l" + label, "BlissEnchantLimit", 1f);
                    td.addScoreboardTag("BlissEnchantSpread");
                    Interaction inter = spawnInteraction(target, 1.68f,
                            "BlissEnchantLimit", "BlissEnchantLimitPick", key);
                    inter.addScoreboardTag("BlissEnchantSpread");
                }, 4L);
            }, delay);
        }
    }

    private void enchCollapse() {
        enchOpen = false;
        enchGen++;
        Location spot = Vars.getLocation("ho::cr::enchants");
        Location base = spot != null ? spot.clone().add(0, 1.2, 0) : null;
        for (World w : Bukkit.getWorlds()) {
            for (Entity e : w.getEntities()) {
                if (e.getScoreboardTags().contains("BlissEnchantSpread")) {
                    if (e instanceof ItemDisplay id && base != null) {
                        id.setTeleportDuration(3);
                        id.teleport(base);
                    } else {
                        e.remove();
                    }
                }
            }
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> hoKill("BlissEnchantSpread"), 4L);
    }

    private void enchAdjust(int delta) {
        if (enchEditing == null) {
            return;
        }
        Enchantment en = getEnch(enchEditing);
        int max = en != null ? Math.max(1, en.getMaxLevel()) : 5;
        enchEditLevel = Math.max(0, Math.min(max, enchEditLevel + delta));
        if (enchLevelText != null && !enchLevelText.isDead()) {
            enchLevelText.text(Text.mm(GOLD + "&l" + levelText(enchEditLevel)));
        }
        Location spot = Vars.getLocation("ho::cr::enchants");
        if (spot != null && spot.getWorld() != null) {
            spot.getWorld().playSound(spot, "block.note_block.hat", 1.4f, delta > 0 ? 1.6f : 0.8f);
        }
    }

    private void enchSave(Player p) {
        if (enchEditing == null) {
            return;
        }
        String key = enchEditing;
        Vars.set("ho::enchCap::" + key, enchEditLevel);
        enchEditing = null;
        hoKill("BlissEnchantEditor");
        Text.send(p, ControlRoomLimitStatus.savedNotice(ControlRoomLimitStatus.Kind.ENCHANTMENT));
        String v = enchEditLevel == 0 ? "banned" : "max " + enchEditLevel;
        broadcast(ControlRoomLimitStatus.broadcast(ControlRoomLimitStatus.Kind.ENCHANTMENT, pretty(key), v));
    }

    // --- Potion station ---

    void potionBuild() {
        potionTeardown();
        Location spot = Vars.getLocation("ho::cr::potions");
        if (spot == null || spot.getWorld() == null) {
            return;
        }
        Location l = spot.clone().add(0, 1.2, 0);
        ItemDisplay b = spawnItemDisplay(l, potionItem(-1, false), 1.54f, "BlissPotionLimit", true);
        idleAdd("potion", b, "spin");
        spawnTextDisplay(l.clone().add(0, 0.77, 0), GOLD + "&lPotion Limit", "BlissPotionLimit", 1f);
        spawnInteraction(l, 1.96f, "BlissPotionLimit", "BlissPotionLimitRoot", "");
        idleStart("potion");
        recordBuilt("BlissPotionLimit");
    }

    void potionTeardown() {
        potionGen++;
        hoKill("BlissPotionLimit");
        idleClear("potion");
        potionOpen = false;
        potionEditing = null;
        potionLevelText = null;
    }

    private void potionExpand() {
        List<String> list = potionList();
        Location spot = Vars.getLocation("ho::cr::potions");
        if (list.isEmpty() || spot == null || spot.getWorld() == null) {
            return;
        }
        hoKill("BlissPotionSpread");
        potionOpen = true;
        int gen = ++potionGen;
        Location base = spot.clone().add(0, 1.2, 0);
        for (int i = 0; i < list.size(); i++) {
            final int idx = i;
            final String key = list.get(i);
            long delay = idx / 3L;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (potionGen != gen) {
                    return;
                }
                Location target = ringSpot(spot, idx);
                PotionEffectType pt = getPotion(key);
                int col = pt != null ? pt.getColor().asRGB() : 0xFFFFFF;
                ItemDisplay e = spawnItemDisplay(base, potionItem(col, false), 1.26f, "BlissPotionLimit", false);
                e.addScoreboardTag("BlissPotionSpread");
                e.setTeleportDuration(3);
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (potionGen != gen) {
                        return;
                    }
                    if (!e.isDead() && e.isValid()) {
                        e.teleport(target);
                    }
                }, 1L);
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (potionGen != gen) {
                        return;
                    }
                    int cap = potionCap(key);
                    String label = pretty(key) + (cap >= 0 ? " [" + cap + "]" : "");
                    TextDisplay td = spawnTextDisplay(target.clone().add(0, 0.77, 0),
                            GOLD + "&l" + label, "BlissPotionLimit", 1f);
                    td.addScoreboardTag("BlissPotionSpread");
                    Interaction inter = spawnInteraction(target, 1.68f,
                            "BlissPotionLimit", "BlissPotionLimitPick", key);
                    inter.addScoreboardTag("BlissPotionSpread");
                }, 4L);
            }, delay);
        }
    }

    private void potionCollapse() {
        potionOpen = false;
        potionGen++;
        Location spot = Vars.getLocation("ho::cr::potions");
        Location base = spot != null ? spot.clone().add(0, 1.2, 0) : null;
        for (World w : Bukkit.getWorlds()) {
            for (Entity e : w.getEntities()) {
                if (e.getScoreboardTags().contains("BlissPotionSpread")) {
                    if (e instanceof ItemDisplay id && base != null) {
                        id.setTeleportDuration(3);
                        id.teleport(base);
                    } else {
                        e.remove();
                    }
                }
            }
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> hoKill("BlissPotionSpread"), 4L);
    }

    private void potionAdjust(int delta) {
        if (potionEditing == null) {
            return;
        }
        potionEditLevel = Math.max(0, Math.min(5, potionEditLevel + delta));
        if (potionLevelText != null && !potionLevelText.isDead()) {
            potionLevelText.text(Text.mm(GOLD + "&l" + levelText(potionEditLevel)));
        }
        Location spot = Vars.getLocation("ho::cr::potions");
        if (spot != null && spot.getWorld() != null) {
            spot.getWorld().playSound(spot, "block.note_block.hat", 1.4f, delta > 0 ? 1.6f : 0.8f);
        }
    }

    private void potionSave(Player p) {
        if (potionEditing == null) {
            return;
        }
        String key = potionEditing;
        Vars.set("ho::potionCap::" + key, potionEditLevel);
        potionEditing = null;
        hoKill("BlissPotionEditor");
        // The Java port currently stores these values but has no enforcement listener.
        Text.send(p, ControlRoomLimitStatus.savedNotice(ControlRoomLimitStatus.Kind.POTION));
        String v = potionEditLevel == 0 ? "banned" : "max " + potionEditLevel;
        broadcast(ControlRoomLimitStatus.broadcast(ControlRoomLimitStatus.Kind.POTION, pretty(key), v));
    }

    // --- Armor & Kit station ---

    private static ItemStack armorMat(String tier, String piece) {
        Material m = Material.matchMaterial(tier + "_" + piece);
        return m != null ? new ItemStack(m) : new ItemStack(Material.AIR);
    }

    static Vector shieldOffset() {
        Object x = Vars.get("ho::cr::shieldOff::x");
        if (x instanceof Number nx) {
            double y = asDouble(Vars.get("ho::cr::shieldOff::y"), 0.55);
            double z = asDouble(Vars.get("ho::cr::shieldOff::z"), 0.55);
            return new Vector(nx.doubleValue(), y, z);
        }
        return new Vector(-0.55, 0.55, 0.55);
    }

    void armorBuild() {
        armorTeardown();
        Location spot = Vars.getLocation("ho::cr::armor");
        if (spot == null || spot.getWorld() == null) {
            return;
        }
        World w = spot.getWorld();
        Location c = new Location(w, Math.floor(spot.getX()) + 0.5,
                Math.floor(spot.getY()), Math.floor(spot.getZ()) + 0.5);
        Block b = c.getBlock();
        if (b.getType() != Material.QUARTZ_PILLAR) {
            Vars.set("ho::cr::shrine::loc", b.getLocation());
            Vars.set("ho::cr::shrine::data", b.getBlockData().getAsString());
            b.setType(Material.QUARTZ_PILLAR);
        }
        Location top = c.clone().add(0, 1.4, 0);
        ItemStack pedge = Vars.getTemp("-item::PEdgeItem") instanceof ItemStack st
                ? st.clone() : new ItemStack(Material.DIAMOND_SWORD);
        ItemDisplay edge = spawnItemDisplay(top, pedge, 1.26f, "BlissArmorLimit", true);
        edge.setGlowing(true);
        edge.setGlowColorOverride(Color.fromRGB(255, 228, 100));
        idleAdd("armor", edge, "upright");
        spawnTextDisplay(top.clone().add(0, 1.25, 0), GOLD + "&lPrismatic Edge", "BlissArmorLimit", 1f);

        Vector pf = hoFacing(spot);
        Location arrival = Vars.getLocation("ho::cr::arrival");
        if (arrival != null) {
            Vector pa = new Vector(arrival.getX() - spot.getX(), 0, arrival.getZ() - spot.getZ());
            if (pa.length() > 0.01) {
                pf = pa.normalize();
            }
        }
        Vector ps = new Vector(-pf.getZ(), 0, pf.getX());
        Location prow = top.clone().add(0, 1.65, 0);
        spawnInteraction(prow.clone().add(ps.clone().multiply(-0.85)), 0.6f, "BlissArmorLimit", "BlissArmorLimitOff", "PRISMATIC");
        spawnInteraction(prow.clone().add(ps.clone().multiply(0.85)), 0.6f, "BlissArmorLimit", "BlissArmorLimitOn", "PRISMATIC");
        armorToggleTexts.put("PRISMATIC", spawnTextDisplay(prow, toggleLine("PRISMATIC"), "BlissArmorLimit", 1f));

        Vector d = spot.getDirection();
        double fx = d.getX(), fz = d.getZ();
        double len = Math.sqrt(fx * fx + fz * fz);
        if (len < 0.001) {
            fx = 0; fz = 1; len = 1;
        }
        fx /= len; fz /= len;

        armorDial("PEARL_LIMIT", partSpot("pearllimit", c, 1, fx, fz));
        armorToggle("WEB", partSpot("web", c, 2, fx, fz), partSide("web", 2, fx, fz));
        armorToggle("ELYTRA", partSpot("elytra", c, 3.3, fx, fz), partSide("elytra", 3.3, fx, fz));

        Location standLoc = partSpot("stand", c, 4, fx, fz);
        Vector standSide = partSide("stand", 4, fx, fz);
        float standYaw = yawToArmor(standLoc);
        Location sl = new Location(standLoc.getWorld(), standLoc.getX(), standLoc.getY(), standLoc.getZ(), standYaw, 0f);
        ArmorStand stand = sl.getWorld().spawn(sl, ArmorStand.class, as -> {
            as.setGravity(false);
            as.setInvulnerable(true);
            as.setCanPickupItems(false);
            as.setPersistent(false);
            as.setSilent(true);
            as.setBasePlate(true);
            as.setArms(false);
            as.addScoreboardTag("BlissArmorLimit");
            as.addScoreboardTag("BlissArmorLimitStand");
        });
        armorStand = stand;
        armorDress();
        spawnTextDisplay(standLoc.clone().add(0, 2.35, 0), GOLD + "&lArmor Limit", "BlissArmorLimit", 1f);
        double[] ys = {1.8, 1.3, 0.85, 0.35};
        for (int i = 0; i < ARMOR_PIECES.size(); i++) {
            String piece = ARMOR_PIECES.get(i);
            Location row = standLoc.clone().add(0, ys[i], 0);
            Location right = row.clone().add(standSide.clone().multiply(0.95));
            Location left = row.clone().add(standSide.clone().multiply(-0.95));
            spawnTextDisplay(right, "&f", "BlissArmorLimit", 1.3f);
            spawnInteraction(right, 0.45f, "BlissArmorLimit", "BlissArmorLimitUp", piece);
            spawnTextDisplay(left, "&f", "BlissArmorLimit", 1.3f);
            spawnInteraction(left, 0.45f, "BlissArmorLimit", "BlissArmorLimitDown", piece);
        }

        armorToggle("GOD_APPLE", partSpot("godapple", c, 4.7, fx, fz), partSide("godapple", 4.7, fx, fz));
        armorToggle("VILLAGER", partSpot("villager", c, 6, fx, fz), partSide("villager", 6, fx, fz));
        armorToggle("SHIELD", partSpot("shield", c, 7, fx, fz), partSide("shield", 7, fx, fz));
        armorDial("PEARL_COOLDOWN", partSpot("pearlcooldown", c, 8, fx, fz));
        armorDial("TOTEM_LIMIT", partSpot("totemlimit", c, 9, fx, fz));

        idleStart("armor");
        recordBuilt("BlissArmorLimit");
    }

    private static Vector arcDir(double step, double fx, double fz) {
        double rad = Math.toRadians(step * 36.0);
        return new Vector(fx * Math.cos(rad) - fz * Math.sin(rad), 0,
                fx * Math.sin(rad) + fz * Math.cos(rad));
    }

    private static Location partSpot(String part, Location c, double step, double fx, double fz) {
        Location saved = Vars.getLocation("ho::cr::armorPart::" + part);
        if (saved != null) {
            return saved.clone();
        }
        return c.clone().add(arcDir(step, fx, fz).multiply(8.0));
    }

    private static Vector partSide(String part, double step, double fx, double fz) {
        Location saved = Vars.getLocation("ho::cr::armorPart::" + part);
        if (saved != null) {
            Vector f = hoFacing(saved);
            return new Vector(-f.getZ(), 0, f.getX());
        }
        Vector v = arcDir(step, fx, fz);
        return new Vector(-v.getZ(), 0, v.getX());
    }

    private static float yawToArmor(Location from) {
        Location armor = Vars.getLocation("ho::cr::armor");
        if (armor == null) {
            return 0f;
        }
        double dx = armor.getX() - from.getX();
        double dz = armor.getZ() - from.getZ();
        return (float) Math.toDegrees(Math.atan2(dz, -dx));
    }

    void armorTeardown() {
        hoKill("BlissArmorLimit");
        idleClear("armor");
        armorToggleTexts.clear();
        armorDialTexts.clear();
        armorStand = null;
    }

    void armorRestoreShrine() {
        Location loc = Vars.getLocation("ho::cr::shrine::loc");
        if (loc == null || loc.getWorld() == null) {
            return;
        }
        Block b = loc.getBlock();
        if (b.getType() == Material.QUARTZ_PILLAR) {
            Object data = Vars.get("ho::cr::shrine::data");
            if (data != null) {
                b.setBlockData(Bukkit.createBlockData(String.valueOf(data)), false);
            }
        }
        Vars.delete("ho::cr::shrine::*");
    }

    private void armorDress() {
        ArmorStand s = armorStand;
        if (s == null || s.isDead()) {
            for (World w : Bukkit.getWorlds()) {
                for (Entity e : w.getEntities()) {
                    if (e instanceof ArmorStand as && as.getScoreboardTags().contains("BlissArmorLimitStand")) {
                        s = as;
                        armorStand = as;
                        break;
                    }
                }
            }
        }
        if (s == null || s.isDead() || s.getEquipment() == null) {
            return;
        }
        s.getEquipment().setHelmet(armorMat(tierName("HELMET"), "HELMET"));
        s.getEquipment().setChestplate(armorMat(tierName("CHESTPLATE"), "CHESTPLATE"));
        s.getEquipment().setLeggings(armorMat(tierName("LEGGINGS"), "LEGGINGS"));
        s.getEquipment().setBoots(armorMat(tierName("BOOTS"), "BOOTS"));
    }

    private static String tierName(String piece) {
        int idx = Math.max(1, Math.min(6, getInt("ho::armorTier::" + piece, 6)));
        return ARMOR_TIERS.get(idx - 1);
    }

    private static String toggleTitle(String k) {
        return switch (k) {
            case "PRISMATIC" -> "Prismatic Edge";
            case "GOD_APPLE" -> "God Apple Toggle";
            case "ELYTRA" -> "Elytra Toggle";
            case "VILLAGER" -> "Villager Toggle";
            case "SHIELD" -> "Shield Toggle";
            default -> "Web Toggle";
        };
    }

    private static String toggleKey(String k) {
        return switch (k) {
            case "PRISMATIC" -> "prismatic";
            case "GOD_APPLE" -> "godApples";
            case "ELYTRA" -> "elytra";
            case "VILLAGER" -> "villagers";
            case "SHIELD" -> "shield";
            default -> "cobwebs";
        };
    }

    private static String toggleLine(String k) {
        boolean on = Boolean.TRUE.equals(Vars.get("ho::kit::" + toggleKey(k)));
        return "&f  " + (on ? "<##5BE05B>&lEnabled" : "<##FF4A4A>&lDisabled") + "  &f";
    }

    private void armorToggle(String k, Location l, Vector side) {
        double bodyY = "VILLAGER".equals(k) ? 2.05 : 1.2;
        Location body = l.clone().add(0, bodyY, 0);
        if ("VILLAGER".equals(k)) {
            float yaw = yawToArmor(l);
            Location vl = new Location(l.getWorld(), l.getX(), l.getY(), l.getZ(), yaw, 0f);
            vl.getWorld().spawn(vl, Villager.class, v -> {
                v.setAI(false);
                v.setInvulnerable(true);
                v.setSilent(true);
                v.setCollidable(false);
                v.setPersistent(false);
                v.setRemoveWhenFarAway(false);
                v.addScoreboardTag("BlissArmorLimit");
            });
        } else {
            Material mat = switch (k) {
                case "GOD_APPLE" -> Material.ENCHANTED_GOLDEN_APPLE;
                case "ELYTRA" -> Material.ELYTRA;
                case "SHIELD" -> Material.SHIELD;
                default -> Material.COBWEB;
            };
            float yaw = yawToArmor(l);
            if ("SHIELD".equals(k) && !Boolean.TRUE.equals(Vars.get("ho::cr::shieldFlip"))) {
                yaw += 180f;
            }
            Location bl = new Location(body.getWorld(), body.getX(), body.getY(), body.getZ(), yaw, 0f);
            ItemDisplay e = spawnItemDisplay(bl, new ItemStack(mat), 1.4f, "BlissArmorLimit", true);
            if ("SHIELD".equals(k)) {
                e.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
                Vector off = shieldOffset();
                Transformation cur = e.getTransformation();
                e.setTransformation(new Transformation(
                        new Vector3f((float) off.getX(), (float) off.getY(), (float) off.getZ()),
                        cur.getLeftRotation(),
                        new Vector3f(1.1f, 1.1f, 1.1f),
                        cur.getRightRotation()));
            } else {
                idleAdd("armor", e, "spin");
            }
        }
        spawnTextDisplay(body.clone().add(0, 0.95, 0), GOLD + "&l" + toggleTitle(k), "BlissArmorLimit", 1f);
        Location row = body.clone().add(0, 1.5, 0);
        spawnInteraction(row.clone().add(side.clone().multiply(-0.85)), 0.6f, "BlissArmorLimit", "BlissArmorLimitOff", k);
        spawnInteraction(row.clone().add(side.clone().multiply(0.85)), 0.6f, "BlissArmorLimit", "BlissArmorLimitOn", k);
        armorToggleTexts.put(k, spawnTextDisplay(row, toggleLine(k), "BlissArmorLimit", 1f));
    }

    private static String dialText(String k) {
        if ("PEARL_COOLDOWN".equals(k)) {
            return "Modifier: x" + fix2(asDouble(Vars.get("ho::kit::pearlMult"), 1.0));
        }
        if ("TOTEM_LIMIT".equals(k)) {
            int n = getInt("ho::kit::totemLimit", -1);
            return n == -1 ? "Limit: Unlimited" : "Limit: " + n;
        }
        int n = getInt("ho::kit::pearlLimit", -1);
        return n == -1 ? "Limit: Unlimited" : "Limit: " + n;
    }

    private void armorDial(String k, Location l) {
        Location body = l.clone().add(0, 1.2, 0);
        Material mat = "TOTEM_LIMIT".equals(k) ? Material.TOTEM_OF_UNDYING : Material.ENDER_PEARL;
        String title = switch (k) {
            case "PEARL_COOLDOWN" -> "Pearl Cooldown Modifier";
            case "TOTEM_LIMIT" -> "Totem Limit";
            default -> "Pearl Limit";
        };
        ItemDisplay e = spawnItemDisplay(body, new ItemStack(mat), 1.4f, "BlissArmorLimit", true);
        idleAdd("armor", e, "spin");
        spawnTextDisplay(body.clone().add(0, 0.7, 0), GOLD + "&l" + title, "BlissArmorLimit", 1f);
        Location down = body.clone().add(0, 1.15, 0);
        Location mid = body.clone().add(0, 1.6, 0);
        Location up = body.clone().add(0, 2.05, 0);
        spawnTextDisplay(down, "&f", "BlissArmorLimit", 1.35f);
        spawnInteraction(down, 0.4f, "BlissArmorLimit", "BlissArmorLimitModDown", k);
        spawnTextDisplay(up, "&f", "BlissArmorLimit", 1.35f);
        spawnInteraction(up, 0.4f, "BlissArmorLimit", "BlissArmorLimitModUp", k);
        armorDialTexts.put(k, spawnTextDisplay(mid, GOLD + "&l" + dialText(k), "BlissArmorLimit", 1f));
    }

    private static void pearlLimitStep(int d) {
        int n = getInt("ho::kit::pearlLimit", -1);
        if (n == -1) {
            if (d >= 0) {
                return;
            }
            n = 32;
        } else {
            n += d;
            if (n > 32) {
                n = -1;
            } else if (n < 4) {
                n = 4;
            }
        }
        Vars.set("ho::kit::pearlLimit", n);
    }

    private static void totemLimitStep(int d) {
        int n = getInt("ho::kit::totemLimit", -1);
        if (n == -1) {
            if (d >= 0) {
                return;
            }
            n = 8;
        } else {
            n += d;
            if (n > 8) {
                n = -1;
            } else if (n < 1) {
                n = 1;
            }
        }
        Vars.set("ho::kit::totemLimit", n);
    }

    // --- World Border station ---

    void borderBuild() {
        hoKill("BlissWorldBorder");
        borderText = null;
        Location spot = Vars.getLocation("ho::cr::border");
        if (spot == null || spot.getWorld() == null) {
            return;
        }
        Location l = spot.clone().add(0, 1.2, 0);
        ItemStack paper = new ItemStack(Material.PAPER);
        ItemMeta pm = paper.getItemMeta();
        Bliss.setCustomModelData(pm, 730);
        paper.setItemMeta(pm);
        l.getWorld().spawn(l.clone().add(0, 0.4, 0), ItemDisplay.class, e -> {
            e.setItemStack(paper);
            e.setBillboard(Display.Billboard.CENTER);
            e.setBrightness(new Display.Brightness(15, 15));
            Transformation cur = e.getTransformation();
            e.setTransformation(new Transformation(
                    cur.getTranslation(), cur.getLeftRotation(),
                    new Vector3f(2.6f, 2.6f, 2.6f), cur.getRightRotation()));
            e.setDisplayWidth(3.6f);
            e.setDisplayHeight(3.6f);
            e.setPersistent(false);
            e.addScoreboardTag("BlissWorldBorder");
        });
        spawnTextDisplay(l.clone().add(0, 1.95, 0), GOLD + "&lWorld Border Size", "BlissWorldBorder", 1f);
        Location down = l.clone().add(0, 2.15, 0);
        Location mid = l.clone().add(0, 2.6, 0);
        Location up = l.clone().add(0, 3.05, 0);
        spawnTextDisplay(down, "&f", "BlissWorldBorder", 1.35f);
        spawnInteraction(down, 0.4f, "BlissWorldBorder", "BlissWorldBorderDown", "");
        spawnTextDisplay(up, "&f", "BlissWorldBorder", 1.35f);
        spawnInteraction(up, 0.4f, "BlissWorldBorder", "BlissWorldBorderUp", "");
        TextDisplay td = spawnTextDisplay(mid, GOLD + "&l" + borderTextStr(), "BlissWorldBorder", 1f);
        td.addScoreboardTag("BlissWorldBorderText");
        borderText = td;
        recordBuilt("BlissWorldBorder");
    }

    private static int borderIndex() {
        int cur = getInt("ho::kit::borderSize", 0);
        for (int i = 0; i < BORDER_STEPS.length; i++) {
            if (BORDER_STEPS[i] == cur) {
                return i;
            }
        }
        return 1; // 5000 default (1-based index 2 in Skript)
    }

    private static String borderTextStr() {
        int v = BORDER_STEPS[borderIndex()];
        return "Size: " + (v / 1000) + "k blocks";
    }

    private static boolean borderStep(int d) {
        int i = borderIndex();
        int n = Math.max(0, Math.min(BORDER_STEPS.length - 1, i + d));
        int cur = getInt("ho::kit::borderSize", 0);
        boolean changed = (n != i) || (cur != BORDER_STEPS[n]);
        Vars.set("ho::kit::borderSize", BORDER_STEPS[n]);
        return changed;
    }

    // --- Skybox ---

    void skyBuild() {
        hoKill("BlissCRSky");
        if (Boolean.TRUE.equals(Vars.get("ho::cr::skyOff"))) {
            return;
        }
        Location l = Vars.getLocation("ho::cr::arrival");
        if (l == null || l.getWorld() == null) {
            return;
        }
        ItemStack paper = new ItemStack(Material.PAPER);
        ItemMeta pm = paper.getItemMeta();
        Bliss.setCustomModelData(pm, 731);
        paper.setItemMeta(pm);
        Location skyLoc = new Location(l.getWorld(), l.getX(), l.getY() + 40.0, l.getZ());
        l.getWorld().spawn(skyLoc, ItemDisplay.class, e -> {
            e.setItemStack(paper);
            Transformation cur = e.getTransformation();
            e.setTransformation(new Transformation(
                    cur.getTranslation(), cur.getLeftRotation(),
                    new Vector3f(-600f, -600f, -600f), cur.getRightRotation()));
            e.setViewRange(10f);
            e.setBrightness(new Display.Brightness(15, 15));
            e.setPersistent(false);
            e.addScoreboardTag("BlissCRSky");
        });
        recordBuilt("BlissCRSky");
    }

    // --- Gem Abilities station ---

    private static ItemStack gemIcon(String gem) {
        if ("heretic".equals(gem)) {
            ItemStack h = tempItem("Bliss.Heretic.Gem");
            if (h != null) {
                return h.clone();
            }
        }
        if ("auratus".equals(gem)) {
            ItemStack a = tempItem("Bliss.Auratus.Gem");
            if (a != null) {
                return a.clone();
            }
        }
        ItemStack g = tempItem("gem::" + gem + "::2::10");
        return g != null ? g.clone() : new ItemStack(Material.PRISMARINE_SHARD);
    }

    private static int abilIndex(String key) {
        return ABIL_KEYS.indexOf(key);
    }

    private static int hoAbilPct(String key) {
        return getInt("ho::abil::pct::" + key, 100);
    }

    private static String abilLabel(String key) {
        int i = abilIndex(key);
        String name = i >= 0 ? ABIL_NAMES.get(i) : key;
        if (Boolean.TRUE.equals(Vars.get("ho::abil::ban::" + key))) {
            return name + " [Banned]";
        }
        int p = hoAbilPct(key);
        return p != 100 ? name + " [x" + fix2(p / 100.0) + "]" : name;
    }

    private String abilValueText() {
        return gemEditBan ? "Banned" : "x" + fix2(gemEditPct / 100.0);
    }

    void gemBuild() {
        gemTeardown();
        Location spot = Vars.getLocation("ho::cr::abilities");
        if (spot == null || spot.getWorld() == null) {
            return;
        }
        Location l = spot.clone().add(0, 1.2, 0);
        ItemDisplay root = spawnItemDisplay(l, new ItemStack(Material.NETHER_STAR), 1.54f, "BlissGemLimit", true);
        idleAdd("gem", root, "spin");
        spawnTextDisplay(l.clone().add(0, 0.77, 0), GOLD + "&lGem Abilities", "BlissGemLimit", 1f);
        spawnInteraction(l, 1.96f, "BlissGemLimit", "BlissGemLimitRoot", "");
        idleStart("gem");
        recordBuilt("BlissGemLimit");
    }

    void gemTeardown() {
        gemGen++;
        hoKill("BlissGemLimit");
        idleClear("gem");
        gemOpen = false;
        gemEditing = null;
        gemValueText = null;
    }

    private void gemExpand() {
        Location spot = Vars.getLocation("ho::cr::abilities");
        if (spot == null || spot.getWorld() == null) {
            return;
        }
        hoKill("BlissGemSpread");
        gemOpen = true;
        int gen = ++gemGen;
        Location base = spot.clone().add(0, 1.2, 0);
        for (int i = 0; i < ABIL_KEYS.size(); i++) {
            final int idx = i;
            final String key = ABIL_KEYS.get(i);
            final String gem = ABIL_GEMS.get(i);
            long delay = idx / 3L;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (gemGen != gen) {
                    return;
                }
                Location target = ringSpot(spot, idx);
                ItemDisplay e = spawnItemDisplay(base, gemIcon(gem), 1.26f, "BlissGemLimit", false);
                e.addScoreboardTag("BlissGemSpread");
                e.setTeleportDuration(3);
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (gemGen != gen) {
                        return;
                    }
                    if (!e.isDead() && e.isValid()) {
                        e.teleport(target);
                    }
                }, 1L);
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (gemGen != gen) {
                        return;
                    }
                    TextDisplay td = spawnTextDisplay(target.clone().add(0, 0.77, 0),
                            GOLD + "&l" + abilLabel(key), "BlissGemLimit", 1f);
                    td.addScoreboardTag("BlissGemSpread");
                    Interaction inter = spawnInteraction(target, 1.68f,
                            "BlissGemLimit", "BlissGemLimitPick", key);
                    inter.addScoreboardTag("BlissGemSpread");
                }, 4L);
            }, delay);
        }
    }

    private void gemCollapse() {
        gemOpen = false;
        gemGen++;
        Location spot = Vars.getLocation("ho::cr::abilities");
        Location base = spot != null ? spot.clone().add(0, 1.2, 0) : null;
        for (World w : Bukkit.getWorlds()) {
            for (Entity e : w.getEntities()) {
                if (e.getScoreboardTags().contains("BlissGemSpread")) {
                    if (e instanceof ItemDisplay id && base != null) {
                        id.setTeleportDuration(3);
                        id.teleport(base);
                    } else {
                        e.remove();
                    }
                }
            }
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> hoKill("BlissGemSpread"), 4L);
    }

    private void gemAdjust(int delta) {
        if (gemEditing == null) {
            return;
        }
        gemEditBan = false;
        gemEditPct = Math.max(25, Math.min(200, gemEditPct + delta * 25));
        if (gemValueText != null && !gemValueText.isDead()) {
            gemValueText.text(Text.mm(GOLD + "&l" + abilValueText()));
        }
        Location spot = Vars.getLocation("ho::cr::abilities");
        if (spot != null && spot.getWorld() != null) {
            spot.getWorld().playSound(spot, "block.note_block.hat", 1.4f, delta > 0 ? 1.6f : 0.8f);
        }
    }

    private void gemSetBan(boolean ban) {
        if (gemEditing == null) {
            return;
        }
        gemEditBan = ban;
        if (gemValueText != null && !gemValueText.isDead()) {
            gemValueText.text(Text.mm(GOLD + "&l" + abilValueText()));
        }
        Location spot = Vars.getLocation("ho::cr::abilities");
        if (spot != null && spot.getWorld() != null) {
            spot.getWorld().playSound(spot, "block.note_block.pling", 1.2f, ban ? 0.7f : 1.5f);
        }
    }

    private void gemSave(Player p) {
        if (gemEditing == null) {
            return;
        }
        String key = gemEditing;
        int idx = abilIndex(key);
        String name = idx >= 0 ? ABIL_NAMES.get(idx) : key;
        String v;
        if (gemEditBan) {
            Vars.set("ho::abil::ban::" + key, true);
            v = "banned";
        } else {
            Vars.delete("ho::abil::ban::" + key);
            Vars.set("ho::abil::pct::" + key, gemEditPct);
            v = gemEditPct == 100 ? "allowed" : "x" + fix2(gemEditPct / 100.0);
        }
        gemEditing = null;
        hoKill("BlissGemEditor");
        Text.send(p, "&7Gem ability rule saved.");
        broadcast("&e✦ &6Gem Ability set: &e" + name + " &7→ &f" + v);
    }

    // --- Spot / Build helpers ---

    void spotSet(String kind, Player p) {
        Location l = p.getLocation().clone();
        if ("armor".equals(kind)) {
            if (l.getBlock().getType() != Material.QUARTZ_PILLAR
                    && l.getBlock().getRelative(0, -1, 0).getType() == Material.QUARTZ_PILLAR) {
                l.subtract(0, 1, 0);
            }
        }
        Vars.set("ho::cr::" + kind, l);
        switch (kind) {
            case "enchants" -> enchBuild();
            case "potions" -> potionBuild();
            case "armor" -> armorBuild();
            case "border" -> borderBuild();
            case "abilities" -> gemBuild();
            default -> { }
        }
    }

    void spotClear(String kind) {
        Vars.delete("ho::cr::" + kind);
        switch (kind) {
            case "enchants" -> enchTeardown();
            case "potions" -> potionTeardown();
            case "armor" -> { armorTeardown(); armorRestoreShrine(); }
            case "border" -> hoKill("BlissWorldBorder");
            case "abilities" -> gemTeardown();
            default -> { }
        }
    }

    static void spotStatus(String kind, String label, Player p) {
        Location l = Vars.getLocation("ho::cr::" + kind);
        if (l != null && l.getWorld() != null) {
            Text.send(p, "&7" + label + ": &f" + l.getWorld().getName()
                    + " &7@ &f" + fix1(l.getX()) + ", " + fix1(l.getY())
                    + ", " + fix1(l.getZ()));
        } else {
            Text.send(p, "&7No " + label + " spot set &7(&f/assessment controlroom "
                    + kind + " set&7).");
        }
    }

    /**
     * Pure geometry predicate for the built-in Control Room sanctuary floor
     * (centered at {@code (0, 72, 0)}). Guarantees solid flooring beneath the
     * arrival pad, all five station pads, cardinal bridges, NE bridge, and
     * outer ring walkway.
     */
    public static boolean isControlRoomFloor(int x, int z) {
        double distSq = (double) x * x + (double) z * z;
        // Central sanctum platform (radius 11.5)
        if (distSq <= 11.5 * 11.5) {
            return true;
        }
        // Outer celestial ring walkway connecting all stations (radius 19..23)
        if (distSq >= 19.0 * 19.0 && distSq <= 23.0 * 23.0) {
            return true;
        }
        // 4 cardinal grand bridges (5 blocks wide)
        if (Math.abs(x) <= 2 && Math.abs(z) <= 26) {
            return true;
        }
        if (Math.abs(z) <= 2 && Math.abs(x) <= 26) {
            return true;
        }
        // 4 cardinal station circular pads (radius 6.5)
        if (distSqTo(x, z, 0, -21) <= 6.5 * 6.5
                || distSqTo(x, z, 0, 21) <= 6.5 * 6.5
                || distSqTo(x, z, 21, 0) <= 6.5 * 6.5
                || distSqTo(x, z, -21, 0) <= 6.5 * 6.5) {
            return true;
        }
        // Northeast Gem Abilities station pad (radius 5.5) + diagonal bridge
        if (distSqTo(x, z, 15, -15) <= 5.5 * 5.5) {
            return true;
        }
        return x >= 0 && z <= 0 && Math.abs(x + z) <= 2 && distSq <= 21.5 * 21.5;
    }

    private static double distSqTo(int x, int z, int cx, int cz) {
        double dx = x - cx;
        double dz = z - cz;
        return dx * dx + dz * dz;
    }

    /** Builds the built-in celestial Control Room sanctuary natively (no external NBT/datapack needed). */
    private void buildDefaultControlRoom(World w) {
        final int floorY = 72;
        for (int cx = -2; cx <= 2; cx++) {
            for (int cz = -2; cz <= 2; cz++) {
                w.getChunkAt(cx, cz).load();
            }
        }
        // Clear previous blocks in the sanctuary volume
        for (int x = -30; x <= 30; x++) {
            for (int z = -30; z <= 30; z++) {
                for (int y = floorY - 3; y <= floorY + 15; y++) {
                    Block b = w.getBlockAt(x, y, z);
                    if (b.getType() != Material.AIR) {
                        b.setType(Material.AIR, false);
                    }
                }
            }
        }
        // Floor + solid 2-block under-hull + perimeter curb
        int[][] stations = {{0, -21}, {0, 21}, {21, 0}, {-21, 0}, {15, -15}};
        for (int x = -28; x <= 28; x++) {
            for (int z = -28; z <= 28; z++) {
                if (!isControlRoomFloor(x, z)) {
                    continue;
                }
                boolean edge = !isControlRoomFloor(x + 1, z)
                        || !isControlRoomFloor(x - 1, z)
                        || !isControlRoomFloor(x, z + 1)
                        || !isControlRoomFloor(x, z - 1);
                double dist = Math.hypot(x, z);

                // Under-hull for visual depth
                w.getBlockAt(x, floorY - 1, z).setType(Material.POLISHED_DEEPSLATE, false);
                if (!edge) {
                    w.getBlockAt(x, floorY - 2, z).setType(Material.DEEPSLATE_BRICKS, false);
                }

                // Choose surface tile
                Material surface;
                boolean nearStationCenter = false;
                boolean onStationRing = false;
                for (int[] st : stations) {
                    double sd = Math.hypot(x - st[0], z - st[1]);
                    if (sd <= 1.5) {
                        nearStationCenter = true;
                    } else if (sd >= 2.5 && sd <= 3.5) {
                        onStationRing = true;
                    }
                }

                if (x == 0 && z == 0) {
                    surface = Material.GOLD_BLOCK;
                } else if (dist <= 2.5) {
                    surface = Material.GILDED_BLACKSTONE;
                } else if ((Math.abs(x) == 3 && z == 0) || (x == 0 && Math.abs(z) == 3)) {
                    surface = Material.SEA_LANTERN;
                } else if (dist <= 4.5) {
                    surface = Material.QUARTZ_BRICKS;
                } else if (nearStationCenter) {
                    surface = Material.GILDED_BLACKSTONE;
                } else if (onStationRing) {
                    surface = ((x + z) & 1) == 0 ? Material.QUARTZ_BRICKS : Material.SEA_LANTERN;
                } else if (edge) {
                    surface = Material.POLISHED_BLACKSTONE_BRICKS;
                } else if (x == 0 || z == 0 || (x > 0 && z < 0 && x == -z)) {
                    surface = ((Math.abs(x) + Math.abs(z)) % 4 == 0)
                            ? Material.SEA_LANTERN : Material.QUARTZ_BRICKS;
                } else {
                    surface = ((x + z) & 1) == 0
                            ? Material.POLISHED_BLACKSTONE : Material.DEEPSLATE_TILES;
                }
                w.getBlockAt(x, floorY, z).setType(surface, false);

                if (edge && dist > 12.0) {
                    w.getBlockAt(x, floorY + 1, z).setType(Material.POLISHED_BLACKSTONE_SLAB, false);
                }
            }
        }
        // 8 grand celestial pillars framing the sanctuary
        int[][] pillars = {
                {9, -20}, {-9, -20}, {9, 20}, {-9, 20},
                {20, -9}, {20, 9}, {-20, -9}, {-20, 9}
        };
        for (int[] p : pillars) {
            int px = p[0], pz = p[1];
            w.getBlockAt(px, floorY, pz).setType(Material.GILDED_BLACKSTONE, false);
            w.getBlockAt(px, floorY + 1, pz).setType(Material.GILDED_BLACKSTONE, false);
            for (int y = floorY + 2; y <= floorY + 9; y++) {
                w.getBlockAt(px, y, pz).setType(Material.QUARTZ_PILLAR, false);
            }
            w.getBlockAt(px, floorY + 10, pz).setType(Material.SEA_LANTERN, false);
            w.getBlockAt(px, floorY + 11, pz).setType(Material.GOLD_BLOCK, false);
            w.getBlockAt(px, floorY + 12, pz).setType(Material.END_ROD, false);
        }
    }

    /** Rebinds {@code loc} to {@code fallbackWorld} when its world is null. */
    public static Location bindWorldIfMissing(Location loc, World fallbackWorld) {
        if (loc == null) {
            return null;
        }
        if (loc.getWorld() != null || fallbackWorld == null) {
            return loc;
        }
        // An unloaded named world is not a missing world: never silently migrate it.
        if (loc instanceof com.blissmp.storage.VariableDatabase.LazyLocation lazy
                && !ControlRoomTeleportRules.mayBindFallback(lazy.getWorldName())) return loc;
        return new Location(fallbackWorld, loc.getX(), loc.getY(), loc.getZ(),
                loc.getYaw(), loc.getPitch());
    }

    /** Repairs any previously-persisted Control Room locations whose world was null. */
    private void repairControlRoomLocations(World w) {
        if (w == null) {
            return;
        }
        for (String key : List.of("ho::cr::arrival", "ho::cr::enchants",
                "ho::cr::potions", "ho::cr::border", "ho::cr::armor",
                "ho::cr::abilities", "ho::cr::shrine::loc")) {
            Location loc = Vars.getLocation(key);
            if (loc != null && loc.getWorld() == null) {
                Location repaired = bindWorldIfMissing(loc, w);
                if (repaired != loc) Vars.set(key, repaired);
            }
        }
    }

    String buildRoom() {
        loadWorld();
        World w = hoWorld();
        if (w == null) {
            return "failed (world could not be loaded)";
        }
        repairControlRoomLocations(w);
        String source = null;
        File pluginNbt = new File(plugin.getDataFolder(), "controlroom.nbt");
        File legacyNbt = new File("plugins/Skript/controlroom.nbt");
        File nbtFile = pluginNbt.exists() ? pluginNbt : (legacyNbt.exists() ? legacyNbt : null);

        if (nbtFile != null) {
            try {
                Structure s = Bukkit.getStructureManager().loadStructure(nbtFile);
                s.place(new Location(w, -60, 40, -57), false,
                        StructureRotation.NONE, Mirror.NONE, 0, 1.0f, new Random());
                source = nbtFile.getPath();
            } catch (IOException ex) {
                plugin.getLogger().warning("Failed to load " + nbtFile.getPath() + ": " + ex.getMessage());
            }
        }
        if (source == null) {
            try {
                Structure dp = Bukkit.getStructureManager()
                        .loadStructure(new NamespacedKey("bliss", "controlroom"));
                if (dp != null) {
                    dp.place(new Location(w, -60, 40, -57), false,
                            StructureRotation.NONE, Mirror.NONE, 0, 1.0f, new Random());
                    source = "datapack bliss:controlroom";
                }
            } catch (Exception ignored) {
            }
        }
        if (source == null) {
            buildDefaultControlRoom(w);
            source = "built-in Control Room sanctuary";
        }

        if (Vars.getLocation("ho::cr::arrival") == null) {
            Vars.set("ho::cr::arrival", new Location(w, 0.5, 73, 0.5, 0f, 0f));
        }
        if (Vars.getLocation("ho::cr::enchants") == null) {
            Vars.set("ho::cr::enchants", new Location(w, 0.5, 73, -20.5, 0f, 0f));
        }
        if (Vars.getLocation("ho::cr::potions") == null) {
            Vars.set("ho::cr::potions", new Location(w, 0.5, 73, 20.5, 180f, 0f));
        }
        if (Vars.getLocation("ho::cr::border") == null) {
            Vars.set("ho::cr::border", new Location(w, 20.5, 73, 0.5, 90f, 0f));
        }
        if (Vars.getLocation("ho::cr::armor") == null) {
            Vars.set("ho::cr::armor", new Location(w, -20.5, 73, 0.5, -90f, 0f));
        }
        if (Vars.getLocation("ho::cr::abilities") == null) {
            Vars.set("ho::cr::abilities", new Location(w, 15.5, 73, -15.5, 45f, 0f));
        }
        Bukkit.getScheduler().runTaskLater(plugin, this::rebuildAll, 20L);
        return source;
    }

    /** Explicit alternative to the existing native/NBT builder, never a silent fallback. */
    private void pasteSchematic(Player player, boolean confirmed) {
        if ((Vars.getBool("ho::cr::schematicBuilt", false) || Vars.getBool("ho::cr::schematicIncomplete", false)) && !confirmed) {
            Text.send(player, "&cA prior schematic paste exists or was interrupted. Inspect the world and use /assessment controlroom build schem confirm to retry.");
            return;
        }
        String file = Vars.getString("bcfg::controlroom::schem", "control_room_bliss_not_the_best.schem");
        try { com.blissmp.features.gems.AwakeningSchematic.checkAvailable(file); }
        catch (java.io.IOException ex) {
            Text.send(player, "&cCannot start paste: " + ex.getMessage());
            Text.send(player, "&7No paste was attempted; add the file or enable WorldEdit/FAWE and retry.");
            return;
        }
        loadWorld();
        World w = hoWorld();
        if (w == null) { Text.send(player, "&cThe Control Room world could not be loaded."); return; }
        Text.send(player, "&ePasting " + file + " into " + WORLD_NAME + "; existing blocks can be overwritten.");
        Vars.set("ho::cr::schematicIncomplete", true);
        try {
            String bounds = com.blissmp.features.gems.AwakeningSchematic.pasteCentered(w, file);
            Vars.set("ho::cr::schematicBuilt", true);
            Vars.delete("ho::cr::schematicIncomplete");
            Vars.set("ho::cr::schematicBounds", bounds);
            Vars.set("ho::cr::builtWorld", WORLD_NAME);
            // Preserve existing configured stations and manual arrivals.
            if (Vars.getLocation("ho::cr::arrival") == null) {
                for (int y = Math.min(250, w.getMaxHeight() - 2); y > Math.max(20, w.getMinHeight()); y--) {
                    if (w.getBlockAt(0, y - 1, 0).getType().isSolid()
                            && w.getBlockAt(0, y, 0).isPassable() && w.getBlockAt(0, y + 1, 0).isPassable()) {
                        Vars.set("ho::cr::arrival", new Location(w, .5, y, .5));
                        break;
                    }
                }
            }
            if (Vars.getLocation("ho::cr::armor") == null) Vars.set("ho::cr::armor", new Location(w, -.5, 92, 6.5, -90, 0));
            if (Vars.getLocation("ho::cr::border") == null) Vars.set("ho::cr::border", new Location(w, -.5, 87, 7.5));
            if (Vars.getLocation("ho::cr::enchants") == null) Vars.set("ho::cr::enchants", new Location(w, -.5, 83, 6.5, -90, 0));
            Bukkit.getScheduler().runTaskLater(plugin, this::rebuildAll, 20L);
            Text.send(player, "&aControl Room schematic pasted. Check station and arrival locations before teleporting.");
        } catch (Exception ex) {
            Text.send(player, "&cPaste failed: " + (ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage()));
            Text.send(player, "&eThe world may be partially changed. Inspect it before a confirmed retry.");
            plugin.getLogger().warning("Control Room schematic paste failed: " + ex);
        }
    }

    // ==================================================================
    // Void return & Kit/Rule enforcement
    // ==================================================================

    private void voidCheckTick() {
        World w = hoWorld();
        if (w == null) {
            return;
        }
        for (Player p : w.getPlayers()) {
            if (p.getLocation().getY() < -100.0) {
                voidReturn(p);
            }
        }
    }

    private static void voidReturn(Player p) {
        Location to = pedestalCentre();
        if (to == null) {
            World main = Bukkit.getWorld("world");
            if (main == null) {
                for (World candidate : Bukkit.getWorlds()) {
                    if (candidate.getEnvironment() == World.Environment.NORMAL) {
                        main = candidate;
                        break;
                    }
                }
            }
            if (main == null && !Bukkit.getWorlds().isEmpty()) {
                main = Bukkit.getWorlds().get(0);
            }
            if (main != null) {
                to = main.getSpawnLocation();
            }
        }
        if (to == null) {
            return;
        }
        p.setFallDistance(0f);
        p.teleport(to);
        p.setFallDistance(0f);
        p.getWorld().playSound(p.getLocation(), "entity.enderman.teleport", 1.0f, 0.7f);
        p.sendActionBar(Text.mm("&7You fell out of the Control Room and were returned to the Pedestal."));
    }

    private static Location pedestalCentre() {
        Location ped = Vars.getLocation("PedestalLoc");
        if (ped == null || ped.getWorld() == null) {
            return null;
        }
        return new Location(ped.getWorld(), Math.floor(ped.getX()) + 0.5,
                ped.getY() + 1.05, Math.floor(ped.getZ()) + 0.5);
    }

    private void enforceAllTick() {
        boolean windCapped = "CAPPED".equals(Vars.get("ho::kit::wind"));
        for (Player p : Bukkit.getOnlinePlayers()) {
            enforceArmor(p);
            enforceEnchants(p);
            if (windCapped) {
                enforceWind(p);
            }
            enforcePearls(p);
            enforceTotems(p);
        }
    }

    private static String kitArmorKey(String lower) {
        if (lower.contains("diamond_helmet") || lower.contains("diamond_chestplate")
                || lower.contains("diamond_leggings") || lower.contains("diamond_boots")) {
            return "DIAMOND";
        }
        if (lower.contains("netherite_helmet") || lower.contains("netherite_chestplate")
                || lower.contains("netherite_leggings") || lower.contains("netherite_boots")) {
            return "NETHERITE";
        }
        if (lower.contains("turtle_helmet")) {
            return "TURTLE";
        }
        return "";
    }

    private static String kitArmorName(String k) {
        return switch (k) {
            case "DIAMOND" -> "Diamond";
            case "NETHERITE" -> "Netherite";
            default -> "Turtle Shell";
        };
    }

    private static int tierIndex(String tier) {
        int i = ARMOR_TIERS.indexOf(tier);
        return i >= 0 ? i + 1 : -1;
    }

    private static String pieceOf(String matName) {
        for (String p : ARMOR_PIECES) {
            if (matName.contains(p)) {
                return p;
            }
        }
        return "";
    }

    private static String tierOf(String matName) {
        for (String t : ARMOR_TIERS) {
            if (matName.startsWith(t)) {
                return t;
            }
        }
        return "";
    }

    private static void enforceArmor(Player p) {
        ItemStack[] armor = {
                p.getInventory().getHelmet(),
                p.getInventory().getChestplate(),
                p.getInventory().getLeggings(),
                p.getInventory().getBoots()
        };
        for (int idx = 0; idx < 4; idx++) {
            ItemStack it = armor[idx];
            if (it == null || it.getType().isAir()) {
                continue;
            }
            String upper = it.getType().name();
            String lower = upper.toLowerCase(Locale.ROOT);
            String msg = "";
            String k = kitArmorKey(lower);
            if (!k.isEmpty() && !Boolean.TRUE.equals(Vars.get("ho::kit::armor::" + k))) {
                msg = kitArmorName(k) + " armor is banned by the Honored One.";
            }
            if (msg.isEmpty() && "elytra".equals(lower)
                    && !Boolean.TRUE.equals(Vars.get("ho::kit::elytra"))) {
                msg = "Elytra are banned by the Honored One.";
                p.setGliding(false);
            }
            if (msg.isEmpty()) {
                String tier = tierOf(upper);
                String piece = pieceOf(upper);
                if (!tier.isEmpty() && !piece.isEmpty()) {
                    int ti = tierIndex(tier);
                    int cap = getInt("ho::armorTier::" + piece, 6);
                    if (ti > cap) {
                        String pl = piece.toLowerCase(Locale.ROOT);
                        if (!pl.endsWith("s")) {
                            pl += "s";
                        }
                        msg = pretty(tier.toLowerCase(Locale.ROOT)) + " " + pl
                                + " are above the Honored One's limit ("
                                + pretty(ARMOR_TIERS.get(Math.max(0, cap - 1)).toLowerCase(Locale.ROOT))
                                + ").";
                    }
                }
            }
            if (msg.isEmpty()) {
                continue;
            }
            p.getInventory().addItem(it);
            switch (idx) {
                case 0 -> p.getInventory().setHelmet(null);
                case 1 -> p.getInventory().setChestplate(null);
                case 2 -> p.getInventory().setLeggings(null);
                default -> p.getInventory().setBoots(null);
            }
            Text.send(p, "&c" + msg);
        }
    }

    private static ItemStack armorCapped(String piece) {
        ItemStack it = armorMat(tierName(piece), piece);
        if (!it.getType().isAir()) {
            it.addUnsafeEnchantment(Enchantment.PROTECTION, 3);
            it.addUnsafeEnchantment(Enchantment.UNBREAKING, 3);
            it.addUnsafeEnchantment(Enchantment.MENDING, 1);
        }
        return it;
    }

    private static void armorConvertAll() {
        long stamp = now();
        Vars.set("ho::armor::stamp", stamp);
        for (Player p : Bukkit.getOnlinePlayers()) {
            armorConvert(p, stamp);
        }
    }

    private static void armorConvert(Player p, long stamp) {
        Vars.set("ho::armor::seen::" + p.getUniqueId(), stamp);
        int n = 0;
        ItemStack[] armor = {
                p.getInventory().getHelmet(),
                p.getInventory().getChestplate(),
                p.getInventory().getLeggings(),
                p.getInventory().getBoots()
        };
        for (int idx = 0; idx < 4; idx++) {
            ItemStack it = armor[idx];
            if (it == null || it.getType().isAir()) {
                continue;
            }
            String upper = it.getType().name();
            String tier = tierOf(upper);
            String piece = pieceOf(upper);
            if (tier.isEmpty() || piece.isEmpty()) {
                continue;
            }
            if (tierIndex(tier) == getInt("ho::armorTier::" + piece, 6)) {
                continue;
            }
            ItemStack rep = armorCapped(piece);
            switch (idx) {
                case 0 -> p.getInventory().setHelmet(rep);
                case 1 -> p.getInventory().setChestplate(rep);
                case 2 -> p.getInventory().setLeggings(rep);
                default -> p.getInventory().setBoots(rep);
            }
            n++;
        }
        if (n > 0) {
            Text.send(p, "&6✦ &eYour worn armor was set to the Honored One's limit &7(" + n + " piece(s)).");
            p.getWorld().playSound(p.getLocation(), "item.armor.equip_generic", 1.0f, 0.8f);
        }
    }

    private static boolean enchExempt(ItemStack s) {
        Material m = s.getType();
        if (m == Material.OBSIDIAN || m == Material.PRISMARINE_SHARD
                || m == Material.AMETHYST_SHARD || m == Material.PRISMARINE_CRYSTALS) {
            return true;
        }
        if (m == Material.DIAMOND_SWORD && s.hasItemMeta()) {
            ItemMeta meta = s.getItemMeta();
            return Bliss.hasCustomModelData(meta, 14);
        }
        return false;
    }

    private static void enforceEnchants(Player p) {
        if (Boolean.TRUE.equals(Vars.getTemp("-ho::amplifying::" + p.getUniqueId()))) {
            return;
        }
        for (int i = 0; i < 41; i++) {
            ItemStack it = p.getInventory().getItem(i);
            if (it == null || it.getType().isAir()) {
                continue;
            }
            if (it.getEnchantments().isEmpty()
                    && !(it.hasItemMeta() && it.getItemMeta() instanceof EnchantmentStorageMeta)) {
                continue;
            }
            String msg = capStack(it);
            if (!msg.isEmpty()) {
                p.getInventory().setItem(i, it);
                Text.send(p, "&c" + msg);
            }
        }
    }

    private static String capStack(ItemStack s) {
        if (!s.hasItemMeta() || enchExempt(s)) {
            return "";
        }
        ItemMeta meta = s.getItemMeta();
        String msg = "";
        boolean changed = false;
        if (meta instanceof EnchantmentStorageMeta esm) {
            for (Enchantment en : new ArrayList<>(esm.getStoredEnchants().keySet())) {
                String key = en.getKey().getKey();
                int cap = enchCap(key);
                if (cap < 0) {
                    continue;
                }
                int lvl = esm.getStoredEnchantLevel(en);
                if (lvl <= cap) {
                    continue;
                }
                esm.removeStoredEnchant(en);
                if (cap > 0) {
                    esm.addStoredEnchant(en, cap, true);
                }
                changed = true;
                if (msg.isEmpty()) {
                    msg = capMsg(key, cap);
                }
            }
        }
        for (Enchantment en : new ArrayList<>(meta.getEnchants().keySet())) {
            String key = en.getKey().getKey();
            int cap = enchCap(key);
            if (cap < 0) {
                continue;
            }
            int lvl = meta.getEnchantLevel(en);
            if (lvl <= cap) {
                continue;
            }
            meta.removeEnchant(en);
            if (cap > 0) {
                meta.addEnchant(en, cap, true);
            }
            changed = true;
            if (msg.isEmpty()) {
                msg = capMsg(key, cap);
            }
        }
        if (!changed) {
            return "";
        }
        s.setItemMeta(meta);
        return msg;
    }

    private static String capMsg(String key, int cap) {
        if (cap == 0) {
            return pretty(key) + " is banned by the Honored One.";
        }
        return pretty(key) + " is capped at level " + cap + " by the Honored One.";
    }

    private static int countMaterial(Player p, Material mat) {
        int n = 0;
        for (ItemStack it : p.getInventory().getContents()) {
            if (it != null && it.getType() == mat) {
                n += it.getAmount();
            }
        }
        return n;
    }

    private static void removeAmount(Player p, Material mat, int amount) {
        int left = amount;
        for (int i = 0; i < 41 && left > 0; i++) {
            ItemStack it = p.getInventory().getItem(i);
            if (it == null || it.getType() != mat) {
                continue;
            }
            int take = Math.min(left, it.getAmount());
            if (take >= it.getAmount()) {
                p.getInventory().setItem(i, null);
            } else {
                it.setAmount(it.getAmount() - take);
            }
            left -= take;
        }
    }

    private static void enforceTotems(Player p) {
        int lim = getInt("ho::kit::totemLimit", -1);
        if (lim == -1) {
            return;
        }
        int over = countMaterial(p, Material.TOTEM_OF_UNDYING) - lim;
        if (over <= 0) {
            return;
        }
        removeAmount(p, Material.TOTEM_OF_UNDYING, over);
        p.getWorld().dropItemNaturally(p.getLocation(), new ItemStack(Material.TOTEM_OF_UNDYING, over));
        Text.send(p, "&eTotems are limited to &f" + lim + "&e by the Honored One.");
    }

    private static void enforcePearls(Player p) {
        int lim = getInt("ho::kit::pearlLimit", -1);
        if (lim == -1) {
            return;
        }
        int over = countMaterial(p, Material.ENDER_PEARL) - lim;
        if (over <= 0) {
            return;
        }
        removeAmount(p, Material.ENDER_PEARL, over);
        p.getWorld().dropItemNaturally(p.getLocation(), new ItemStack(Material.ENDER_PEARL, over));
        Text.send(p, "&eEnder pearls are limited to &f" + lim + "&e by the Honored One.");
    }

    /** Returns {@code true} only when Honored One explicitly banned or capped Wind Charges. */
    public static boolean isWindChargeDispenseBlocked(Object rule) {
        return "BANNED".equals(rule) || "CAPPED".equals(rule);
    }

    private static void enforceWind(Player p) {
        int n = countMaterial(p, Material.WIND_CHARGE);
        if (n <= 16) {
            return;
        }
        removeAmount(p, Material.WIND_CHARGE, n - 16);
        Text.send(p, "&eWind charges are capped at &f16&e.");
    }

    private static String potionRuleMsg() {
        Object rule = Vars.get("ho::kit::potions");
        if ("NONE".equals(rule)) {
            return "&cPotions are banned by the Honored One.";
        }
        if ("TIER1".equals(rule)) {
            return "&cTier II potions are banned by the Honored One.";
        }
        return "&cThat potion is banned by the Honored One.";
    }

    private static String potionBlockMsg(ItemStack s) {
        if (s == null || !s.hasItemMeta() || !(s.getItemMeta() instanceof PotionMeta meta)) {
            return "";
        }
        PotionType base = meta.getBasePotionType();
        List<PotionEffect> effects = new ArrayList<>();
        if (base != null) {
            effects.addAll(base.getPotionEffects());
        }
        effects.addAll(meta.getCustomEffects());

        if (!Boolean.TRUE.equals(Vars.get("ho::kit::turtleMaster"))) {
            boolean isTurtle = base != null && base.name().contains("TURTLE_MASTER");
            if (!isTurtle) {
                boolean res = false, slow = false;
                for (PotionEffect pe : meta.getCustomEffects()) {
                    String k = pe.getType().getKey().getKey();
                    if ("resistance".equals(k)) {
                        res = true;
                    }
                    if ("slowness".equals(k)) {
                        slow = true;
                    }
                }
                isTurtle = res && slow;
            }
            if (isTurtle) {
                return potionRuleMsg();
            }
        }
        Object rule = Vars.get("ho::kit::potions");
        if ("NONE".equals(rule) && !effects.isEmpty()) {
            return potionRuleMsg();
        }
        if ("TIER1".equals(rule)) {
            for (PotionEffect pe : effects) {
                if (pe.getAmplifier() >= 1) {
                    return potionRuleMsg();
                }
            }
        }
        for (PotionEffect pe : effects) {
            String key = pe.getType().getKey().getKey();
            int cap = potionCap(key);
            if (cap < 0) {
                continue;
            }
            if (cap == 0) {
                return "&c" + pretty(key) + " potions are banned by the Honored One.";
            }
            if (pe.getAmplifier() + 1 > cap) {
                return "&c" + pretty(key) + " is capped at level " + cap + " by the Honored One.";
            }
        }
        return "";
    }

    private void ruleMsg(Player p, String msg) {
        int tick = Bukkit.getCurrentTick();
        Integer last = ruleMsgTick.put(p.getUniqueId(), tick);
        if (last == null || last != tick) {
            Text.send(p, msg);
        }
    }

    // ==================================================================
    // Cinematic VFX (/hofx)
    // ==================================================================

    private static void hoFlash(Location l, int n, double dx, double dy, double dz) {
        l.getWorld().spawnParticle(Particle.FLASH, l, n, dx, dy, dz, 0,
                Color.fromRGB(255, 255, 255), true);
    }

    private void runStreak(Location start, Vector v, boolean gold) {
        Location cur = start.clone();
        Particle.DustOptions dust = new Particle.DustOptions(
                gold ? Color.fromRGB(255, 196, 64) : Color.fromRGB(255, 255, 255), 1.0f);
        int[] step = {0};
        BukkitTask[] holder = new BukkitTask[1];
        holder[0] = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (step[0]++ >= 70 || cur.getWorld() == null) {
                holder[0].cancel();
                return;
            }
            for (int i = 0; i < 2; i++) {
                cur.add(v.getX() * 0.5, v.getY() * 0.5, v.getZ() * 0.5);
                cur.getWorld().spawnParticle(Particle.DUST, cur, 1, 0, 0, 0, 0, dust, true);
            }
        }, 0L, 1L);
    }

    private void runBolt(Location l) {
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        Location start = l.clone().add(rng.nextDouble(-0.5, 0.5) * 7.0,
                11.0 + rng.nextDouble(0, 7.0), rng.nextDouble(-0.5, 0.5) * 7.0);
        Vector dir = Bliss.safeNormalize(new Vector(rng.nextDouble(-0.5, 0.5), -1.0, rng.nextDouble(-0.5, 0.5)));
        Location p = start.clone();
        List<Location> pts = new ArrayList<>();
        for (int s = 0; s < 5; s++) {
            Bliss.safeNormalize(dir.add(new Vector(rng.nextDouble(-0.5, 0.5) * 0.6,
                    rng.nextDouble(-0.5, 0.5) * 0.6, rng.nextDouble(-0.5, 0.5) * 0.6)));
            Location next = p.clone().add(dir.clone().multiply(0.5 + rng.nextDouble(0, 0.5)));
            addSegmentPts(pts, p, next);
            p = next;
            if (rng.nextInt(100) < 45) {
                Vector bd = Bliss.safeNormalize(dir.clone().add(new Vector(rng.nextDouble(-0.5, 0.5),
                        rng.nextDouble(-0.5, 0.5), rng.nextDouble(-0.5, 0.5))));
                Location bp = p.clone();
                for (int b = 0; b < 2; b++) {
                    Location bn = bp.clone().add(bd.clone().multiply(0.5 + rng.nextDouble(0, 0.5)));
                    addSegmentPts(pts, bp, bn);
                    bp = bn;
                }
            }
        }
        if (rng.nextInt(100) < 60 && l.getWorld() != null) {
            l.getWorld().playSound(l, "entity.lightning_bolt.thunder", 0.3f, 1.2f);
        }
        int total = pts.size();
        int[] tick = {0};
        BukkitTask[] holder = new BukkitTask[1];
        holder[0] = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            int frame = ++tick[0];
            if (frame > 20 || l.getWorld() == null) {
                holder[0].cancel();
                return;
            }
            int show = frame < 5 ? (int) Math.round(total * (frame / 5.0)) : total;
            for (int i = 0; i < Math.min(show, total); i++) {
                l.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, pts.get(i),
                        4, 0.05, 0.05, 0.05, 0, null, true);
            }
        }, 0L, 1L);
    }

    private static void addSegmentPts(List<Location> pts, Location a, Location b) {
        Vector seg = b.toVector().subtract(a.toVector());
        int n = Math.max(1, (int) Math.round(seg.length() / 0.18));
        Vector step = seg.multiply(1.0 / n);
        Location q = a.clone();
        for (int i = 0; i <= n; i++) {
            pts.add(q.clone());
            q.add(step);
        }
    }

    private void runDestFlash(Location l) {
        int[] tick = {0};
        BukkitTask[] holder = new BukkitTask[1];
        holder[0] = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            int f = ++tick[0];
            if (f > 60 || l.getWorld() == null) {
                holder[0].cancel();
                return;
            }
            Location up = l.clone().add(0, 2, 0);
            if (f % 4 == 0) {
                hoFlash(up, 2, 5, 5, 5);
            }
            l.getWorld().spawnParticle(Particle.FIREWORK, up, 120, 8, 6, 8, 0.5, null, true);
            for (int i = 0; i < 21; i++) {
                l.getWorld().spawnParticle(Particle.END_ROD, l.clone().add(0, i * 0.5, 0),
                        0, 0, 0, 0, 0, null, true);
            }
            if (f == 30) {
                l.getWorld().playSound(l, "entity.generic.explode", 8.0f, 0.6f);
            }
        }, 0L, 1L);
    }

    private void runShockRing(Location l, double radius, double thick) {
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        double t1 = rng.nextDouble(0, 180), t2 = rng.nextDouble(0, 360);
        double t3 = rng.nextDouble(0, 180), t4 = rng.nextDouble(0, 360);
        double t5 = rng.nextDouble(0, 180), t6 = rng.nextDouble(0, 360);
        double[] state = {0.4, 0.2 / Math.max(0.05, thick)};
        BukkitTask[] holder = new BukkitTask[1];
        holder[0] = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (state[0] > radius || l.getWorld() == null) {
                holder[0].cancel();
                return;
            }
            drawTiltRing(l, state[0], t1, t2);
            drawTiltRing(l, state[0], t3, t4);
            drawTiltRing(l, state[0], t5, t6);
            state[1] += 0.12 / Math.max(0.05, thick);
            state[0] += state[1];
        }, 0L, 1L);
    }

    private static void drawTiltRing(Location l, double r, double tiltDeg, double spinDeg) {
        int n = Math.min(220, Math.max(12, (int) Math.floor(360.0 * r / 0.2 / 57.2958)));
        double ct = Math.cos(Math.toRadians(tiltDeg));
        double st = Math.sin(Math.toRadians(tiltDeg));
        double cs = Math.cos(Math.toRadians(spinDeg));
        double ss = Math.sin(Math.toRadians(spinDeg));
        Particle.DustOptions gold = new Particle.DustOptions(Color.fromRGB(255, 196, 64), 1.0f);
        Particle.DustOptions white = new Particle.DustOptions(Color.fromRGB(255, 255, 255), 1.0f);
        World w = l.getWorld();
        for (int i = 0; i < n; i++) {
            double rad = Math.toRadians(360.0 * i / n);
            double x0 = Math.cos(rad) * r;
            double z0 = Math.sin(rad) * r;
            double y1 = -z0 * st;
            double z1 = z0 * ct;
            double x2 = x0 * cs - z1 * ss;
            double z2 = x0 * ss + z1 * cs;
            w.spawnParticle(Particle.DUST, l.getX() + x2, l.getY() + y1, l.getZ() + z2,
                    1, 0, 0, 0, 0, (i % 2 == 0) ? gold : white, true);
        }
    }

    private void runBlindOne(Location l) {
        int[] tick = {0};
        BukkitTask[] holder = new BukkitTask[1];
        holder[0] = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            int f = ++tick[0];
            if (f > 60 || l.getWorld() == null) {
                holder[0].cancel();
                return;
            }
            if (f % 4 == 0) {
                hoFlash(l.clone().add(0, 2, 0), 2, 5, 5, 5);
            }
            if (f == 30) {
                l.getWorld().playSound(l, "entity.generic.explode", 8.0f, 0.6f);
            }
        }, 0L, 1L);
    }

    // ==================================================================
    // Shared Control Room subcommand dispatcher (used by /assessment & /blissdev)
    // ==================================================================

    void handleControlRoom(Player p, String a2, String a3, String a4,
                           String a5, String a6, String a7) {
        Map<String, String> labels = Map.of(
                "enchants", "Enchantment holograms",
                "potions", "Potion holograms",
                "border", "World Border dial",
                "abilities", "Gem Abilities",
                "armor", "Armor Limit");

        switch (a2) {
            case "set", "spawn" -> {
                if ("spawn".equals(a2) && !"set".equals(a3)) {
                    spotStatus("arrival", "Control Room spawn", p);
                    return;
                }
                Vars.set("ho::cr::arrival", p.getLocation());
                Text.send(p, "&aControl Room arrival point set to your location &7(&f"
                        + p.getWorld().getName() + "&7).");
            }
            case "clear" -> {
                Vars.delete("ho::cr::arrival");
                Text.send(p, "&eControl Room location cleared.");
            }
            case "tp", "teleport" -> {
                loadWorld();
                World w = hoWorld();
                repairControlRoomLocations(w);
                Location l = bindWorldIfMissing(Vars.getLocation("ho::cr::arrival"), w);
                if (l == null || l.getWorld() == null) {
                    Text.send(p, "&cThe Control Room location is not set &7(&f/blissdev assessment controlroom set&7).");
                    return;
                }
                p.teleport(l);
                Text.send(p, "&aTeleported to the Control Room &7(&f" + l.getWorld().getName() + "&7).");
            }
            case "dimension", "world" -> {
                loadWorld();
                World w = hoWorld();
                if (w == null) {
                    Text.send(p, "&cCould not load the &f" + WORLD_NAME + " &cdimension.");
                    return;
                }
                repairControlRoomLocations(w);
                Location to = bindWorldIfMissing(Vars.getLocation("ho::cr::arrival"), w);
                if (to == null || to.getWorld() == null) {
                    to = new Location(w, 0.5, 73, 0.5);
                    Vars.set("ho::cr::arrival", to);
                }
                if (to.clone().subtract(0, 1, 0).getBlock().getType().isAir()) {
                    String src = buildRoom();
                    Text.send(p, "&aBuilt Control Room (&f" + src + "&a) before teleporting.");
                }
                p.teleport(to);
                Text.send(p, "&aTeleported into the &f" + WORLD_NAME + " &adimension.");
            }
            case "anchor" -> {
                World w = p.getWorld();
                double cx = Math.floor(p.getLocation().getX()) + 0.5;
                double cy = Math.floor(p.getLocation().getY());
                double cz = Math.floor(p.getLocation().getZ()) + 0.5;
                Vars.set("ho::cr::arrival", new Location(w, cx, cy, cz, 0f, 0f));
                Vars.set("ho::cr::enchants", new Location(w, cx, cy, cz - 21, 0f, 0f));
                Vars.set("ho::cr::potions", new Location(w, cx, cy, cz + 21, 180f, 0f));
                Vars.set("ho::cr::border", new Location(w, cx + 21, cy, cz, 90f, 0f));
                Vars.set("ho::cr::armor", new Location(w, cx - 21, cy, cz, -90f, 0f));
                Vars.set("ho::cr::abilities", new Location(w, cx + 15, cy, cz - 15, 45f, 0f));
                rebuildAll();
                Text.send(p, "&aStations anchored: arrival here, enchants 21N, potions 21S, border 21E, armor 21W, abilities 15NE.");
            }
            case "schem", "schematic" -> {
                if (a3.isEmpty()) {
                    Text.send(p, "&7Control Room schematic: &f" + Vars.getString("bcfg::controlroom::schem", "control_room_bliss_not_the_best.schem"));
                } else if (!com.blissmp.features.gems.AwakeningSchematic.validFileName(a3)) {
                    Text.send(p, "&cUse a plain schematic filename.");
                } else {
                    Vars.set("bcfg::controlroom::schem", a3);
                    Text.send(p, "&aSchematic set. Run /assessment controlroom build schem to paste it.");
                }
            }
            case "build" -> {
                if ("schem".equalsIgnoreCase(a3) || "schematic".equalsIgnoreCase(a3)) {
                    pasteSchematic(p, "confirm".equalsIgnoreCase(a4));
                } else if (!a3.isEmpty()) {
                    Text.send(p, "&cUse /assessment controlroom build [schem [confirm]].");
                } else {
                    String src = buildRoom();
                    Text.send(p, "&aControl Room built in &f" + WORLD_NAME + " &7(&f" + src + "&7).");
                }
            }
            case "sky" -> {
                if ("clear".equals(a3) || "off".equals(a3) || "kill".equals(a3)) {
                    Vars.set("ho::cr::skyOff", true);
                    hoKill("BlissCRSky");
                    Text.send(p, "&eControl Room skybox removed.");
                } else if ("build".equals(a3) || "on".equals(a3)) {
                    Vars.delete("ho::cr::skyOff");
                    skyBuild();
                    Text.send(p, "&aControl Room skybox built.");
                } else {
                    String s = isStanding("BlissCRSky") ? "&aup" : "&cdown";
                    if (Boolean.TRUE.equals(Vars.get("ho::cr::skyOff"))) {
                        s += " &7(disabled)";
                    }
                    Text.send(p, "&7Control Room skybox: " + s + " &8-- &f/blissdev assessment controlroom sky <build|clear>");
                }
            }
            case "enchants", "enchant", "potions", "potion", "border", "abilities", "gems" -> {
                String key = switch (a2) {
                    case "enchant" -> "enchants";
                    case "potion" -> "potions";
                    case "gems" -> "abilities";
                    default -> a2;
                };
                if ("set".equals(a3)) {
                    spotSet(key, p);
                    Text.send(p, "&a" + labels.get(key) + " placed here.");
                } else if ("clear".equals(a3)) {
                    spotClear(key);
                    Text.send(p, "&e" + labels.get(key) + " cleared.");
                } else {
                    spotStatus(key, labels.get(key), p);
                }
            }
            case "armor", "armour" -> {
                if ("shield".equals(a3) && "offset".equals(a4)) {
                    if ("reset".equals(a5)) {
                        Vars.delete("ho::cr::shieldOff::*");
                        armorBuild();
                        Text.send(p, "&eShield offset reset to default.");
                    } else if (!a7.isEmpty()) {
                        Double x = parseDouble(a5), y = parseDouble(a6), z = parseDouble(a7);
                        if (x == null || y == null || z == null) {
                            Text.send(p, "&cUsage: /assessment controlroom armor shield offset <x> <y> <z>");
                            return;
                        }
                        Vars.set("ho::cr::shieldOff::x", x);
                        Vars.set("ho::cr::shieldOff::y", y);
                        Vars.set("ho::cr::shieldOff::z", z);
                        armorBuild();
                        Text.send(p, "&aShield offset set to &f" + shieldOffset() + "&a.");
                    } else {
                        Text.send(p, "&7Shield offset: &f" + shieldOffset()
                                + " &8-- &f/blissdev assessment controlroom armor shield offset <x> <y> <z>|reset");
                    }
                    return;
                }
                if ("shield".equals(a3) && "flip".equals(a4)) {
                    if (Boolean.TRUE.equals(Vars.get("ho::cr::shieldFlip"))) {
                        Vars.delete("ho::cr::shieldFlip");
                    } else {
                        Vars.set("ho::cr::shieldFlip", true);
                    }
                    armorBuild();
                    Text.send(p, "&aShield turned around.");
                    return;
                }
                if (Set.of("web", "elytra", "stand", "godapple", "villager",
                        "shield", "pearllimit", "pearlcooldown", "totemlimit").contains(a3)) {
                    if ("set".equals(a4)) {
                        Vars.set("ho::cr::armorPart::" + a3, p.getLocation());
                        armorBuild();
                        Text.send(p, "&aArmor Limit part &f" + a3 + " &amoved to your position.");
                    } else if ("clear".equals(a4)) {
                        Vars.delete("ho::cr::armorPart::" + a3);
                        armorBuild();
                        Text.send(p, "&ePart &f" + a3 + " &eback on the arc.");
                    } else {
                        Location pl = Vars.getLocation("ho::cr::armorPart::" + a3);
                        if (pl != null) {
                            Text.send(p, "&7Part &f" + a3 + "&7: &f" + fix1(pl.getX())
                                    + ", " + fix1(pl.getY()) + ", " + fix1(pl.getZ()));
                        } else {
                            Text.send(p, "&7Part &f" + a3 + " &7sits on the arc.");
                        }
                    }
                    return;
                }
                if ("set".equals(a3)) {
                    spotSet("armor", p);
                    Text.send(p, "&aArmor Limit centrepiece placed here.");
                } else if ("clear".equals(a3)) {
                    spotClear("armor");
                    Text.send(p, "&eArmor Limit centrepiece cleared.");
                } else {
                    spotStatus("armor", "Armor Limit", p);
                }
            }
            default -> {
                spotStatus("arrival", "Control Room", p);
                for (String k : List.of("enchants", "potions", "armor", "abilities", "border")) {
                    spotStatus(k, labels.get(k), p);
                }
                Text.send(p, "&eEnchantment and potion station caps are stored only; they are not enforced.");
            }
        }
    }

    // ==================================================================
    // Event listener
    // ==================================================================

    private final class ControlRoomListener implements Listener {

        @EventHandler
        public void onJoin(PlayerJoinEvent event) {
            Player p = event.getPlayer();
            if (isHonored(p)) {
                teamAdd(p.getName());
            }
            if (p.getWorld().equals(hoWorld())) {
                ensureStations();
            }
            Object stampObj = Vars.get("ho::armor::stamp");
            if (stampObj instanceof Number stamp) {
                Object seen = Vars.get("ho::armor::seen::" + p.getUniqueId());
                if (!(seen instanceof Number sn) || sn.longValue() != stamp.longValue()) {
                    armorConvert(p, stamp.longValue());
                }
            }
        }

        @EventHandler
        public void onQuit(PlayerQuitEvent event) {
            UUID uid = event.getPlayer().getUniqueId();
            ruleMsgTick.remove(uid);
            windLastMs.remove(uid);
        }

        @EventHandler
        public void onWorldChange(PlayerChangedWorldEvent event) {
            if (event.getPlayer().getWorld().equals(hoWorld())) {
                ensureStations();
            }
        }

        @EventHandler
        public void onDeath(PlayerDeathEvent event) {
            Player victim = event.getEntity();
            if (!isHonored(victim)) {
                return;
            }
            if (!Boolean.TRUE.equals(Vars.getTemp("-ho::lossEnabled"))) {
                return;
            }
            Player killer = victim.getKiller();
            if (killer != null) {
                hoClaim(victim, killer);
            }
        }

        @EventHandler
        public void onToggleGlide(EntityToggleGlideEvent event) {
            if (event.getEntity() instanceof Player p && event.isGliding()
                    && !Boolean.TRUE.equals(Vars.get("ho::kit::elytra"))
                    && p.getGameMode() != GameMode.CREATIVE) {
                event.setCancelled(true);
            }
        }

        @EventHandler
        public void onBlockBreak(BlockBreakEvent event) {
            if (event.getPlayer().getWorld().equals(hoWorld())
                    && event.getPlayer().getGameMode() != GameMode.CREATIVE) {
                event.setCancelled(true);
            }
        }

        @EventHandler
        public void onBlockPlace(BlockPlaceEvent event) {
            Player p = event.getPlayer();
            if (p.getWorld().equals(hoWorld()) && p.getGameMode() != GameMode.CREATIVE) {
                event.setCancelled(true);
                return;
            }
            if (event.getBlockPlaced().getType() == Material.COBWEB
                    && !Boolean.TRUE.equals(Vars.get("ho::kit::cobwebs"))) {
                event.setCancelled(true);
                Text.send(p, "&cCobwebs are banned by the Honored One.");
            }
        }

        @EventHandler
        public void onDamage(EntityDamageEvent event) {
            if (event.getEntity().getWorld().equals(hoWorld())) {
                event.setCancelled(true);
            }
        }

        @EventHandler
        public void onDrop(PlayerDropItemEvent event) {
            if (event.getPlayer().getWorld().equals(hoWorld())
                    && event.getPlayer().getGameMode() != GameMode.CREATIVE) {
                event.setCancelled(true);
            }
        }

        @EventHandler
        public void onConsume(PlayerItemConsumeEvent event) {
            ItemStack item = event.getItem();
            Player p = event.getPlayer();
            if (item.getType() == Material.ENCHANTED_GOLDEN_APPLE
                    && !Boolean.TRUE.equals(Vars.get("ho::kit::godApples"))) {
                event.setCancelled(true);
                Text.send(p, "&cGod apples are banned by the Honored One.");
                return;
            }
            if (item.getType() == Material.POTION) {
                String msg = potionBlockMsg(item);
                if (!msg.isEmpty()) {
                    event.setCancelled(true);
                    Text.send(p, msg);
                }
            }
        }

        @EventHandler
        public void onInteract(PlayerInteractEvent event) {
            Action act = event.getAction();
            if (act != Action.RIGHT_CLICK_AIR && act != Action.RIGHT_CLICK_BLOCK) {
                return;
            }
            Player p = event.getPlayer();
            if (event.getClickedBlock() != null
                    && p.getWorld().equals(hoWorld())
                    && p.getGameMode() != GameMode.CREATIVE) {
                event.setCancelled(true);
                return;
            }
            ItemStack it = event.getItem();
            if (it == null || it.getType().isAir()) {
                return;
            }
            Material m = it.getType();
            if (m == Material.SPLASH_POTION || m == Material.LINGERING_POTION) {
                String msg = potionBlockMsg(it);
                if (!msg.isEmpty()) {
                    event.setCancelled(true);
                    ruleMsg(p, msg);
                }
                return;
            }
            if (m == Material.SHIELD && !Boolean.TRUE.equals(Vars.get("ho::kit::shield"))) {
                event.setCancelled(true);
                ruleMsg(p, "&cShields are banned by the Honored One.");
                return;
            }
            if (m == Material.WIND_CHARGE) {
                Object rule = Vars.get("ho::kit::wind");
                if ("BANNED".equals(rule)) {
                    event.setCancelled(true);
                    ruleMsg(p, "&cWind charges are banned by the Honored One.");
                } else if ("CAPPED".equals(rule)) {
                    Long last = windLastMs.get(p.getUniqueId());
                    long t = now();
                    if (last != null && (t - last) < 3000L) {
                        event.setCancelled(true);
                        long left = (long) Math.ceil((3000L - (t - last)) / 1000.0);
                        ruleMsg(p, "&eWind charge on cooldown for &f" + left + "s&e.");
                        return;
                    }
                    windLastMs.put(p.getUniqueId(), t);
                }
            }
        }

        @EventHandler
        public void onInventoryOpen(InventoryOpenEvent event) {
            if (Boolean.TRUE.equals(Vars.get("ho::kit::villagers"))) {
                return;
            }
            if (!(event.getInventory() instanceof MerchantInventory mi)) {
                return;
            }
            if (!(mi.getMerchant() instanceof Villager v)) {
                return;
            }
            if (isEventVillager(v)) {
                return;
            }
            event.setCancelled(true);
        }

        @EventHandler
        public void onProjectileLaunch(ProjectileLaunchEvent event) {
            if (event.getEntity() instanceof EnderPearl pearl) {
                if (pearl.getShooter() instanceof Player p) {
                    double mult = asDouble(Vars.get("ho::kit::pearlMult"), 1.0);
                    if (mult != 1.0) {
                        int ticks = (int) Math.round(20.0 * mult);
                        Bukkit.getScheduler().runTaskLater(plugin,
                                () -> p.setCooldown(Material.ENDER_PEARL, ticks), 1L);
                    }
                }
                return;
            }
            if (event.getEntity() instanceof Arrow arrow) {
                PotionType base = arrow.getBasePotionType();
                List<PotionEffect> effects = new ArrayList<>();
                if (base != null) {
                    effects.addAll(base.getPotionEffects());
                }
                effects.addAll(arrow.getCustomEffects());
                if (effects.isEmpty()) {
                    return;
                }
                String msg = "";
                if (!Boolean.TRUE.equals(Vars.get("ho::kit::turtleMaster"))
                        && base != null && base.name().contains("TURTLE_MASTER")) {
                    msg = potionRuleMsg();
                }
                if (msg.isEmpty()) {
                    Object rule = Vars.get("ho::kit::potions");
                    if ("NONE".equals(rule)) {
                        msg = potionRuleMsg();
                    } else if ("TIER1".equals(rule)) {
                        for (PotionEffect pe : effects) {
                            if (pe.getAmplifier() >= 1) {
                                msg = potionRuleMsg();
                                break;
                            }
                        }
                    }
                }
                if (msg.isEmpty()) {
                    for (PotionEffect pe : effects) {
                        String key = pe.getType().getKey().getKey();
                        int cap = potionCap(key);
                        if (cap < 0) {
                            continue;
                        }
                        if (cap == 0) {
                            msg = "&c" + pretty(key) + " potions are banned by the Honored One.";
                            break;
                        }
                        if (pe.getAmplifier() + 1 > cap) {
                            msg = "&c" + pretty(key) + " is capped at level " + cap + " by the Honored One.";
                            break;
                        }
                    }
                }
                if (!msg.isEmpty()) {
                    event.setCancelled(true);
                    if (arrow.getShooter() instanceof Player p) {
                        Text.send(p, msg);
                    }
                }
            }
        }

        @EventHandler
        public void onPickup(EntityPickupItemEvent event) {
            if (!(event.getEntity() instanceof Player p)) {
                return;
            }
            Material m = event.getItem().getItemStack().getType();
            if (m == Material.ENDER_PEARL) {
                int lim = getInt("ho::kit::pearlLimit", -1);
                if (lim != -1 && countMaterial(p, Material.ENDER_PEARL) >= lim) {
                    event.setCancelled(true);
                }
            } else if (m == Material.TOTEM_OF_UNDYING) {
                int lim = getInt("ho::kit::totemLimit", -1);
                if (lim != -1 && countMaterial(p, Material.TOTEM_OF_UNDYING) >= lim) {
                    event.setCancelled(true);
                }
            }
        }

        @EventHandler
        public void onEnchant(EnchantItemEvent event) {
            Map<Enchantment, Integer> toAdd = event.getEnchantsToAdd();
            for (Enchantment en : new ArrayList<>(toAdd.keySet())) {
                String key = en.getKey().getKey();
                int cap = enchCap(key);
                if (cap < 0) {
                    continue;
                }
                int lvl = toAdd.get(en);
                if (lvl <= cap) {
                    continue;
                }
                if (cap == 0) {
                    toAdd.remove(en);
                } else {
                    toAdd.put(en, cap);
                }
                Text.send(event.getEnchanter(), "&c" + capMsg(key, cap));
            }
            if (toAdd.isEmpty()) {
                event.setCancelled(true);
            }
        }

        @EventHandler
        public void onAnvil(PrepareAnvilEvent event) {
            ItemStack r = event.getResult();
            if (r == null || r.getType().isAir()) {
                return;
            }
            ItemStack copy = r.clone();
            if (!capStack(copy).isEmpty()) {
                event.setResult(copy);
            }
        }

        @EventHandler
        public void onDispense(BlockDispenseEvent event) {
            Material m = event.getItem().getType();
            if (m == Material.SPLASH_POTION || m == Material.LINGERING_POTION) {
                if (!potionBlockMsg(event.getItem()).isEmpty()) {
                    event.setCancelled(true);
                }
            } else if (m == Material.WIND_CHARGE
                    && isWindChargeDispenseBlocked(Vars.get("ho::kit::wind"))) {
                event.setCancelled(true);
            }
        }

        @EventHandler
        public void onInteractEntity(PlayerInteractEntityEvent event) {
            Entity e = event.getRightClicked();
            Player p = event.getPlayer();
            Set<String> tags = e.getScoreboardTags();

            if (e instanceof Villager v && !Boolean.TRUE.equals(Vars.get("ho::kit::villagers"))
                    && !isEventVillager(v) && !tags.contains("BlissArmorLimit")) {
                event.setCancelled(true);
                if (event.getHand() == EquipmentSlot.HAND) {
                    Text.send(p, "&cVillager trading is banned by the Honored One.");
                }
                return;
            }

            if (tags.contains("BlissEnchantLimit")) {
                event.setCancelled(true);
                if (event.getHand() != EquipmentSlot.HAND) {
                    return;
                }
                if (!tags.contains("BlissEnchantLimitUp") && !tags.contains("BlissEnchantLimitDown")) {
                    e.getWorld().playSound(e.getLocation(), "block.enchantment_table.use", 1.4f, 1.0f);
                }
                if (tags.contains("BlissEnchantLimitRoot")) {
                    if (enchEditing == null) {
                        if (enchOpen) {
                            enchCollapse();
                        } else {
                            Text.send(p, ControlRoomLimitStatus.openNotice(ControlRoomLimitStatus.Kind.ENCHANTMENT));
                            enchExpand();
                        }
                    }
                } else if (tags.contains("BlissEnchantLimitPick")) {
                    openEnchEditor(hoData(e));
                } else if (tags.contains("BlissEnchantLimitUp")) {
                    enchAdjust(1);
                } else if (tags.contains("BlissEnchantLimitDown")) {
                    enchAdjust(-1);
                } else if (tags.contains("BlissEnchantLimitSave")) {
                    enchSave(p);
                }
                return;
            }

            if (tags.contains("BlissPotionLimit")) {
                event.setCancelled(true);
                if (event.getHand() != EquipmentSlot.HAND) {
                    return;
                }
                if (!tags.contains("BlissPotionLimitUp") && !tags.contains("BlissPotionLimitDown")) {
                    e.getWorld().playSound(e.getLocation(), "block.brewing_stand.brew", 1.4f, 1.0f);
                }
                if (tags.contains("BlissPotionLimitRoot")) {
                    if (potionEditing == null) {
                        if (potionOpen) {
                            potionCollapse();
                        } else {
                            Text.send(p, ControlRoomLimitStatus.openNotice(ControlRoomLimitStatus.Kind.POTION));
                            potionExpand();
                        }
                    }
                } else if (tags.contains("BlissPotionLimitPick")) {
                    openPotionEditor(hoData(e));
                } else if (tags.contains("BlissPotionLimitUp")) {
                    potionAdjust(1);
                } else if (tags.contains("BlissPotionLimitDown")) {
                    potionAdjust(-1);
                } else if (tags.contains("BlissPotionLimitSave")) {
                    potionSave(p);
                }
                return;
            }

            if (tags.contains("BlissArmorLimit")) {
                event.setCancelled(true);
                if (event.getHand() != EquipmentSlot.HAND) {
                    return;
                }
                String k = hoData(e);
                if (tags.contains("BlissArmorLimitModUp") || tags.contains("BlissArmorLimitModDown")) {
                    int d = tags.contains("BlissArmorLimitModDown") ? -1 : 1;
                    if ("PEARL_COOLDOWN".equals(k)) {
                        double cur = asDouble(Vars.get("ho::kit::pearlMult"), 1.0);
                        double next = Math.max(0.0, Math.min(4.0, Math.round((cur + d * 0.25) * 4.0) / 4.0));
                        Vars.set("ho::kit::pearlMult", next);
                    } else if ("TOTEM_LIMIT".equals(k)) {
                        totemLimitStep(d);
                    } else {
                        pearlLimitStep(d);
                    }
                    TextDisplay td = armorDialTexts.get(k);
                    if (td != null && !td.isDead()) {
                        td.text(Text.mm(GOLD + "&l" + dialText(k)));
                    }
                    e.getWorld().playSound(e.getLocation(), "block.note_block.hat",
                            1.2f, d > 0 ? 1.6f : 0.8f);
                } else if (tags.contains("BlissArmorLimitOn") || tags.contains("BlissArmorLimitOff")) {
                    boolean on = tags.contains("BlissArmorLimitOn");
                    Vars.set("ho::kit::" + toggleKey(k), on);
                    TextDisplay td = armorToggleTexts.get(k);
                    if (td != null && !td.isDead()) {
                        td.text(Text.mm(toggleLine(k)));
                    }
                    e.getWorld().playSound(e.getLocation(), "block.note_block.pling",
                            1.2f, on ? 1.5f : 0.7f);
                } else if (tags.contains("BlissArmorLimitUp") || tags.contains("BlissArmorLimitDown")) {
                    int d = tags.contains("BlissArmorLimitDown") ? -1 : 1;
                    int next = Math.max(1, Math.min(6, getInt("ho::armorTier::" + k, 6) + d));
                    Vars.set("ho::armorTier::" + k, next);
                    armorDress();
                    armorConvertAll();
                    String tn = ARMOR_TIERS.get(next - 1);
                    p.sendActionBar(Text.mm("&7" + pretty(k.toLowerCase(Locale.ROOT))
                            + ": &e" + pretty(tn.toLowerCase(Locale.ROOT))));
                    String snd = switch (tn) {
                        case "GOLDEN" -> "item.armor.equip_gold";
                        case "CHAINMAIL" -> "item.armor.equip_chain";
                        default -> "item.armor.equip_" + tn.toLowerCase(Locale.ROOT);
                    };
                    e.getWorld().playSound(e.getLocation(), snd, 1.0f, 1.0f);
                }
                return;
            }

            if (tags.contains("BlissGemLimit")) {
                event.setCancelled(true);
                if (event.getHand() != EquipmentSlot.HAND) {
                    return;
                }
                if (!tags.contains("BlissGemLimitUp") && !tags.contains("BlissGemLimitDown")) {
                    e.getWorld().playSound(e.getLocation(), "block.amethyst_block.chime", 1.4f, 1.0f);
                }
                if (tags.contains("BlissGemLimitRoot")) {
                    if (gemEditing == null) {
                        if (gemOpen) {
                            gemCollapse();
                        } else {
                            gemExpand();
                        }
                    }
                } else if (tags.contains("BlissGemLimitPick")) {
                    openGemEditor(hoData(e));
                } else if (tags.contains("BlissGemLimitUp")) {
                    gemAdjust(1);
                } else if (tags.contains("BlissGemLimitDown")) {
                    gemAdjust(-1);
                } else if (tags.contains("BlissGemLimitBan")) {
                    gemSetBan(true);
                } else if (tags.contains("BlissGemLimitAllow")) {
                    gemSetBan(false);
                } else if (tags.contains("BlissGemLimitSave")) {
                    gemSave(p);
                }
                return;
            }

            if (tags.contains("BlissWorldBorder")) {
                event.setCancelled(true);
                if (event.getHand() != EquipmentSlot.HAND) {
                    return;
                }
                if (!tags.contains("BlissWorldBorderUp") && !tags.contains("BlissWorldBorderDown")) {
                    return;
                }
                int d = tags.contains("BlissWorldBorderDown") ? -1 : 1;
                boolean changed = borderStep(d);
                float pitch = !changed ? 0.6f : (d > 0 ? 1.6f : 0.8f);
                if (borderText == null || borderText.isDead()) {
                    for (World w : Bukkit.getWorlds()) {
                        for (Entity ent : w.getEntities()) {
                            if (ent instanceof TextDisplay td && td.getScoreboardTags().contains("BlissWorldBorderText")) {
                                borderText = td;
                                break;
                            }
                        }
                    }
                }
                if (borderText != null && !borderText.isDead()) {
                    borderText.text(Text.mm(GOLD + "&l" + borderTextStr()));
                }
                e.getWorld().playSound(e.getLocation(), "block.note_block.hat", 1.2f, pitch);
                return;
            }

            if (p.getWorld().equals(hoWorld()) && p.getGameMode() != GameMode.CREATIVE) {
                event.setCancelled(true);
            }
        }

        private void openEnchEditor(String key) {
            enchCollapse();
            hoKill("BlissEnchantEditor");
            enchEditing = key;
            Enchantment en = getEnch(key);
            int max = en != null ? Math.max(1, en.getMaxLevel()) : 5;
            int cap = enchCap(key);
            enchEditLevel = cap < 0 ? max : cap;
            Location spot = Vars.getLocation("ho::cr::enchants");
            if (spot == null || spot.getWorld() == null) {
                return;
            }
            Location l = spot.clone().add(0, 2.4, 0);
            ItemDisplay book = spawnItemDisplay(l, bookItem(false), 2.1f, "BlissEnchantLimit", true);
            book.addScoreboardTag("BlissEnchantEditor");
            idleAdd("ench", book, "spin");
            TextDisplay lvl = spawnTextDisplay(l.clone().add(0, 1.12, 0),
                    GOLD + "&l" + levelText(enchEditLevel), "BlissEnchantLimit", 1f);
            lvl.addScoreboardTag("BlissEnchantEditor");
            enchLevelText = lvl;
            spawnTextDisplay(l.clone().add(0, -0.7, 0), GOLD + "&l" + pretty(key),
                    "BlissEnchantLimit", 1f).addScoreboardTag("BlissEnchantEditor");
            spawnInteraction(l, 1.96f, "BlissEnchantLimit", "BlissEnchantLimitSave", "")
                    .addScoreboardTag("BlissEnchantEditor");
            Vector f = hoFacing(spot);
            Location up = l.clone().add(f.clone().multiply(1.54));
            Location down = l.clone().add(f.clone().multiply(-1.54));
            spawnTextDisplay(up, "&f", "BlissEnchantLimit", 1.35f).addScoreboardTag("BlissEnchantEditor");
            spawnInteraction(up, 1.0f, "BlissEnchantLimit", "BlissEnchantLimitUp", "").addScoreboardTag("BlissEnchantEditor");
            spawnTextDisplay(down, "&f", "BlissEnchantLimit", 1.35f).addScoreboardTag("BlissEnchantEditor");
            spawnInteraction(down, 1.0f, "BlissEnchantLimit", "BlissEnchantLimitDown", "").addScoreboardTag("BlissEnchantEditor");
        }

        private void openPotionEditor(String key) {
            potionCollapse();
            hoKill("BlissPotionEditor");
            potionEditing = key;
            int cap = potionCap(key);
            potionEditLevel = cap < 0 ? 2 : cap;
            Location spot = Vars.getLocation("ho::cr::potions");
            if (spot == null || spot.getWorld() == null) {
                return;
            }
            Location l = spot.clone().add(0, 2.4, 0);
            PotionEffectType pt = getPotion(key);
            int col = pt != null ? pt.getColor().asRGB() : 0xFFFFFF;
            ItemDisplay b = spawnItemDisplay(l, potionItem(col, false), 1.68f, "BlissPotionLimit", true);
            b.addScoreboardTag("BlissPotionEditor");
            idleAdd("potion", b, "spin");
            spawnTextDisplay(l.clone().add(0, 0.77, 0), GOLD + "&l" + pretty(key),
                    "BlissPotionLimit", 1f).addScoreboardTag("BlissPotionEditor");
            TextDisplay lvl = spawnTextDisplay(l.clone().add(0, 1.12, 0),
                    GOLD + "&l" + levelText(potionEditLevel), "BlissPotionLimit", 1f);
            lvl.addScoreboardTag("BlissPotionEditor");
            potionLevelText = lvl;
            spawnInteraction(l, 1.96f, "BlissPotionLimit", "BlissPotionLimitSave", "")
                    .addScoreboardTag("BlissPotionEditor");
            Vector f = hoFacing(spot);
            Location up = l.clone().add(f.clone().multiply(1.54));
            Location down = l.clone().add(f.clone().multiply(-1.54));
            spawnTextDisplay(up, "&f", "BlissPotionLimit", 1.35f).addScoreboardTag("BlissPotionEditor");
            spawnInteraction(up, 1.0f, "BlissPotionLimit", "BlissPotionLimitUp", "").addScoreboardTag("BlissPotionEditor");
            spawnTextDisplay(down, "&f", "BlissPotionLimit", 1.35f).addScoreboardTag("BlissPotionEditor");
            spawnInteraction(down, 1.0f, "BlissPotionLimit", "BlissPotionLimitDown", "").addScoreboardTag("BlissPotionEditor");
        }

        private void openGemEditor(String key) {
            gemCollapse();
            hoKill("BlissGemEditor");
            gemEditing = key;
            gemEditPct = hoAbilPct(key);
            gemEditBan = Boolean.TRUE.equals(Vars.get("ho::abil::ban::" + key));
            int idx = abilIndex(key);
            Location spot = Vars.getLocation("ho::cr::abilities");
            if (spot == null || spot.getWorld() == null || idx < 0) {
                return;
            }
            Location l = spot.clone().add(0, 2.4, 0);
            ItemDisplay icon = spawnItemDisplay(l, gemIcon(ABIL_GEMS.get(idx)), 2.1f, "BlissGemLimit", true);
            icon.addScoreboardTag("BlissGemEditor");
            idleAdd("gem", icon, "spin");
            spawnTextDisplay(l.clone().add(0, -0.7, 0), GOLD + "&l" + ABIL_NAMES.get(idx),
                    "BlissGemLimit", 1f).addScoreboardTag("BlissGemEditor");
            TextDisplay val = spawnTextDisplay(l.clone().add(0, 1.12, 0),
                    GOLD + "&l" + abilValueText(), "BlissGemLimit", 1f);
            val.addScoreboardTag("BlissGemEditor");
            gemValueText = val;
            spawnInteraction(l, 1.96f, "BlissGemLimit", "BlissGemLimitSave", "")
                    .addScoreboardTag("BlissGemEditor");
            Vector f = hoFacing(spot);
            Vector side = new Vector(-f.getZ(), 0, f.getX());
            Location up = l.clone().add(f.clone().multiply(1.54));
            Location down = l.clone().add(f.clone().multiply(-1.54));
            Location ban = l.clone().add(side.clone().multiply(-1.54));
            Location allow = l.clone().add(side.clone().multiply(1.54));
            spawnTextDisplay(up, "&f", "BlissGemLimit", 1.35f).addScoreboardTag("BlissGemEditor");
            spawnInteraction(up, 1.0f, "BlissGemLimit", "BlissGemLimitUp", "").addScoreboardTag("BlissGemEditor");
            spawnTextDisplay(down, "&f", "BlissGemLimit", 1.35f).addScoreboardTag("BlissGemEditor");
            spawnInteraction(down, 1.0f, "BlissGemLimit", "BlissGemLimitDown", "").addScoreboardTag("BlissGemEditor");
            spawnTextDisplay(ban, "&f", "BlissGemLimit", 1.6f).addScoreboardTag("BlissGemEditor");
            spawnInteraction(ban, 0.6f, "BlissGemLimit", "BlissGemLimitBan", "").addScoreboardTag("BlissGemEditor");
            spawnTextDisplay(allow, "&f", "BlissGemLimit", 1.6f).addScoreboardTag("BlissGemEditor");
            spawnInteraction(allow, 0.6f, "BlissGemLimit", "BlissGemLimitAllow", "").addScoreboardTag("BlissGemEditor");
        }
    }

    private static boolean isEventVillager(Villager v) {
        if (v.getScoreboardTags().contains("BlissEventVillager")) {
            return true;
        }
        String u = v.getUniqueId().toString();
        return Vars.isSet("duke_dennis::" + u)
                || Vars.isSet("darren_watkins::" + u)
                || Vars.isSet("kaicenat::" + u);
    }

    // ==================================================================
    // Commands (/holoss, /hofx, /assessment, /sethonored, /delhonored, /crspawn)
    // ==================================================================

    private final class HolossCommand implements CommandManager.CommandHandler {
        @Override
        public boolean execute(CommandSender sender, String label, String[] args) {
            if (!Bliss.isOpOrAdmin(sender)) {
                Text.send(sender, "&cOnly operators can use this command.");
                return true;
            }
            String a = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "";
            if ("on".equals(a)) {
                Vars.setTemp("-ho::lossEnabled", true);
                Text.send(sender, "&aHonored One can now be lost on death.");
            } else if ("off".equals(a)) {
                Vars.deleteTemp("-ho::lossEnabled");
                Text.send(sender, "&aHonored One is locked. Dying never removes it.");
            } else {
                boolean on = Boolean.TRUE.equals(Vars.getTemp("-ho::lossEnabled"));
                Text.send(sender, "&7Title loss on death: " + (on ? "&aENABLED" : "&cLOCKED"));
            }
            return true;
        }

        @Override
        public List<String> tabComplete(CommandSender sender, String label, String[] args) {
            return args.length == 1 ? filter(args[0], List.of("on", "off")) : List.of();
        }
    }

    private final class HofxCommand implements CommandManager.CommandHandler {
        @Override
        public boolean execute(CommandSender sender, String label, String[] args) {
            if (!Bliss.isOpOrAdmin(sender)) {
                Text.send(sender, "&cOnly operators can use this command.");
                return true;
            }
            if (args.length < 5) {
                Text.send(sender, "&cUsage: &7/hofx <streak|bolt|blindone|destflash|shock> <world> <x> <y> <z> [args...]");
                return true;
            }
            World w = Bukkit.getWorld(args[1]);
            Double x = parseDouble(args[2]), y = parseDouble(args[3]), z = parseDouble(args[4]);
            if (w == null || x == null || y == null || z == null) {
                return true;
            }
            Location l = new Location(w, x, y, z);
            String extra = args.length > 5
                    ? String.join(" ", Arrays.copyOfRange(args, 5, args.length)) : "";
            String[] a = extra.isEmpty() ? new String[0] : extra.split(" ");
            switch (args[0].toLowerCase(Locale.ROOT)) {
                case "streak" -> {
                    if (a.length >= 3) {
                        Double vx = parseDouble(a[0]), vy = parseDouble(a[1]), vz = parseDouble(a[2]);
                        if (vx != null && vy != null && vz != null) {
                            runStreak(l, new Vector(vx, vy, vz), a.length >= 4 && "1".equals(a[3]));
                        }
                    }
                }
                case "bolt" -> runBolt(l);
                case "blindone" -> runBlindOne(l);
                case "destflash" -> runDestFlash(l);
                case "shock" -> {
                    if (a.length >= 2) {
                        Double rad = parseDouble(a[0]), thick = parseDouble(a[1]);
                        if (rad != null && thick != null) {
                            runShockRing(l, rad, thick);
                        }
                    }
                }
                default -> { }
            }
            return true;
        }
    }

    private final class AssessmentCommand implements CommandManager.CommandHandler {
        @Override
        public boolean execute(CommandSender sender, String label, String[] args) {
            if (!Bliss.isOpOrAdmin(sender)) {
                Text.send(sender, "&cOnly operators can use /assessment.");
                return true;
            }
            if (!(sender instanceof Player p)) {
                Text.send(sender, "&cRun /assessment in game.");
                return true;
            }
            String a1 = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "";
            String a2 = args.length > 1 ? args[1] : "";
            String a3 = args.length > 2 ? args[2] : "";
            String a4 = args.length > 3 ? args[3] : "";
            String a5 = args.length > 4 ? args[4] : "";
            String a6 = args.length > 5 ? args[5] : "";
            String a7 = args.length > 6 ? args[6] : "";
            handleAssessment(p, a1, a2, a3, a4, a5, a6, a7);
            return true;
        }

        @Override
        public List<String> tabComplete(CommandSender sender, String label, String[] args) {
            return tabCompleteAssessment(args, 0);
        }
    }

    void handleAssessment(Player p, String a1, String a2, String a3,
                          String a4, String a5, String a6, String a7) {
        if ("honoredone".equals(a1) || "ho".equals(a1)) {
            if ("set".equalsIgnoreCase(a2)) {
                Player t = Bukkit.getPlayer(a3);
                if (t == null) {
                    Text.send(p, "&cPlayer not found / offline.");
                    return;
                }
                hoSet(t, "&6✦ &e" + t.getName() + " &6is now the &e&lHonored One&6.");
                Text.send(p, "&aSet " + t.getName() + " as the Honored One.");
            } else if ("clear".equalsIgnoreCase(a2)) {
                hoClear();
                Text.send(p, "&eHonored One cleared.");
            } else if (!Vars.isSet("ho::uuid")) {
                Text.send(p, "&7There is no Honored One.");
            } else {
                Text.send(p, "&7Honored One: &6" + Vars.get("ho::name")
                        + " &7(&f" + fmtDuration(titleLeft()) + " &7left)");
            }
            return;
        }
        if ("compass".equals(a1)) {
            if ("juggernaut".equalsIgnoreCase(a2) || "player".equalsIgnoreCase(a2)) {
                Player t = !a3.isEmpty() ? Bukkit.getPlayer(a3) : p;
                if (t == null) {
                    t = p;
                }
                t.getInventory().addItem(hoCompass(a2.toLowerCase(Locale.ROOT)));
                Text.send(p, "&aHanded a " + a2 + " compass to &e" + t.getName() + "&a.");
            } else if ("all".equalsIgnoreCase(a2)) {
                int n = 0;
                for (Player pl : Bukkit.getOnlinePlayers()) {
                    if (!isHonored(pl)) {
                        pl.getInventory().addItem(hoCompass("player"));
                        n++;
                    }
                }
                Text.send(p, "&aHanded an Honored One Compass to &e" + n + " &aplayer(s).");
            } else if ("clear".equalsIgnoreCase(a2)) {
                Player t = Bukkit.getPlayer(a3);
                if (t == null) {
                    Text.send(p, "&cPlayer not found / offline.");
                    return;
                }
                int n = 0;
                for (int i = 0; i < 41; i++) {
                    if (isHoCompass(t.getInventory().getItem(i))) {
                        t.getInventory().setItem(i, null);
                        n++;
                    }
                }
                Text.send(p, "&eRemoved &c" + n + " &eHO compass(es) from " + t.getName() + ".");
            } else {
                Text.send(p, "&7/assessment compass <juggernaut|player|all|clear> [player]");
            }
            return;
        }
        if ("controlroom".equals(a1) || "cr".equals(a1)) {
            handleControlRoom(p, a2, a3, a4, a5, a6, a7);
            return;
        }
        Text.send(p, "&6/assessment honoredone <set <player>|clear|status>");
        Text.send(p, "&6/assessment compass <juggernaut|player|all|clear> [player]");
        Text.send(p, "&6/assessment controlroom <set|clear|tp|status|dimension|build|anchor|sky|spawn>");
        Text.send(p, "&6/assessment controlroom <enchants|potions|armor|border|abilities> <set|clear|status>");
    }

    static List<String> tabCompleteAssessment(String[] args, int offset) {
        int len = args.length - offset;
        if (len == 1) {
            return filter(args[offset], List.of("honoredone", "compass", "controlroom"));
        }
        String a1 = args[offset].toLowerCase(Locale.ROOT);
        if (len == 2) {
            return switch (a1) {
                case "honoredone" -> filter(args[offset + 1], List.of("set", "clear", "status"));
                case "compass" -> filter(args[offset + 1], List.of("juggernaut", "player", "all", "clear"));
                case "controlroom" -> filter(args[offset + 1], List.of(
                        "set", "clear", "tp", "status", "dimension", "build", "schem", "anchor",
                        "enchants", "potions", "armor", "border", "abilities", "spawn", "sky"));
                default -> List.of();
            };
        }
        String a2 = args[offset + 1].toLowerCase(Locale.ROOT);
        if (len == 3) {
            if ("honoredone".equals(a1) && "set".equals(a2)) {
                return onlineNames(args[offset + 2]);
            }
            if ("controlroom".equals(a1)) {
                if ("schem".equals(a2) || "schematic".equals(a2)) {
                    return filter(args[offset + 2], List.of("control_room_bliss_not_the_best.schem", "control.schem"));
                }
                if ("build".equals(a2)) return filter(args[offset + 2], List.of("schem"));
                if ("sky".equals(a2)) {
                    return filter(args[offset + 2], List.of("build", "clear"));
                }
                if ("armor".equals(a2)) {
                    return filter(args[offset + 2], List.of(
                            "set", "clear", "status", "web", "elytra", "stand",
                            "godapple", "villager", "shield", "pearllimit",
                            "pearlcooldown", "totemlimit"));
                }
                return filter(args[offset + 2], List.of("set", "clear", "status"));
            }
        }
        if (len == 4 && "controlroom".equals(a1) && "armor".equals(a2)) {
            return filter(args[offset + 3], List.of("set", "clear", "status", "offset", "flip"));
        }
        return List.of();
    }

    private boolean setHonoredCmd(CommandSender sender, String label, String[] args) {
        if (!Bliss.isOpOrAdmin(sender)) {
            Text.send(sender, "&cOnly operators can use /sethonored.");
            return true;
        }
        Player t = args.length > 0 ? Bliss.resolveOnlinePlayer(args[0])
                : (sender instanceof Player p ? p : null);
        if (t == null) {
            Text.send(sender, "&cPlayer not found. Usage: /sethonored <player>");
            return true;
        }
        hoSet(t, "&6✦ &e" + t.getName() + " &6is now the &e&lHonored One&6.");
        return true;
    }

    private boolean delHonoredCmd(CommandSender sender, String label, String[] args) {
        if (!Bliss.isOpOrAdmin(sender)) {
            Text.send(sender, "&cOnly operators can use /delhonored.");
            return true;
        }
        hoClear();
        Text.send(sender, "&eHonored One title cleared.");
        return true;
    }

    private final class CrSpawnCommand implements CommandManager.CommandHandler {
        @Override
        public boolean execute(CommandSender sender, String label, String[] args) {
            if (!Bliss.isOpOrAdmin(sender)) {
                Text.send(sender, "&cOnly operators can use /crspawn.");
                return true;
            }
            if (!(sender instanceof Player p)) {
                Text.send(sender, "&cRun /crspawn in game.");
                return true;
            }
            String a1 = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "";
            switch (a1) {
                case "tp" -> {
                    Location l = Vars.getLocation("ho::cr::arrival");
                    if (l == null) {
                        Text.send(p, "&cThe Control Room spawn is not set &7(&f/crspawn&7).");
                        return true;
                    }
                    p.teleport(l);
                    Text.send(p, "&aTeleported to the Control Room spawn.");
                }
                case "clear" -> {
                    Vars.delete("ho::cr::arrival");
                    Text.send(p, "&eControl Room spawn cleared.");
                }
                case "status" -> spotStatus("arrival", "Control Room spawn", p);
                default -> {
                    Vars.set("ho::cr::arrival", p.getLocation());
                    Text.send(p, "&aControl Room spawn set to your position &7(&f"
                            + p.getWorld().getName() + "&7, facing "
                            + Math.round(p.getLocation().getYaw()) + "°). Players arrive here.");
                }
            }
            return true;
        }

        @Override
        public List<String> tabComplete(CommandSender sender, String label, String[] args) {
            return args.length == 1
                    ? filter(args[0], List.of("tp", "clear", "status")) : List.of();
        }
    }

    /** Direct shortcut to the configured arrival; never creates a world or builds a room. */
    private final class ControlRoomCommand implements CommandManager.CommandHandler {
        @Override public boolean execute(CommandSender sender, String label, String[] args) {
            switch (ControlRoomTeleportRules.request(sender.isOp(), sender instanceof Player, args)) {
                case DENIED -> { Text.send(sender, "&cOnly operators can use /controlroom."); return true; }
                case PLAYER_REQUIRED -> { Text.send(sender, "&cRun /controlroom tp in game."); return true; }
                case USAGE -> { Text.send(sender, "&eUsage: /controlroom tp"); return true; }
                case TELEPORT -> { }
            }
            Player player = (Player) sender;
            Location destination = Vars.getLocation("ho::cr::arrival");
            if (destination == null) {
                Text.send(player, "&cControl Room arrival is not set. Stand in the room and use /crspawn to set it.");
                return true;
            }
            World world = destination.getWorld();
            if (world == null || Bukkit.getWorld(world.getUID()) == null) {
                String name = destination instanceof com.blissmp.storage.VariableDatabase.LazyLocation lazy
                        ? lazy.getWorldName() : "unknown";
                Text.send(player, "&cThe saved Control Room world is not loaded (&f" + name + "&c). Load it before teleporting.");
                return true;
            }
            try {
                if (!safeControlRoomArrival(destination)) {
                    Text.send(player, "&cThe saved Control Room arrival is unsafe or its chunk has not been generated. Inspect it and use /crspawn to set a safe location.");
                    return true;
                }
                boolean accepted = player.teleport(destination);
                Location actual = player.getLocation();
                boolean sameWorld = world.equals(actual.getWorld());
                double distance = sameWorld ? actual.distanceSquared(destination) : Double.NaN;
                if (ControlRoomTeleportRules.arrived(accepted, sameWorld, distance))
                    Text.send(player, "&aTeleported to the Control Room &7(&f" + world.getName() + "&7).");
                else Text.send(player, "&cTeleport was cancelled or redirected; the Control Room arrival was not reached.");
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("Control Room teleport could not be confirmed: " + ex);
                Text.send(player, "&cCould not confirm the teleport. Check your location and the server log before retrying.");
            }
            return true;
        }

        @Override public List<String> tabComplete(CommandSender sender, String label, String[] args) {
            return sender.isOp() && sender instanceof Player && args.length == 1
                    ? filter(args[0], List.of("tp")) : List.of();
        }
    }

    private static boolean safeControlRoomArrival(Location destination) {
        World world = destination.getWorld();
        if (world == null || !ControlRoomTeleportRules.validCoordinates(destination.getX(), destination.getY(),
                destination.getZ(), destination.getYaw(), destination.getPitch())) return false;
        int y = destination.getBlockY();
        if (y <= world.getMinHeight() || y >= world.getMaxHeight() - 1 || !world.getWorldBorder().isInside(destination)) return false;
        int chunkX = destination.getBlockX() >> 4, chunkZ = destination.getBlockZ() >> 4;
        if (!world.isChunkGenerated(chunkX, chunkZ)) return false;
        Location feet = destination.clone();
        return feet.getBlock().isPassable() && feet.clone().add(0, 1, 0).getBlock().isPassable()
                && feet.clone().subtract(0, 1, 0).getBlock().getType().isSolid();
    }

    // ==================================================================
    // Small utilities
    // ==================================================================

    static void broadcast(String msg) {
        var comp = Text.mm(msg);
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.sendMessage(comp);
        }
        Bukkit.getConsoleSender().sendMessage(comp);
    }

    static List<String> filter(String prefix, List<String> options) {
        String lo = prefix == null ? "" : prefix.toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (String s : options) {
            if (s.toLowerCase(Locale.ROOT).startsWith(lo)) {
                out.add(s);
            }
        }
        return out;
    }

    static List<String> onlineNames(String prefix) {
        List<String> names = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            names.add(p.getName());
        }
        return filter(prefix, names);
    }

    private static int getInt(String key, int def) {
        Object v = Vars.get(key);
        return v instanceof Number n ? n.intValue() : def;
    }

    private static double asDouble(Object v, double def) {
        return v instanceof Number n ? n.doubleValue() : def;
    }

    private static Double parseDouble(String s) {
        try {
            return Double.parseDouble(s);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    static ItemStack tempItem(String key) {
        Object v = Vars.getTemp("-" + key);
        if (v == null) {
            v = Vars.getTemp(key);
        }
        return v instanceof ItemStack st ? st : null;
    }

    private static final class IdlePool {
        boolean running;
        float spin;
        float tilt;
        final List<IdleEntry> entries = new ArrayList<>();
    }

    private record IdleEntry(Display display, String mode) {}
}
