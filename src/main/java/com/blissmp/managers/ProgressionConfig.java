package com.blissmp.managers;

import com.blissmp.BlissMP;
import com.blissmp.features.BlissGemOps;
import com.blissmp.features.OptionsFeature;
import com.blissmp.features.RecipesFeature;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Central configuration, validation, and runtime executor for the BlissMP
 * progression system (Prog 1 – Prog 5) and world border customization.
 *
 * <p>All values live under {@code progression.*} in {@code config.yml} and can
 * be edited on disk (with {@code /prog reload} or {@code /bliss reload}) or
 * live in-game via {@code /prog border ...}.</p>
 */
public final class ProgressionConfig {

    /** Minimum valid Bukkit/Paper WorldBorder diameter. */
    public static final double MIN_VANILLA_BORDER = 1.0;

    /** Maximum valid Vanilla / Paper WorldBorder diameter (~60M blocks). */
    public static final double MAX_VANILLA_BORDER = 59_999_968.0;

    public static final int MIN_PHASE = 1;
    public static final int MAX_PHASE = 5;

    private static final String[] NORMAL_GEMS = {
            "strength", "speed", "fire", "life", "puff", "wealth", "astra", "flux"
    };

    private static final String[] RECIPE_KEYS = {
            "upgrader", "trader", "repair", "restoration"
    };

    private ProgressionConfig() {
    }

    // ------------------------------------------------------------------
    // Immutable config snapshots
    // ------------------------------------------------------------------

    public record BorderConfig(
            boolean enabled,
            List<String> worlds,
            boolean useCustomCenter,
            double centerX,
            double centerZ,
            double minSize,
            double maxSize,
            int warningDistance,
            int warningTime,
            double damageBuffer,
            double damageAmount,
            boolean resetEnabled,
            double resetSize,
            long resetTransitionSeconds) {
    }

    public record PhaseBorder(boolean enabled, double size, long transitionSeconds) {
    }

    public record PhaseConfig(
            int phase,
            String title,
            String subtitle,
            PhaseBorder border,
            boolean giveGems,
            boolean applyGrace,
            boolean goldenApples,
            boolean villagers,
            boolean enderPearls,
            Map<String, String> recipes) {
    }

    public record RulesConfig(
            int graceSeconds,
            boolean giveGemOnJoinWhenStarted,
            int starterGemTier,
            int starterGemEnergy,
            boolean autoAdvanceOnWitherKill,
            boolean prog1BlockObsidianPlacement,
            boolean prog1BlockObsidianFormation,
            boolean prog1BlockObsidianInventoryMove,
            boolean prog1BlockShulkerShells,
            boolean prog1DisableAutoEnchanting,
            boolean prog2Tier2GemGlow,
            boolean enchantLimits,
            String ceremonySound,
            float ceremonySoundVolume,
            float ceremonySoundPitch,
            long titleFadeInMs,
            long titleStayMs,
            long titleFadeOutMs) {
    }

    public record AppliedBorder(double size, long transitionSeconds, List<String> worlds) {
    }

    // ------------------------------------------------------------------
    // Live accessors (safe fallback to defaults when plugin is absent)
    // ------------------------------------------------------------------

    private static FileConfiguration liveConfig() {
        BlissMP plugin = BlissMP.getInstance();
        return plugin != null ? plugin.getConfig() : new YamlConfiguration();
    }

    public static BorderConfig border() {
        return loadBorder(liveConfig());
    }

    public static RulesConfig rules() {
        return loadRules(liveConfig());
    }

    public static PhaseConfig phase(int phase) {
        return loadPhase(liveConfig(), phase);
    }

    // ------------------------------------------------------------------
    // Pure FileConfiguration parsers (headless JUnit testable)
    // ------------------------------------------------------------------

