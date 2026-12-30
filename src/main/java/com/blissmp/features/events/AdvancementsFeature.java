package com.blissmp.features.events;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.advancement.Advancement;
import org.bukkit.advancement.AdvancementProgress;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerAdvancementDoneEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Conversion of {@code Events and Lore/advancements.sk} — the Bliss
 * advancement tab, the custom progress helpers used across every gem feature,
 * and the join/right-click progression events.
 *
 * <p><b>Dual-mode engine:</b>
 * <ul>
 *   <li>When <b>UltimateAdvancementAPI</b> ({@code com.fren_gor.ultimateAdvancementAPI})
 *       is installed and initializes cleanly, the Bliss tab is registered through
 *       it and shown to every player on load/join.</li>
 *   <li>Otherwise (standalone Paper 1.21.11 servers without UAA, or if UAA setup
 *       fails), all 14 Bliss advancements ({@code bliss:my_root} + 13 children)
 *       are registered natively with Paper via
 *       {@code Bukkit.getUnsafe().loadAdvancement(...)} using Minecraft 1.21.11
 *       advancement JSON, with exact integer progress persisted in {@link Vars}
 *       and mirrored onto Bukkit {@link AdvancementProgress} criteria so the
 *       Bliss SMP tab, live progress bars, toasts, and chat announcements work
 *       out of the box.</li>
 * </ul>
 */
public final class AdvancementsFeature implements Feature {

    public static final String NAMESPACE = "bliss";
    public static final String ROOT_KEY = "my_root";
    public static final String VANILLA_BACKGROUND = "minecraft:block/deepslate_tiles";
    public static final String UAA_BACKGROUND = "textures/block/deepslate_tiles.png";

    /**
     * Maximum criteria embedded in a single native advancement JSON.
     * Small counts (e.g. dagger=5, track=17, flux=100) map 1:1; huge counts
     * (zip_away=1000, puff=30000) track exact integers in {@link Vars} and
     * display 0–100% progress in Minecraft's native advancement screen.
     */
    public static final int MAX_VISUAL_CRITERIA = 100;

    /** Declarative definition of one Bliss SMP advancement. */
    public record AdvDef(
            String key,
            Material iconMaterial,
            Integer iconCmd,
            String tempIconVar,
            String title,
            String description,
            String frame,
            float x,
            float y,
            int maxProgression,
            boolean isRoot) {

        public String namespacedKey() {
            return NAMESPACE + ":" + key;
        }
    }

    /** All 14 Bliss SMP advancements (root first, then all 13 children). */
    public static final List<AdvDef> DEFINITIONS = List.of(
            new AdvDef(ROOT_KEY, Material.PRISMARINE_SHARD, 4, null,
                    "<dark_purple>Bliss Smp", "<gray>Welcome to Bliss SMP",
                    "TASK", 0f, 7f, 1, true),
            new AdvDef("shattered", Material.AMETHYST_SHARD, 99, null,
                    "Shattered", "<gray>Reach the broken gem status",
                    "TASK", 1f, 5f, 1, false),
            new AdvDef("next_level", Material.NETHER_STAR, null, "upgrader",
                    "The next level", "<green>Upgrade your gem with a upgrade item",
                    "TASK", 2f, 6f, 1, false),
            new AdvDef("trader", Material.ENDER_PEARL, null, "trader",
                    "Time for a change", "<green>Switch your gem with a trader",
                    "TASK", 1f, 6f, 1, false),
            new AdvDef("restoration", Material.NAUTILUS_SHELL, 210, null,
                    "Reawakening", "<green>Sucessfully complete a restoration ritual",
                    "TASK", 2f, 5f, 1, false),
            new AdvDef("overflowing", Material.NAUTILUS_SHELL, 300, null,
                    "Overflowing", "<green>Achieve pristine +5 energy status",
                    "TASK", 1f, 4f, 1, false),
            new AdvDef("repair", Material.NAUTILUS_SHELL, 200, null,
                    "Good As New", "<green>Fully use a Repair Kit",
                    "TASK", 1f, 3f, 1, false),
            new AdvDef("phase", Material.TOTEM_OF_UNDYING, null, null,
                    "Saved by the dice", "<green>Avoid death with an astra phase",
                    "TASK", 1f, 8f, 1, false),
            new AdvDef("dagger", Material.NAUTILUS_SHELL, 230, null,
                    "Piercing precesion", "<green>Hit a player with 5 consecutive daggers",
                    "TASK", 2f, 8f, 5, false),
            new AdvDef("zip_away", Material.COPPER_BLOCK, null, null,
                    "Zip Away", "<dark_purple>Travel across 1000 copper block",
                    "CHALLENGE", 1f, 9f, 1000, false),
            new AdvDef("flux", Material.LIGHTNING_ROD, null, null,
                    "Overcharged", "<dark_purple>Fill 100% capacity of your watt cell",
                    "CHALLENGE", 2f, 9f, 100, false),
            new AdvDef("puff", Material.AMETHYST_SHARD, 5, null,
                    "Almost Fell From Grace",
                    "<dark_purple>Prevent 30,000 points of fall damage because of a Puff Gem",
                    "CHALLENGE", 1f, 10f, 30000, false),
            new AdvDef("track", Material.RABBIT_STEW, null, null,
                    "It's Rabbit Season", "<green>Track a player with strength ability 17 times",
                    "GOAL", 1f, 11f, 17, false),
            new AdvDef("wealth", Material.ENCHANTING_TABLE, null, null,
                    "Boundry Break",
                    "<green>Use Wealth Gem's Amplification power to break enchantment limit",
                    "GOAL", 1f, 12f, 1, false)
    );

    private static final Map<String, AdvDef> DEF_BY_KEY;
    static {
        Map<String, AdvDef> m = new LinkedHashMap<>();
        for (AdvDef d : DEFINITIONS) {
            m.put(d.key(), d);
        }
        DEF_BY_KEY = Collections.unmodifiableMap(m);
    }

    /** Dagger-icon temp from the script's on-load (nautilus shell CMD 230). */
    private static ItemStack dagIcon;
    private static volatile boolean nativeLoaded;

    private BlissMP plugin;
    private Listener listener;
    private final AdvancementJoinSessions joinSessions = new AdvancementJoinSessions();
    private final Map<UUID, BukkitTask> joinTasks = new HashMap<>();

    @Override
    public String name() {
        return "Events and Lore/advancements.sk";
    }

    @Override
    public void enable(BlissMP plugin) {
        this.plugin = plugin;
        nativeLoaded = false;

        // on load: {-dag} then setupBlissTab()
        dagIcon = icon(Material.NAUTILUS_SHELL, 230);

        Uaa.init(plugin);
        boolean uaaOk = Uaa.available && setupUaaBlissTab();
        if (!uaaOk) {
            registerNativeAdvancements();
        }

        listener = new AdvListener();
        plugin.getServer().getPluginManager().registerEvents(listener, plugin);

        // Grant root & sync any online players (e.g. after /reload)
        for (Player online : Bukkit.getOnlinePlayers()) {
            initializePlayer(online);
        }
    }

    @Override
    public void disable() {
        for (BukkitTask task : joinTasks.values()) task.cancel();
        joinTasks.clear();
        joinSessions.clear();
        if (listener != null) {
            HandlerList.unregisterAll(listener);
            listener = null;
        }
        nativeLoaded = false;
    }

    // ------------------------------------------------------------------
    // Key normalisation & lookup
    // ------------------------------------------------------------------

    /** Normalizes {@code "bliss/dagger"}, {@code "bliss:dagger"}, or {@code "dagger"} -> {@code "bliss:dagger"}. */
    public static String normalize(String name) {
        if (name == null) {
            return "";
        }
        String n = name.trim().replace('/', ':').toLowerCase(Locale.ROOT);
        if (!n.contains(":") && DEF_BY_KEY.containsKey(n)) {
            return NAMESPACE + ":" + n;
        }
        return n;
    }

    /** Extracts the short Bliss key ({@code "dagger"}) if {@code name} refers to a Bliss advancement. */
    public static AdvDef definitionOf(String name) {
        String norm = normalize(name);
        if (norm.startsWith(NAMESPACE + ":")) {
            return DEF_BY_KEY.get(norm.substring(NAMESPACE.length() + 1));
        }
        return DEF_BY_KEY.get(norm);
    }

    /** Number of Bukkit advancement criteria generated for a given {@code maxProgression}. */
    public static int visualCriteriaCount(int maxProgression) {
        if (maxProgression <= 1) {
            return 1;
        }
        return Math.min(maxProgression, MAX_VISUAL_CRITERIA);
    }

    /** Maps exact progress {@code [0..max]} to visual Bukkit criteria count {@code [0..visualMax]}. */
    public static int computeVisualProgress(int exactProgress, int maxProgression, int visualMax) {
        if (exactProgress <= 0 || maxProgression <= 0 || visualMax <= 0) {
            return 0;
        }
        if (exactProgress >= maxProgression) {
            return visualMax;
        }
        if (visualMax <= 1) {
            return 0;
        }
        int scaled = (int) Math.floor(((double) exactProgress * visualMax) / maxProgression);
        return Math.max(0, Math.min(visualMax - 1, scaled));
    }

    // ------------------------------------------------------------------
    // Native Paper 1.21.11 advancement JSON builder (headless testable)
    // ------------------------------------------------------------------