    public static BorderConfig loadBorder(FileConfiguration cfg) {
        String p = "progression.border.";
        boolean enabled = cfg.getBoolean(p + "enabled", true);
        List<String> rawWorlds = cfg.getStringList(p + "worlds");
        List<String> worlds = new ArrayList<>();
        for (String w : rawWorlds) {
            if (w != null && !w.isBlank()) {
                worlds.add(w.trim());
            }
        }
        if (worlds.isEmpty()) {
            worlds.add("world");
        }
        boolean useCenter = cfg.getBoolean(p + "use-custom-center", false);
        double centerX = finiteOr(cfg.getDouble(p + "center-x", 0.0), 0.0);
        double centerZ = finiteOr(cfg.getDouble(p + "center-z", 0.0), 0.0);

        double minSize = finiteOr(cfg.getDouble(p + "min-size", 100.0), 100.0);
        double maxSize = finiteOr(cfg.getDouble(p + "max-size", MAX_VANILLA_BORDER), MAX_VANILLA_BORDER);
        minSize = Math.max(MIN_VANILLA_BORDER, Math.min(MAX_VANILLA_BORDER, minSize));
        maxSize = Math.max(MIN_VANILLA_BORDER, Math.min(MAX_VANILLA_BORDER, maxSize));
        if (minSize > maxSize) {
            double tmp = minSize;
            minSize = maxSize;
            maxSize = tmp;
        }

        int warningDistance = cfg.getInt(p + "warning-distance", -1);
        int warningTime = cfg.getInt(p + "warning-time", -1);
        double damageBuffer = finiteOr(cfg.getDouble(p + "damage-buffer", -1.0), -1.0);
        double damageAmount = finiteOr(cfg.getDouble(p + "damage-amount", -1.0), -1.0);

        boolean resetEnabled = cfg.getBoolean(p + "reset.enabled", false);
        double resetSize = finiteOr(cfg.getDouble(p + "reset.size", 2000.0), 2000.0);
        long resetSeconds = Math.max(0L, cfg.getLong(p + "reset.transition-seconds", 0L));

        return new BorderConfig(
                enabled,
                Collections.unmodifiableList(worlds),
                useCenter,
                centerX,
                centerZ,
                minSize,
                maxSize,
                warningDistance,
                warningTime,
                damageBuffer,
                damageAmount,
                resetEnabled,
                resetSize,
                resetSeconds);
    }

    public static RulesConfig loadRules(FileConfiguration cfg) {
        String p = "progression.rules.";
        int graceSeconds = Math.max(0, cfg.getInt(p + "grace-seconds", 300));
        boolean giveOnJoin = cfg.getBoolean(p + "give-gem-on-join-when-started", true);
        int starterTier = Math.max(1, Math.min(2, cfg.getInt(p + "starter-gem-tier", 1)));
        int starterEnergy = Math.max(1, Math.min(10, cfg.getInt(p + "starter-gem-energy", 5)));
        boolean autoWither = cfg.getBoolean(p + "auto-advance-on-wither-kill", true);

        boolean p1Place = cfg.getBoolean(p + "prog1-block-obsidian-placement", true);
        boolean p1Form = cfg.getBoolean(p + "prog1-block-obsidian-formation", true);
        boolean p1Inv = cfg.getBoolean(p + "prog1-block-obsidian-inventory-move", true);
        boolean p1Shulker = cfg.getBoolean(p + "prog1-block-shulker-shells", true);
        boolean p1AutoEnch = cfg.getBoolean(p + "prog1-disable-auto-enchanting", true);
        boolean p2Glow = cfg.getBoolean(p + "prog2-tier2-gem-glow", true);
        boolean enchLimits = cfg.getBoolean(p + "enchant-limits", true);

        String sound = cfg.getString(p + "ceremony-sound", "minecraft:ui.toast.challenge_complete");
        if (sound == null || sound.isBlank()) {
            sound = "minecraft:ui.toast.challenge_complete";
        }
        float volume = (float) Math.max(0.0, finiteOr(cfg.getDouble(p + "ceremony-sound-volume", 1.0), 1.0));
        float pitch = (float) Math.max(0.1, Math.min(2.0,
                finiteOr(cfg.getDouble(p + "ceremony-sound-pitch", 1.0), 1.0)));

        long fadeIn = Math.max(0L, cfg.getLong(p + "title-fade-in-ms", 500L));
        long stay = Math.max(0L, cfg.getLong(p + "title-stay-ms", 3000L));
        long fadeOut = Math.max(0L, cfg.getLong(p + "title-fade-out-ms", 1000L));

        return new RulesConfig(
                graceSeconds,
                giveOnJoin,
                starterTier,
                starterEnergy,
                autoWither,
                p1Place,
                p1Form,
                p1Inv,
                p1Shulker,
                p1AutoEnch,
                p2Glow,
                enchLimits,
                sound,
                volume,
                pitch,
                fadeIn,
                stay,
                fadeOut);
    }

    public static PhaseConfig loadPhase(FileConfiguration cfg, int phase) {
        PhaseConfig def = defaultPhase(phase);
        String p = "progression.phases.prog" + def.phase() + ".";

        String title = cfg.getString(p + "title", def.title());
        String subtitle = cfg.getString(p + "subtitle", def.subtitle());
        if (title == null) {
            title = def.title();
        }
        if (subtitle == null) {
            subtitle = def.subtitle();
        }

        boolean borderEnabled = cfg.getBoolean(p + "border.enabled", def.border().enabled());
        double borderSize = finiteOr(cfg.getDouble(p + "border.size", def.border().size()),
                def.border().size());
        long borderSeconds = Math.max(0L,
                cfg.getLong(p + "border.transition-seconds", def.border().transitionSeconds()));

        boolean giveGems = cfg.getBoolean(p + "give-gems", def.giveGems());
        boolean applyGrace = cfg.getBoolean(p + "apply-grace", def.applyGrace());
        boolean goldenApples = cfg.getBoolean(p + "golden-apples", def.goldenApples());
        boolean villagers = cfg.getBoolean(p + "villagers", def.villagers());
        boolean enderPearls = cfg.getBoolean(p + "ender-pearls", def.enderPearls());

        Map<String, String> recipes = new LinkedHashMap<>();
        ConfigurationSection recSec = cfg.getConfigurationSection(p + "recipes");
        for (String key : RECIPE_KEYS) {
            String fallback = def.recipes().getOrDefault(key, "unchanged");
            String val = recSec != null ? recSec.getString(key, fallback) : fallback;
            recipes.put(key, val != null ? val.trim() : "unchanged");
        }

        return new PhaseConfig(
                def.phase(),
                title,
                subtitle,
                new PhaseBorder(borderEnabled, borderSize, borderSeconds),
                giveGems,
                applyGrace,
                goldenApples,
                villagers,
                enderPearls,
                Collections.unmodifiableMap(recipes));
    }

    public static PhaseConfig defaultPhase(int phase) {
        return switch (phase) {
            case 1 -> new PhaseConfig(1,
                    "<##cafca4>&lPhase 1", "<##f9f4d3>The Creation of Everything",
                    new PhaseBorder(true, 2000.0, 200L),
                    true, true, false, false, false,
                    recipeMap("unchanged", "unchanged", "unchanged", "unchanged"));
            case 2 -> new PhaseConfig(2,
                    "&c&lPhase 2", "<##FC8888>Into the Fire",
                    new PhaseBorder(true, 5000.0, 500L),
                    true, false, true, false, false,
                    recipeMap("unchanged", "unchanged", "unchanged", "unchanged"));
            case 3 -> new PhaseConfig(3,
                    "&5&lPhase 3", "<##EB2ED8>The Next journey",
                    new PhaseBorder(true, 6000.0, 500L),
                    false, false, true, false, false,
                    recipeMap("on", "on", "unchanged", "unchanged"));
            case 4 -> new PhaseConfig(4,
                    "&a&lPhase 4", "<##7cdaa0>Village and Pillage",
                    new PhaseBorder(true, 16000.0, 300L),
                    false, false, true, true, false,
                    recipeMap("on", "on", "unchanged", "unchanged"));
            case 5 -> new PhaseConfig(5,
                    "<##FFD773>&lPhase 5", "<##B8FFFB>The Final Era",
                    new PhaseBorder(true, 30000.0, 300L),
                    false, false, true, true, true,
                    recipeMap("on", "on", "on", "on"));
            default -> throw new IllegalArgumentException(
                    "Invalid progression phase: " + phase + " (expected 1-5)");
        };
    }

    private static Map<String, String> recipeMap(
            String upgrader, String trader, String repair, String restoration) {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("upgrader", upgrader);
        m.put("trader", trader);
        m.put("repair", repair);
        m.put("restoration", restoration);
        return Collections.unmodifiableMap(m);
    }

    /** Clamps a desired border diameter to the configured and vanilla bounds. */
    public static double clampBorderSize(double rawSize, BorderConfig border) {
        if (!Double.isFinite(rawSize)) {
            return border.minSize();
        }
        double lo = Math.max(MIN_VANILLA_BORDER, border.minSize());
        double hi = Math.min(MAX_VANILLA_BORDER, border.maxSize());
        if (lo > hi) {
            double tmp = lo;
            lo = hi;
            hi = tmp;
        }
        return Math.max(lo, Math.min(hi, rawSize));
    }