    /**
     * Builds a Minecraft 1.21.5 – 1.21.11 compliant advancement JSON document for
     * {@code def}. Uses {@code minecraft:block/deepslate_tiles} (without
     * {@code textures/} or {@code .png}) and 1.21.4+ {@code custom_model_data}
     * {@code floats} component syntax.
     */
    public static String buildVanillaAdvancementJson(AdvDef def, boolean includeCustomModelData) {
        StringBuilder sb = new StringBuilder(512);
        sb.append('{');
        if (!def.isRoot()) {
            sb.append("\"parent\":\"").append(NAMESPACE).append(':').append(ROOT_KEY).append("\",");
        }
        sb.append("\"display\":{");
        sb.append("\"icon\":{");
        sb.append("\"id\":\"minecraft:")
                .append(def.iconMaterial().name().toLowerCase(Locale.ROOT))
                .append("\",\"count\":1");
        if (includeCustomModelData && def.iconCmd() != null) {
            sb.append(",\"components\":{\"minecraft:custom_model_data\":{\"floats\":[")
                    .append(def.iconCmd()).append(".0]}}");
        }
        sb.append("},");

        String titleJson = GsonComponentSerializer.gson().serialize(Text.mm(def.title()));
        String descJson = GsonComponentSerializer.gson().serialize(Text.mm(
                def.description() == null || def.description().isEmpty()
                        ? " " : def.description()));
        sb.append("\"title\":").append(titleJson).append(',');
        sb.append("\"description\":").append(descJson).append(',');
        if (def.isRoot()) {
            sb.append("\"background\":\"").append(VANILLA_BACKGROUND).append("\",");
        }
        sb.append("\"frame\":\"").append(def.frame().toLowerCase(Locale.ROOT)).append("\",");
        sb.append("\"show_toast\":").append(!def.isRoot()).append(',');
        sb.append("\"announce_to_chat\":").append(!def.isRoot()).append(',');
        sb.append("\"hidden\":false");
        sb.append("},");

        int visualMax = visualCriteriaCount(def.maxProgression());
        sb.append("\"criteria\":{");
        if (visualMax == 1) {
            sb.append("\"done\":{\"trigger\":\"minecraft:impossible\"}");
        } else {
            for (int i = 1; i <= visualMax; i++) {
                if (i > 1) {
                    sb.append(',');
                }
                sb.append("\"p").append(i).append("\":{\"trigger\":\"minecraft:impossible\"}");
            }
        }
        sb.append("}}");
        return sb.toString();
    }

    // ------------------------------------------------------------------
    // Public helpers (the script's functions and custom effects)
    // ------------------------------------------------------------------

    /** Skript: {@code hasAdvancement(player, advancement)}. */
    public static boolean hasAdvancement(Player p, String name) {
        if (p == null || name == null) {
            return false;
        }
        String norm = normalize(name);
        if (Uaa.tabReady) {
            Object adv = Uaa.getAdvancement(norm);
            if (adv != null) {
                return Uaa.isGranted(adv, p);
            }
        }
        AdvDef def = definitionOf(norm);
        Advancement bukkitAdv = getBukkitAdvancement(norm);
        if (bukkitAdv != null && p.getAdvancementProgress(bukkitAdv).isDone()) {
            return true;
        }
        if (def != null) {
            return Vars.getInt(progressKey(p, def), 0) >= def.maxProgression();
        }
        return false;
    }

    /** Skript effect: {@code set [the] progress … to %integer%}. */
    public static boolean setProgress(Player p, String name, int value) {
        if (p == null || name == null) {
            return false;
        }
        String norm = normalize(name);
        AdvDef def = definitionOf(norm);
        int clamped = def != null
                ? Math.max(0, Math.min(def.maxProgression(), value))
                : Math.max(0, value);

        if (Uaa.tabReady) {
            Object adv = Uaa.getAdvancement(norm);
            if (adv != null) {
                int max = Uaa.getMaxProgression(adv);
                int target = Math.max(0, Math.min(max, value));
                Uaa.setProgression(adv, p, target);
                if (def != null) {
                    Vars.set(progressKey(p, def), target);
                    if (target >= def.maxProgression() && "dagger".equals(def.key())) {
                        Vars.set("dagg::" + p.getUniqueId(), Boolean.TRUE);
                    }
                }
                return true;
            }
        }

        if (def != null) {
            Vars.set(progressKey(p, def), clamped);
            syncNativeAdvancement(p, def, clamped);
            if (clamped >= def.maxProgression() && "dagger".equals(def.key())) {
                Vars.set("dagg::" + p.getUniqueId(), Boolean.TRUE);
            }
            return true;
        }

        // Generic non-Bliss vanilla advancement fallback
        Advancement bukkitAdv = getBukkitAdvancement(norm);
        if (bukkitAdv == null) {
            return false;
        }
        if (clamped > 0) {
            AdvancementProgress prog = p.getAdvancementProgress(bukkitAdv);
            for (String crit : new ArrayList<>(prog.getRemainingCriteria())) {
                prog.awardCriteria(crit);
                if (--clamped <= 0) {
                    break;
                }
            }
        }
        return true;
    }

    /** Skript effect: {@code add %integer% to [the] progress …}. */
    public static boolean addProgress(Player p, String name, int amount) {
        if (p == null || name == null) {
            return false;
        }
        String norm = normalize(name);
        if (amount <= 0) {
            return definitionOf(norm) != null || (Uaa.tabReady && Uaa.getAdvancement(norm) != null);
        }
        if (Uaa.tabReady) {
            Object adv = Uaa.getAdvancement(norm);
            if (adv != null) {
                int current = Uaa.getProgression(adv, p);
                int max = Uaa.getMaxProgression(adv);
                int next = Math.min(max, current + amount);
                Uaa.setProgression(adv, p, next);
                AdvDef def = definitionOf(norm);
                if (def != null) {
                    Vars.set(progressKey(p, def), next);
                    if (next >= def.maxProgression() && "dagger".equals(def.key())) {
                        Vars.set("dagg::" + p.getUniqueId(), Boolean.TRUE);
                    }
                }
                return true;
            }
        }

        AdvDef def = definitionOf(norm);
        if (def != null) {
            int current = getAdvancementProgress(p, norm);
            int next = Math.min(def.maxProgression(), current + amount);
            return setProgress(p, norm, next);
        }
        return setProgress(p, norm, amount);
    }