    /** Parses {@code "1".."5"} or {@code "prog1".."prog5"}; returns {@code -1} if invalid. */
    public static int parsePhaseNumber(String raw) {
        if (raw == null) {
            return -1;
        }
        String s = raw.trim().toLowerCase(Locale.ROOT);
        if (s.startsWith("prog")) {
            s = s.substring(4);
        }
        try {
            int n = Integer.parseInt(s);
            return (n >= MIN_PHASE && n <= MAX_PHASE) ? n : -1;
        } catch (NumberFormatException ex) {
            return -1;
        }
    }

    /** Normalises a config recipe toggle into {@code "ON"}, {@code "OFF"}, or {@code null}. */
    public static String parseRecipeState(String raw) {
        if (raw == null) {
            return null;
        }
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "on", "true", "enable", "enabled" -> "ON";
            case "off", "false", "disable", "disabled" -> "OFF";
            default -> null;
        };
    }

    /**
     * Writes an updated border diameter (and optional transition duration) for a
     * progression phase into {@code cfg}. Returns the final clamped diameter.
     */
    public static double setPhaseBorder(
            FileConfiguration cfg, int phase, double rawSize, Long transitionSeconds) {
        if (phase < MIN_PHASE || phase > MAX_PHASE) {
            throw new IllegalArgumentException("Phase must be between 1 and 5");
        }
        BorderConfig b = loadBorder(cfg);
        double clamped = clampBorderSize(rawSize, b);
        String base = "progression.phases.prog" + phase + ".border.";
        cfg.set(base + "size", clamped);
        if (transitionSeconds != null) {
            cfg.set(base + "transition-seconds", Math.max(0L, transitionSeconds));
        }
        return clamped;
    }

    /** Updates global border max-size (clamped to vanilla limits) in {@code cfg}. */
    public static double setGlobalMaxBorder(FileConfiguration cfg, double rawMax) {
        double safe = finiteOr(rawMax, MAX_VANILLA_BORDER);
        safe = Math.max(MIN_VANILLA_BORDER, Math.min(MAX_VANILLA_BORDER, safe));
        cfg.set("progression.border.max-size", safe);
        double currentMin = loadBorder(cfg).minSize();
        if (currentMin > safe) {
            cfg.set("progression.border.min-size", safe);
        }
        return safe;
    }

    /** Updates global border min-size (clamped to vanilla limits) in {@code cfg}. */
    public static double setGlobalMinBorder(FileConfiguration cfg, double rawMin) {
        double safe = finiteOr(rawMin, 100.0);
        safe = Math.max(MIN_VANILLA_BORDER, Math.min(MAX_VANILLA_BORDER, safe));
        cfg.set("progression.border.min-size", safe);
        double currentMax = loadBorder(cfg).maxSize();
        if (currentMax < safe) {
            cfg.set("progression.border.max-size", safe);
        }
        return safe;
    }

    private static double finiteOr(double value, double fallback) {
        return Double.isFinite(value) ? value : fallback;
    }

    // ------------------------------------------------------------------
    // Runtime phase activation & world border application
    // ------------------------------------------------------------------

    /** Returns the currently active phase (1..5), or {@code 0} if none is active. */
    public static int activePhase() {
        for (int i = MIN_PHASE; i <= MAX_PHASE; i++) {
            if (Boolean.TRUE.equals(Vars.get("Prog" + i))) {
                return i;
            }
        }
        return 0;
    }

    /** Resolves target Bukkit worlds from {@link BorderConfig#worlds()}. */
    public static List<World> resolveTargetWorlds(BorderConfig b) {
        List<World> resolved = new ArrayList<>();
        for (String name : b.worlds()) {
            World w = Bukkit.getWorld(name);
            if (w != null && !resolved.contains(w)) {
                resolved.add(w);
            }
        }
        if (resolved.isEmpty() && !Bukkit.getWorlds().isEmpty()) {
            resolved.add(Bukkit.getWorlds().get(0));
        }
        return resolved;
    }

    /**
     * Applies a border size and transition duration using Paper's
     * {@link WorldBorder} API across all configured target worlds.
     */
    public static AppliedBorder applyBorder(double rawSize, long transitionSeconds) {
        BorderConfig b = border();
        double finalSize = clampBorderSize(rawSize, b);
        long safeSeconds = Math.max(0L, transitionSeconds);
        List<World> targets = resolveTargetWorlds(b);
        List<String> names = new ArrayList<>(targets.size());
        for (World world : targets) {
            WorldBorder wb = world.getWorldBorder();
            if (b.useCustomCenter()) {
                wb.setCenter(b.centerX(), b.centerZ());
            }
            if (b.warningDistance() >= 0) {
                wb.setWarningDistance(b.warningDistance());
            }
            if (b.warningTime() >= 0) {
                long warningTicks = Math.min(Integer.MAX_VALUE, (long) b.warningTime() * 20L);
                wb.setWarningTimeTicks((int) warningTicks);
            }
            if (b.damageBuffer() >= 0.0) {
                wb.setDamageBuffer(b.damageBuffer());
            }
            if (b.damageAmount() >= 0.0) {
                wb.setDamageAmount(b.damageAmount());
            }
            if (safeSeconds <= 0L) {
                wb.setSize(finalSize);
            } else {
                long transitionTicks = safeSeconds > Integer.MAX_VALUE / 20L
                        ? Integer.MAX_VALUE
                        : safeSeconds * 20L;
                wb.changeSize(finalSize, transitionTicks);
            }
            names.add(world.getName());
        }
        return new AppliedBorder(finalSize, safeSeconds, names);
    }

    /** Applies the configured border for {@code phase} if globally and per-phase enabled. */
    public static AppliedBorder applyPhaseBorder(int phase) {
        BorderConfig b = border();
        if (!b.enabled()) {
            return null;
        }
        PhaseConfig pc = phase(phase);
        if (!pc.border().enabled()) {
            return null;
        }
        return applyBorder(pc.border().size(), pc.border().transitionSeconds());
    }

    /** Applies the configured reset border if enabled in {@code config.yml}. */
    public static AppliedBorder applyResetBorder() {
        BorderConfig b = border();
        if (!b.enabled() || !b.resetEnabled()) {
            return null;
        }
        return applyBorder(b.resetSize(), b.resetTransitionSeconds());
    }

    /**
     * Activates progression phase {@code 1..5} using all settings from
     * {@code config.yml}: starter gems, grace, gameplay toggles, recipes,
     * ceremony sound/title, and customized world border.
     */
    public static void activatePhase(int phase, boolean replaceExistingGems) {
        PhaseConfig pc = phase(phase);
        RulesConfig rc = rules();

        if (pc.giveGems()) {
            for (Player lp : Bukkit.getOnlinePlayers()) {
                if (replaceExistingGems) {
                    BlissGemOps.clearGems(lp);
                    BlissGemOps.tradeGem(lp, rc.starterGemTier(), rc.starterGemEnergy());
                    if (pc.applyGrace()) {
                        Vars.set("joined::" + lp.getUniqueId(), true);
                        Vars.set("grace::" + lp.getUniqueId(), rc.graceSeconds());
                    }
                } else if (!playerHasGem(lp)) {
                    giveStarterGem(lp, pc.applyGrace());
                }
            }
        }

        for (int i = MIN_PHASE; i <= MAX_PHASE; i++) {
            Vars.set("Prog" + i, i == phase);
        }
        Vars.set("SmpStarted", true);

        // Apply phase gameplay flags
        Vars.set("Gaps", pc.goldenApples());
        Vars.set("Villagers", pc.villagers());
        Vars.set("Pearls", pc.enderPearls());

        // Apply phase recipe toggles
        for (Map.Entry<String, String> entry : pc.recipes().entrySet()) {
            String state = parseRecipeState(entry.getValue());
            if (state != null) {
                RecipesFeature.executeCommand(Bukkit.getConsoleSender(), entry.getKey(), state);
            }
        }

        playPhaseCeremony(pc, rc);
        applyPhaseBorder(phase);
    }

    /** Resets all progression phase flags and optionally resets the world border. */
    public static void resetProgression() {
        for (int i = MIN_PHASE; i <= MAX_PHASE; i++) {
            Vars.set("Prog" + i, false);
        }
        Vars.set("SmpStarted", false);
        applyResetBorder();
    }

    /** Gives a player a random starter gem using configured tier, energy, and grace. */
    public static void giveStarterGem(Player p, boolean applyGrace) {
        RulesConfig rc = rules();
        String gem = NORMAL_GEMS[ThreadLocalRandom.current().nextInt(NORMAL_GEMS.length)];
        String key = "gem::" + gem + "::" + rc.starterGemTier() + "::" + rc.starterGemEnergy();
        Object template = Vars.getTemp(key);
        if (!(template instanceof ItemStack)) {
            template = Vars.getTemp("gem::" + gem + "::1::5");
        }
        if (template instanceof ItemStack item) {
            p.getInventory().addItem(item.clone());
        }
        if (applyGrace) {
            Vars.set("joined::" + p.getUniqueId(), true);
            Vars.set("grace::" + p.getUniqueId(), rc.graceSeconds());
        }
    }

    private static boolean playerHasGem(Player p) {
        for (ItemStack it : p.getInventory().getContents()) {
            if (it != null && Bliss.isGem(it)) {
                return true;
            }
        }
        return false;
    }

    private static void playPhaseCeremony(PhaseConfig pc, RulesConfig rc) {
        Sound snd = Sound.sound(Bliss.soundKey(rc.ceremonySound()),
                Sound.Source.MASTER, rc.ceremonySoundVolume(), rc.ceremonySoundPitch());
        Title.Times times = Title.Times.times(
                Duration.ofMillis(rc.titleFadeInMs()),
                Duration.ofMillis(rc.titleStayMs()),
                Duration.ofMillis(rc.titleFadeOutMs()));
        Title title = Title.title(Text.mm(pc.title()), Text.mm(pc.subtitle()), times);
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.playSound(snd);
            p.showTitle(title);
        }
    }

    // ------------------------------------------------------------------
    // Shared admin commands (/prog border, /prog status, /prog reload)
    // ------------------------------------------------------------------

    public static void reloadAll(CommandSender sender) {
        BlissMP plugin = BlissMP.getInstance();
        if (plugin != null && plugin.getConfigManager() != null) {
            plugin.getConfigManager().reload();
            OptionsFeature.syncConfigOptions(plugin);
        }
        Text.send(sender, "<##FFD773>🔮 &aReloaded &fconfig.yml &aand &fmessages.yml &a(progression, border, shop, gold-gem & bliss-point configs updated).");
    }

    public static void sendStatus(CommandSender sender) {
        BorderConfig b = border();
        int cur = activePhase();
        Text.send(sender, "<##FFD773>🔮 &f&lProgression & World Border Config");
        Text.send(sender, "&7Active Phase: &e" + (cur == 0 ? "None (Not Started)" : "Prog " + cur)
                + " &8| &7Borders: " + (b.enabled() ? "&aENABLED" : "&cDISABLED"));
        Text.send(sender, "&7Worlds: &f" + String.join(", ", b.worlds())
                + " &8| &7Limits: &f" + fmt(b.minSize()) + " &7– &f" + fmt(b.maxSize()));
        if (b.useCustomCenter()) {
            Text.send(sender, "&7Custom Center: &f(" + fmt(b.centerX()) + ", " + fmt(b.centerZ()) + ")");
        }
        for (int i = MIN_PHASE; i <= MAX_PHASE; i++) {
            PhaseConfig pc = phase(i);
            String mark = (i == cur) ? "&a▶ " : "&8• ";
            String bState = pc.border().enabled()
                    ? "&b" + fmt(clampBorderSize(pc.border().size(), b))
                    + " &7blocks in &f" + pc.border().transitionSeconds() + "s"
                    : "&cborder disabled";
            Text.send(sender, mark + "&eProg " + i + "&7: " + bState);
        }
        Text.send(sender, "&7Edit in &fconfig.yml &7or use &e/prog border <1-5> <size> [seconds]");
    }

    /**
     * Handles {@code border ...} subcommands starting at {@code args[startIdx]}.
     */
    public static boolean handleBorderCommand(CommandSender sender, String[] args, int startIdx) {
        if (args.length <= startIdx) {
            sendBorderUsage(sender);
            return true;
        }
        String sub = args[startIdx].toLowerCase(Locale.ROOT);
        BlissMP plugin = BlissMP.getInstance();

        switch (sub) {
            case "info", "status", "list" -> {
                sendStatus(sender);
                return true;
            }
            case "apply" -> {
                int targetPhase;
                if (args.length > startIdx + 1) {
                    targetPhase = parsePhaseNumber(args[startIdx + 1]);
                    if (targetPhase < 0) {
                        Text.send(sender, "&cInvalid phase. Use 1, 2, 3, 4, or 5.");
                        return true;
                    }
                } else {
                    targetPhase = activePhase();
                    if (targetPhase <= 0) {
                        Text.send(sender, "&cNo progression phase is currently active. Specify a phase: &e/prog border apply <1-5>");
                        return true;
                    }
                }
                AppliedBorder applied = applyPhaseBorder(targetPhase);
                if (applied == null) {
                    Text.send(sender, "&eProgression border is disabled in config.yml (enable with &f/prog border toggle on&e).");
                } else {
                    Text.send(sender, "<##FFD773>🔮 &aApplied Prog " + targetPhase + " border: &b"
                            + fmt(applied.size()) + " &ablocks over &f" + applied.transitionSeconds()
                            + "s &7(" + String.join(", ", applied.worlds()) + ")");
                }
                return true;
            }
            case "toggle" -> {
                String val = args.length > startIdx + 1 ? args[startIdx + 1].toLowerCase(Locale.ROOT) : "";
                Boolean on = switch (val) {
                    case "on", "true", "enable" -> Boolean.TRUE;
                    case "off", "false", "disable" -> Boolean.FALSE;
                    default -> null;
                };
                if (on == null) {
                    Text.send(sender, "&cUsage: /prog border toggle <on|off>");
                    return true;
                }
                if (plugin != null) {
                    plugin.getConfig().set("progression.border.enabled", on);
                    plugin.saveConfig();
                }
                Text.send(sender, "<##FFD773>🔮 &aProgression world borders are now "
                        + (on ? "&aENABLED" : "&cDISABLED") + "&a in config.yml.");
                return true;
            }
            case "max", "min" -> {
                if (args.length <= startIdx + 1) {
                    Text.send(sender, "&cUsage: /prog border " + sub + " <size>");
                    return true;
                }
                Double val = parsePositiveDouble(args[startIdx + 1]);
                if (val == null) {
                    Text.send(sender, "&cBorder size must be a positive number.");
                    return true;
                }
                if (plugin != null) {
                    double saved = "max".equals(sub)
                            ? setGlobalMaxBorder(plugin.getConfig(), val)
                            : setGlobalMinBorder(plugin.getConfig(), val);
                    plugin.saveConfig();
                    Text.send(sender, "<##FFD773>🔮 &aUpdated global progression border &e"
                            + sub + "-size &ato &b" + fmt(saved) + " &ablocks.");
                }
                return true;
            }
            case "center" -> {
                if (args.length <= startIdx + 1) {
                    Text.send(sender, "&cUsage: /prog border center <x> <z> &7or &c/prog border center off");
                    return true;
                }
                if ("off".equalsIgnoreCase(args[startIdx + 1])) {
                    if (plugin != null) {
                        plugin.getConfig().set("progression.border.use-custom-center", false);
                        plugin.saveConfig();
                    }
                    Text.send(sender, "<##FFD773>🔮 &eCustom border center disabled (worlds keep their existing center).");
                    return true;
                }
                if (args.length <= startIdx + 2) {
                    Text.send(sender, "&cUsage: /prog border center <x> <z>");
                    return true;
                }
                Double cx = parseFiniteDouble(args[startIdx + 1]);
                Double cz = parseFiniteDouble(args[startIdx + 2]);
                if (cx == null || cz == null) {
                    Text.send(sender, "&cCenter coordinates must be valid numbers.");
                    return true;
                }
                if (plugin != null) {
                    plugin.getConfig().set("progression.border.use-custom-center", true);
                    plugin.getConfig().set("progression.border.center-x", cx);
                    plugin.getConfig().set("progression.border.center-z", cz);
                    plugin.saveConfig();
                }
                Text.send(sender, "<##FFD773>🔮 &aSet custom progression border center to &b("
                        + fmt(cx) + ", " + fmt(cz) + ")&a.");
                return true;
            }
            default -> {
                int pNum = parsePhaseNumber(sub);
                if (pNum < 0 || args.length <= startIdx + 1) {
                    sendBorderUsage(sender);
                    return true;
                }
                Double rawSize = parsePositiveDouble(args[startIdx + 1]);
                if (rawSize == null) {
                    Text.send(sender, "&cBorder size must be a positive number (diameter in blocks).");
                    return true;
                }
                Long seconds = null;
                if (args.length > startIdx + 2) {
                    try {
                        seconds = Long.parseLong(args[startIdx + 2]);
                        if (seconds < 0) {
                            Text.send(sender, "&cTransition seconds cannot be negative.");
                            return true;
                        }
                    } catch (NumberFormatException ex) {
                        Text.send(sender, "&cTransition seconds must be a whole number.");
                        return true;
                    }
                }
                BorderConfig b = border();
                if (rawSize > b.maxSize()) {
                    Text.send(sender, "&eNote: &f" + fmt(rawSize) + " &eexceeds current max-size (&f"
                            + fmt(b.maxSize()) + "&e) and was clamped. Raise it with &f/prog border max "
                            + fmt(rawSize) + "&e.");
                }
                double finalSize = rawSize;
                if (plugin != null) {
                    finalSize = setPhaseBorder(plugin.getConfig(), pNum, rawSize, seconds);
                    plugin.saveConfig();
                }
                PhaseConfig updated = phase(pNum);
                Text.send(sender, "<##FFD773>🔮 &aSaved Prog " + pNum + " border in config.yml: &b"
                        + fmt(finalSize) + " &ablocks over &f" + updated.border().transitionSeconds() + "s&a.");
                if (activePhase() == pNum) {
                    AppliedBorder applied = applyPhaseBorder(pNum);
                    if (applied != null) {
                        Text.send(sender, "&7(Prog " + pNum + " is active — updated world border immediately.)");
                    }
                }
                return true;
            }
        }
    }

    public static List<String> tabCompleteBorder(String[] args, int startIdx) {
        int rel = args.length - startIdx;
        if (rel == 1) {
            return filterPrefix(args[startIdx],
                    List.of("1", "2", "3", "4", "5", "apply", "info", "center", "min", "max", "toggle"));
        }
        String sub = args[startIdx].toLowerCase(Locale.ROOT);
        if (rel == 2) {
            return switch (sub) {
                case "apply" -> filterPrefix(args[startIdx + 1], List.of("1", "2", "3", "4", "5"));
                case "toggle" -> filterPrefix(args[startIdx + 1], List.of("on", "off"));
                case "center" -> filterPrefix(args[startIdx + 1], List.of("0", "off"));
                case "max" -> List.of("30000", "50000", "100000", "59999968");
                case "min" -> List.of("100", "500", "1000");
                default -> parsePhaseNumber(sub) > 0
                        ? List.of("2000", "5000", "10000", "20000", "50000")
                        : List.of();
            };
        }
        if (rel == 3) {
            if ("center".equals(sub)) {
                return List.of("0");
            }
            if (parsePhaseNumber(sub) > 0) {
                return List.of("0", "60", "200", "300", "500");
            }
        }
        return List.of();
    }

    private static List<String> filterPrefix(String token, List<String> options) {
        String lower = token == null ? "" : token.toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (String opt : options) {
            if (opt.toLowerCase(Locale.ROOT).startsWith(lower)) {
                out.add(opt);
            }
        }
        return out;
    }

    private static void sendBorderUsage(CommandSender sender) {
        Text.send(sender, "<##FFD773>🔮 &f&lProgression Border Customization:");
        Text.send(sender, "&e/prog border info &8- &7View all phase borders & limits");
        Text.send(sender, "&e/prog border <1-5> <size> [seconds] &8- &7Set a phase border size");
        Text.send(sender, "&e/prog border apply [1-5] &8- &7Apply configured border now");
        Text.send(sender, "&e/prog border center <x> <z> | off &8- &7Set custom border center");
        Text.send(sender, "&e/prog border min|max <size> &8- &7Set allowed min/max border bounds");
        Text.send(sender, "&e/prog border toggle <on|off> &8- &7Enable/disable progression borders");
    }

    private static Double parsePositiveDouble(String s) {
        Double v = parseFiniteDouble(s);
        return (v != null && v > 0.0) ? v : null;
    }

    private static Double parseFiniteDouble(String s) {
        try {
            double v = Double.parseDouble(s);
            return Double.isFinite(v) ? v : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static String fmt(double v) {
        if (Math.abs(v - Math.rint(v)) < 1e-6) {
            return Long.toString(Math.round(v));
        }
        return String.format(Locale.ROOT, "%.1f", v);
    }
}