    /** Skript: {@code getAdvancementTitle(name)}. */
    public static String getAdvancementTitle(String name) {
        if (name == null) {
            return "";
        }
        String norm = normalize(name);
        if (Uaa.tabReady) {
            Object adv = Uaa.getAdvancement(norm);
            if (adv != null) {
                Object display = Uaa.call(adv, "getDisplay");
                Object title = display == null ? null : Uaa.call(display, "getTitle");
                if (title != null) {
                    return title instanceof net.kyori.adventure.text.Component c
                            ? Text.plain(c) : String.valueOf(title);
                }
            }
        }
        AdvDef def = definitionOf(norm);
        if (def != null) {
            return Text.plain(Text.mm(def.title()));
        }
        return "";
    }

    /** Skript: {@code getAdvancementProgress(player, name)}. */
    public static int getAdvancementProgress(Player p, String name) {
        if (p == null || name == null) {
            return 0;
        }
        String norm = normalize(name);
        if (Uaa.tabReady) {
            Object adv = Uaa.getAdvancement(norm);
            if (adv != null) {
                return Uaa.getProgression(adv, p);
            }
        }
        AdvDef def = definitionOf(norm);
        if (def != null) {
            int stored = Vars.getInt(progressKey(p, def), 0);
            Advancement bukkitAdv = getBukkitAdvancement(norm);
            if (bukkitAdv != null && p.getAdvancementProgress(bukkitAdv).isDone()) {
                return Math.max(stored, def.maxProgression());
            }
            return Math.max(0, Math.min(def.maxProgression(), stored));
        }
        return 0;
    }

    /** Skript: {@code getAllCustomAdvancements()} — name → advancement map. */
    public static Map<String, Object> getAllCustomAdvancements() {
        Map<String, Object> out = new LinkedHashMap<>();
        if (Uaa.tabReady) {
            for (Object tab : Uaa.getTabs()) {
                Map<?, ?> advancements = Uaa.advancementMap(tab);
                if (advancements == null) {
                    continue;
                }
                for (Map.Entry<?, ?> e : advancements.entrySet()) {
                    Object key = Uaa.call(e.getValue(), "getKey");
                    if (key != null) {
                        out.put(String.valueOf(key), e.getValue());
                    }
                }
            }
            if (!out.isEmpty()) {
                return out;
            }
        }
        for (AdvDef def : DEFINITIONS) {
            Advancement adv = getBukkitAdvancement(def.namespacedKey());
            if (adv != null) {
                out.put(def.namespacedKey(), adv);
            }
        }
        return out;
    }

    // ------------------------------------------------------------------
    // Native Paper advancement registration & syncing
    // ------------------------------------------------------------------

    @SuppressWarnings("deprecation")
    private void registerNativeAdvancements() {
        int loaded = 0;
        for (AdvDef def : DEFINITIONS) {
            NamespacedKey key = NamespacedKey.fromString(def.namespacedKey());
            if (key == null) {
                continue;
            }
            try {
                Advancement existing = Bukkit.getAdvancement(key);
                if (existing != null) {
                    if (criteriaMatch(existing, def)) {
                        loaded++;
                        continue;
                    }
                    Bukkit.getUnsafe().removeAdvancement(key);
                }
                Advancement created = null;
                try {
                    created = Bukkit.getUnsafe().loadAdvancement(
                            key, buildVanillaAdvancementJson(def, true));
                } catch (Throwable withComponents) {
                    plugin.getLogger().warning("Advancements: retrying '" + def.namespacedKey()
                            + "' without custom_model_data component (" + withComponents.getMessage() + ")");
                    created = Bukkit.getUnsafe().loadAdvancement(
                            key, buildVanillaAdvancementJson(def, false));
                }
                if (created != null || Bukkit.getAdvancement(key) != null) {
                    loaded++;
                }
            } catch (Throwable t) {
                plugin.getLogger().warning("Advancements: failed to register native advancement '"
                        + def.namespacedKey() + "': " + t);
            }
        }
        nativeLoaded = loaded > 0;
        plugin.getLogger().info("BlissMP Advancements: native Paper mode active ("
                + loaded + "/" + DEFINITIONS.size() + " advancements registered).");
    }

    private static boolean criteriaMatch(Advancement existing, AdvDef def) {
        Collection<String> crits = existing.getCriteria();
        int visualMax = visualCriteriaCount(def.maxProgression());
        if (crits.size() != visualMax) {
            return false;
        }
        if (visualMax == 1) {
            return crits.contains("done");
        }
        return crits.contains("p1") && crits.contains("p" + visualMax);
    }

    private static Advancement getBukkitAdvancement(String normalizedKey) {
        NamespacedKey nk = NamespacedKey.fromString(normalizedKey);
        return nk != null ? Bukkit.getAdvancement(nk) : null;
    }

    private static String progressKey(Player p, AdvDef def) {
        return "advprog::" + p.getUniqueId() + "::" + def.key();
    }

    private static void syncNativeAdvancement(Player p, AdvDef def, int exactProgress) {
        Advancement adv = getBukkitAdvancement(def.namespacedKey());
        if (adv == null) {
            return;
        }
        AdvancementProgress prog = p.getAdvancementProgress(adv);
        int visualMax = visualCriteriaCount(def.maxProgression());
        int targetVisual = computeVisualProgress(exactProgress, def.maxProgression(), visualMax);

        if (visualMax == 1) {
            if (targetVisual >= 1) {
                if (!prog.isDone()) {
                    for (String remaining : new ArrayList<>(prog.getRemainingCriteria())) {
                        prog.awardCriteria(remaining);
                    }
                }
            } else if (prog.isDone()) {
                for (String awarded : new ArrayList<>(prog.getAwardedCriteria())) {
                    prog.revokeCriteria(awarded);
                }
            }
            return;
        }

        Set<String> awarded = new HashSet<>(prog.getAwardedCriteria());
        for (int i = 1; i <= visualMax; i++) {
            String crit = "p" + i;
            if (i <= targetVisual) {
                if (!awarded.contains(crit)) {
                    prog.awardCriteria(crit);
                }
            } else if (awarded.contains(crit)) {
                prog.revokeCriteria(crit);
            }
        }
    }

    private void initializePlayer(Player p) {
        if (p == null || !p.isOnline()) {
            return;
        }
        if (Uaa.tabReady) {
            // Updated script waits two seconds; replace any previous login's pending sync.
            UUID id = p.getUniqueId();
            cancelJoinSync(id);
            Object token = joinSessions.begin(id);
            BukkitTask task = Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!joinSessions.finish(id, token)) return;
                joinTasks.remove(id);
                if (!p.isOnline() || Bukkit.getPlayer(id) != p || !Uaa.tabReady) return;
                Uaa.showTabToPlayer(p);
                Uaa.grantRoot(p);
                addProgress(p, "bliss/my_root", 1);
            }, 40L);
            joinTasks.put(id, task);
            return;
        }
        // Native Paper mode: grant root immediately so the Bliss Smp tab is visible in L
        setProgress(p, "bliss/my_root", 1);
        for (AdvDef def : DEFINITIONS) {
            if (def.isRoot()) {
                continue;
            }
            int stored = Vars.getInt(progressKey(p, def), 0);
            if (stored > 0) {
                syncNativeAdvancement(p, def, stored);
            }
        }
    }

    private void cancelJoinSync(UUID id) {
        joinSessions.remove(id);
        BukkitTask task = joinTasks.remove(id);
        if (task != null) task.cancel();
    }

    // ------------------------------------------------------------------
    // UltimateAdvancementAPI tab setup (when plugin is installed)
    // ------------------------------------------------------------------

    private boolean setupUaaBlissTab() {
        if (!Uaa.available) {
            return false;
        }
        try {
            if (Uaa.isTabRegistered(NAMESPACE)) {
                Uaa.unregisterTab(NAMESPACE);
            }
            Object tab = Uaa.createTab(NAMESPACE);

            AdvDef rootDef = DEFINITIONS.get(0);
            Object rootDisplay = Uaa.display(
                    resolveIcon(rootDef), rootDef.title(), rootDef.frame(),
                    rootDef.x(), rootDef.y(), "");
            Object root = Uaa.newRoot(tab, rootDef.key(), rootDisplay, UAA_BACKGROUND);

            Set<Object> children = new HashSet<>();
            for (AdvDef def : DEFINITIONS) {
                if (def.isRoot()) {
                    continue;
                }
                Object disp = Uaa.display(
                        resolveIcon(def), def.title(), def.frame(),
                        def.x(), def.y(), def.description());
                children.add(Uaa.newBase(def.key(), disp, root, def.maxProgression()));
            }

            Uaa.registerAdvancements(tab, root, children);
            Uaa.blissTab = tab;
            Uaa.blissRoot = root;
            Uaa.registerPlayerLoadingHook(tab, root);
            Uaa.tabReady = true;

            for (Player p : Bukkit.getOnlinePlayers()) {
                Uaa.showTabToPlayer(p);
                Uaa.grant(root, p);
            }
            plugin.getLogger().info("BlissMP Advancements: UltimateAdvancementAPI tab registered ("
                    + DEFINITIONS.size() + " advancements).");
            return true;
        } catch (Throwable t) {
            Uaa.tabReady = false;
            plugin.getLogger().warning(
                    "BlissMP Advancements: UltimateAdvancementAPI tab setup failed (" + t
                            + ") — falling back to native Paper 1.21.11 advancements.");
            return false;
        }
    }

    private static ItemStack resolveIcon(AdvDef def) {
        if ("dagger".equals(def.key()) && dagIcon != null) {
            return dagIcon.clone();
        }
        if (def.tempIconVar() != null && Vars.getTemp(def.tempIconVar()) instanceof ItemStack tmp) {
            return tmp.clone();
        }
        return def.iconCmd() != null
                ? icon(def.iconMaterial(), def.iconCmd())
                : new ItemStack(def.iconMaterial());
    }

    private static ItemStack icon(Material material, int cmd) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            Bliss.setCustomModelData(meta, cmd);
            stack.setItemMeta(meta);
        }
        return stack;
    }

    // ------------------------------------------------------------------
    // Events
    // ------------------------------------------------------------------

    private final class AdvListener implements Listener {

        @EventHandler
        public void onAdvancementDone(PlayerAdvancementDoneEvent event) {
            String key = event.getAdvancement().getKey().toString();
            if (key.contains("bliss/dagger") || key.contains("bliss:dagger")) {
                Vars.set("dagg::" + event.getPlayer().getUniqueId(), Boolean.TRUE);
            }
        }

        @EventHandler
        public void onJoin(PlayerJoinEvent event) {
            initializePlayer(event.getPlayer());
        }

        @EventHandler
        public void onQuit(PlayerQuitEvent event) {
            cancelJoinSync(event.getPlayer().getUniqueId());
        }

        @EventHandler(priority = EventPriority.HIGHEST)
        public void onRightClick(PlayerInteractEvent event) {
            if (event.getHand() != org.bukkit.inventory.EquipmentSlot.HAND) {
                return;
            }
            if (event.getAction() != Action.RIGHT_CLICK_AIR
                    && event.getAction() != Action.RIGHT_CLICK_BLOCK) {
                return;
            }
            Player p = event.getPlayer();
            org.bukkit.block.Block target = p.getTargetBlock(null, 5);
            if (target == null || target.getType().isAir()) {
                return;
            }
            if (!p.isSneaking()) {
                return;
            }
            ItemStack held = p.getInventory().getItemInMainHand();
            if (!(held.getType().isAir() || Bliss.isSword(held) || Bliss.isAxe(held))) {
                return;
            }
            ItemStack offhand = p.getInventory().getItemInOffHand();
            boolean itemDenied = event.useItemInHand() == Event.Result.DENY;
            boolean blockDenied = event.getAction() == Action.RIGHT_CLICK_BLOCK
                    && event.useInteractedBlock() == Event.Result.DENY;
            if (!ZipAwayRules.eligible(Bliss.getGem(offhand), Bliss.getEnergy(offhand), itemDenied, blockDenied)) {
                return;
            }
            String below = p.getLocation().getBlock().getRelative(
                    org.bukkit.block.BlockFace.DOWN).getType().name();
            if (!below.toLowerCase(Locale.ROOT).contains("copper")) {
                return;
            }
            if (!target.getType().name().toLowerCase(Locale.ROOT).contains("copper")) {
                return;
            }
            org.bukkit.Location loc = target.getLocation().add(0, 1, 0);
            loc.setYaw(p.getLocation().getYaw());
            loc.setPitch(p.getLocation().getPitch());
            boolean teleported = p.teleport(loc);
            org.bukkit.Location actual = p.getLocation();
            boolean sameWorld = loc.getWorld() != null && loc.getWorld().equals(actual.getWorld());
            double distanceSquared = sameWorld ? loc.distanceSquared(actual) : Double.POSITIVE_INFINITY;
            if (ZipAwayRules.reached(teleported, p.isOnline(), !p.isDead(), sameWorld, distanceSquared)) {
                addProgress(p, "bliss/zip_away", 1);
            }
        }
    }

    // ------------------------------------------------------------------
    // Reflective bridge to UltimateAdvancementAPI
    // ------------------------------------------------------------------

    static final class Uaa {

        static boolean available;
        static boolean tabReady;
        static Object blissTab;
        static Object blissRoot;
        private static boolean attempted;
        private static Object api;

        private static Method mGetAdvancementString;
        private static Method mIsTabRegistered;
        private static Method mUnregisterTab;
        private static Method mCreateTab;
        private static Method mRegister;
        private static Method mShowTabPlayer;
        private static Constructor<?> cDisplay;
        private static Constructor<?> cRoot;
        private static Constructor<?> cBase;
        private static final Map<Class<?>, Map<String, Method>> METHOD_CACHE = new HashMap<>();

        static synchronized void init(Plugin plugin) {
            if (attempted) {
                return;
            }
            attempted = true;
            try {
                Class<?> apiCls = Class.forName(
                        "com.fren_gor.ultimateAdvancementAPI.UltimateAdvancementAPI");
                api = apiCls.getMethod("getInstance", Plugin.class).invoke(null, plugin);
                mGetAdvancementString = apiCls.getMethod("getAdvancement", String.class);
                mIsTabRegistered = apiCls.getMethod("isAdvancementTabRegistered", String.class);
                mUnregisterTab = apiCls.getMethod("unregisterAdvancementTab", String.class);
                mCreateTab = apiCls.getMethod("createAdvancementTab", String.class);

                Class<?> dispCls = Class.forName(
                        "com.fren_gor.ultimateAdvancementAPI.advancement.display.AdvancementDisplay");
                cDisplay = findDisplayCtor(dispCls);
                Class<?> rootCls = Class.forName(
                        "com.fren_gor.ultimateAdvancementAPI.advancement.RootAdvancement");
                cRoot = findRootCtor(rootCls);
                Class<?> baseCls = Class.forName(
                        "com.fren_gor.ultimateAdvancementAPI.advancement.BaseAdvancement");
                cBase = findBaseCtor(baseCls);
                Class<?> tabCls = Class.forName(
                        "com.fren_gor.ultimateAdvancementAPI.advancement.AdvancementTab");
                mRegister = findRegisterMethod(tabCls, rootCls);
                mShowTabPlayer = findShowTabPlayerMethod(tabCls);
                available = true;
            } catch (Throwable t) {
                available = false;
                tabReady = false;
                plugin.getLogger().info(
                        "BlissMP Advancements: UltimateAdvancementAPI not installed — using built-in native Paper 1.21.11 advancements.");
            }
        }

        private static Constructor<?> findRootCtor(Class<?> cls) throws NoSuchMethodException {
            for (Constructor<?> c : cls.getConstructors()) {
                Class<?>[] p = c.getParameterTypes();
                if (p.length == 4 && p[1] == String.class && p[3] == String.class) {
                    return c;
                }
            }
            throw new NoSuchMethodException(cls.getName() + " ctor(tab, String, display, String)");
        }

        private static Constructor<?> findBaseCtor(Class<?> cls) throws NoSuchMethodException {
            for (Constructor<?> c : cls.getConstructors()) {
                Class<?>[] p = c.getParameterTypes();
                if (p.length == 4 && p[0] == String.class
                        && (p[3] == int.class || p[3] == Integer.class)) {
                    return c;
                }
            }
            throw new NoSuchMethodException(cls.getName() + " ctor(String, display, parent, int)");
        }

        private static Method findRegisterMethod(Class<?> tabCls, Class<?> rootCls)
                throws NoSuchMethodException {
            for (Method m : tabCls.getMethods()) {
                if (!m.getName().equals("registerAdvancements") || m.getParameterCount() != 2) {
                    continue;
                }
                Class<?>[] p = m.getParameterTypes();
                if (p[0].isAssignableFrom(rootCls)
                        && (Collection.class.isAssignableFrom(p[1])
                        || Set.class.isAssignableFrom(p[1]))) {
                    return m;
                }
            }
            throw new NoSuchMethodException(tabCls.getName() + ".registerAdvancements(Root, Set)");
        }

        private static Method findShowTabPlayerMethod(Class<?> tabCls) throws NoSuchMethodException {
            for (Method m : tabCls.getMethods()) {
                if (m.getName().equals("showTab") && m.getParameterCount() == 1
                        && m.getParameterTypes()[0] == Player.class) {
                    return m;
                }
            }
            for (Method m : tabCls.getMethods()) {
                if (m.getName().equals("showTab") && m.getParameterCount() == 1
                        && m.getParameterTypes()[0].isArray()) {
                    return m;
                }
            }
            throw new NoSuchMethodException(tabCls.getName() + ".showTab(Player)");
        }

        /**
         * Matches UAA's {@code (ItemStack, String, AdvancementFrameType, boolean,
         * boolean, float, float, String...|List)} constructor (supports both float
         * and int coordinate overloads).
         */
        private static Constructor<?> findDisplayCtor(Class<?> cls)
                throws NoSuchMethodException {
            for (Constructor<?> c : cls.getConstructors()) {
                Class<?>[] p = c.getParameterTypes();
                if (p.length == 8
                        && p[0].isAssignableFrom(ItemStack.class)
                        && p[1] == String.class
                        && (p[2].isEnum() || p[2].getSimpleName().contains("Frame"))
                        && p[3] == boolean.class && p[4] == boolean.class
                        && isNumericCoord(p[5]) && isNumericCoord(p[6])) {
                    return c;
                }
            }
            for (Constructor<?> c : cls.getConstructors()) {
                Class<?>[] p = c.getParameterTypes();
                if (p.length == 8
                        && p[0] == Material.class
                        && p[1] == String.class
                        && p[3] == boolean.class && p[4] == boolean.class
                        && isNumericCoord(p[5]) && isNumericCoord(p[6])) {
                    return c;
                }
            }
            throw new NoSuchMethodException(cls.getName() + " display ctor");
        }

        private static boolean isNumericCoord(Class<?> c) {
            return c == float.class || c == Float.class
                    || c == int.class || c == Integer.class
                    || c == double.class || c == Double.class;
        }

        private static Object coerceCoord(Class<?> target, float value) {
            if (target == float.class || target == Float.class) {
                return value;
            }
            if (target == double.class || target == Double.class) {
                return (double) value;
            }
            return (int) Math.round(value);
        }

        // ---- calls -----------------------------------------------------

        static Object call(Object target, String name, Object... args) {
            if (target == null) {
                return null;
            }
            try {
                Map<String, Method> cache = METHOD_CACHE.computeIfAbsent(
                        target.getClass(), c -> new HashMap<>());
                Method m = cache.get(name + "/" + args.length);
                if (m == null) {
                    for (Method candidate : target.getClass().getMethods()) {
                        if (candidate.getName().equals(name)
                                && candidate.getParameterCount() == args.length
                                && compatible(candidate.getParameterTypes(), args)) {
                            m = candidate;
                            break;
                        }
                    }
                    if (m == null) {
                        return null;
                    }
                    cache.put(name + "/" + args.length, m);
                }
                return m.invoke(target, args);
            } catch (Throwable t) {
                return null;
            }
        }

        private static boolean compatible(Class<?>[] params, Object[] args) {
            for (int i = 0; i < params.length; i++) {
                if (args[i] == null) {
                    continue;
                }
                Class<?> pt = params[i];
                if (pt.isPrimitive()) {
                    if (!(args[i] instanceof Number || args[i] instanceof Boolean)) {
                        return false;
                    }
                } else if (!pt.isInstance(args[i])) {
                    return false;
                }
            }
            return true;
        }

        static Object getAdvancement(String normalized) {
            if (!tabReady) {
                return null;
            }
            try {
                return mGetAdvancementString.invoke(api, normalized);
            } catch (Throwable t) {
                return null;
            }
        }

        static boolean isGranted(Object adv, Player p) {
            Object r = call(adv, "isGranted", p);
            return r instanceof Boolean b && b;
        }

        static int getProgression(Object adv, Player p) {
            Object r = call(adv, "getProgression", p);
            return r instanceof Number n ? n.intValue() : 0;
        }

        static int getMaxProgression(Object adv) {
            Object r = call(adv, "getMaxProgression");
            return r instanceof Number n ? n.intValue() : 0;
        }

        static void setProgression(Object adv, Player p, int value) {
            call(adv, "setProgression", p, value);
        }

        static boolean isTabRegistered(String name) {
            try {
                Object r = mIsTabRegistered.invoke(api, name);
                return r instanceof Boolean b && b;
            } catch (Throwable t) {
                return false;
            }
        }

        static Object unregisterTab(String name) throws Throwable {
            return mUnregisterTab.invoke(api, name);
        }

        static Object createTab(String name) throws Throwable {
            return mCreateTab.invoke(api, name);
        }

        @SuppressWarnings({"unchecked", "rawtypes"})
        static Object display(ItemStack icon, String title, String frame,
                              float x, float y, String description) throws Throwable {
            Object frameObj = Enum.valueOf(
                    (Class<Enum>) Class.forName(
                            "com.fren_gor.ultimateAdvancementAPI.advancement.display"
                                    + ".AdvancementFrameType"),
                    frame);
            String legacyTitle = Text.legacySection(title);
            String legacyDesc = description == null || description.isEmpty()
                    ? "" : Text.legacySection(description);
            Class<?>[] p = cDisplay.getParameterTypes();
            Object iconArg = p[0] == Material.class ? icon.getType() : icon;
            Class<?> last = p[p.length - 1];
            Object descArg;
            if (last.isArray() && last.getComponentType() == String.class) {
                descArg = legacyDesc.isEmpty() ? new String[0] : new String[]{legacyDesc};
            } else {
                descArg = legacyDesc.isEmpty() ? List.of() : List.of(legacyDesc);
            }
            return cDisplay.newInstance(
                    iconArg, legacyTitle, frameObj,
                    true, true,
                    coerceCoord(p[5], x), coerceCoord(p[6], y),
                    descArg);
        }

        static Object newRoot(Object tab, String key, Object display, String texture)
                throws Throwable {
            return cRoot.newInstance(tab, key, display, texture);
        }

        static Object newBase(String key, Object display, Object root, int max)
                throws Throwable {
            return cBase.newInstance(key, display, root, max);
        }

        static void registerAdvancements(Object tab, Object root,
                                         Set<?> advancements) throws Throwable {
            mRegister.invoke(tab, root, advancements);
        }

        static void grant(Object root, Player p) {
            call(root, "grant", p);
        }

        static void grantRoot(Player p) {
            if (blissRoot != null && p != null) {
                grant(blissRoot, p);
            }
        }

        static void showTabToPlayer(Player p) {
            if (blissTab == null || p == null || mShowTabPlayer == null) {
                return;
            }
            try {
                if (mShowTabPlayer.getParameterTypes()[0].isArray()) {
                    mShowTabPlayer.invoke(blissTab, (Object) new Player[]{p});
                } else {
                    mShowTabPlayer.invoke(blissTab, p);
                }
            } catch (Throwable ignored) {
                // best effort
            }
        }

        /** Registers UAA's PlayerLoadingCompletedEvent so joining players immediately see the tab. */
        static void registerPlayerLoadingHook(Object tab, Object root) {
            try {
                Object eventMgr = call(tab, "getEventManager");
                if (eventMgr == null) {
                    return;
                }
                Class<?> evCls = Class.forName(
                        "com.fren_gor.ultimateAdvancementAPI.events.PlayerLoadingCompletedEvent");
                Consumer<Object> handler = ev -> {
                    Object pl = call(ev, "getPlayer");
                    if (pl instanceof Player player && player.isOnline()) {
                        showTabToPlayer(player);
                        grant(root, player);
                    }
                };
                for (Method m : eventMgr.getClass().getMethods()) {
                    if (m.getName().equals("register") && m.getParameterCount() == 3) {
                        Class<?>[] pt = m.getParameterTypes();
                        if (pt[1] == Class.class && pt[2].isAssignableFrom(Consumer.class)) {
                            m.invoke(eventMgr, tab, evCls, handler);
                            return;
                        }
                    }
                }
            } catch (Throwable ignored) {
                // PlayerJoinEvent delayed fallback handles showing the tab
            }
        }

        static List<Object> getTabs() {
            List<Object> out = new ArrayList<>();
            if (!tabReady) {
                return out;
            }
            try {
                Object tabs = call(api, "getTabs");
                if (tabs instanceof Iterable<?> it) {
                    it.forEach(out::add);
                }
            } catch (Throwable ignored) {
                // best effort
            }
            return out;
        }

        static Map<?, ?> advancementMap(Object tab) {
            try {
                Field f = tab.getClass().getField("advancements");
                Object v = f.get(tab);
                if (v instanceof Map<?, ?> m) {
                    return m;
                }
            } catch (Throwable ignored) {
                // try getter
            }
            Object v = call(tab, "getAdvancements");
            return v instanceof Map<?, ?> m ? m : null;
        }
    }
}
