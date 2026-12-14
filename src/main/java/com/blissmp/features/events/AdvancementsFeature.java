package com.blissmp.features.events;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.features.BlissGemOps;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.advancement.Advancement;
import org.bukkit.advancement.AdvancementProgress;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerAdvancementDoneEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.block.Action;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Conversion of {@code Events and Lore/advancements.sk} — the Bliss
 * advancement tab, the custom progress effects used across every gem script,
 * and the join/right-click progression events.
 *
 * <p>The original drives <b>UltimateAdvancementAPI</b>
 * ({@code com.fren_gor.ultimateAdvancementAPI}) through skript-reflect. That
 * plugin is not available to the offline build, so this port talks to it
 * through a probing reflective bridge: when the API classes are present at
 * runtime the tab, displays and progression are created exactly as in the
 * script (soft-depend in plugin.yml); when they are absent the tab setup is
 * skipped with one warning and every progression call falls back to the
 * vanilla {@link BlissGemOps#advance(Player, String)} path used by the rest
 * of the conversion.</p>
 *
 * <p>Preserved quirks: {@code on load} order (API instance → dagger icon →
 * tab), the {@code {-upgrader}}/{@code {-trader}} icon fallbacks (those temp
 * variables can never be set at enable time, so the defaults always apply),
 * bare conditions guarding the statements that follow them, the
 * {@code min(maxProgression, …)} clamp on every progress change, case-
 * insensitive {@code contains "copper"} checks on the zip-away right click,
 * and {@code {dagg::uuid}} being written from the vanilla
 * {@link PlayerAdvancementDoneEvent} (exactly what Skript's
 * {@code on advancement done} listens to).</p>
 */
public final class AdvancementsFeature implements Feature {

    /** Dagger-icon temp from the script's on-load (nautilus shell CMD 230). */
    private static ItemStack dagIcon;

    private BlissMP plugin;
    private Listener listener;

    @Override
    public String name() {
        return "Events and Lore/advancements.sk";
    }

    @Override
    public void enable(BlissMP plugin) {
        this.plugin = plugin;
        Uaa.init(plugin);
        // on load: {-dag} then setupBlissTab()
        dagIcon = new ItemStack(Material.NAUTILUS_SHELL);
        var meta = dagIcon.getItemMeta();
        if (meta != null) {
            meta.setCustomModelData(230);
            dagIcon.setItemMeta(meta);
        }
        setupBlissTab();
        listener = new AdvListener();
        plugin.getServer().getPluginManager().registerEvents(listener, plugin);
    }

    @Override
    public void disable() {
        if (listener != null) {
            HandlerList.unregisterAll(listener);
            listener = null;
        }
    }

    // ------------------------------------------------------------------
    // normalized name (replace all "/" with ":")
    // ------------------------------------------------------------------

    private static String normalize(String name) {
        return name.replace('/', ':');
    }

    // ------------------------------------------------------------------
    // public helpers (the script's functions and custom effects)
    // ------------------------------------------------------------------

    /** Skript: {@code hasAdvancement(player, advancement)}. */
    public static boolean hasAdvancement(Player p, String name) {
        Object adv = Uaa.getAdvancement(normalize(name));
        if (adv == null) {
            return false;
        }
        return Uaa.isGranted(adv, p);
    }

    /** Skript effect: {@code set [the] progress … to %integer%}. */
    public static boolean setProgress(Player p, String name, int value) {
        Object adv = Uaa.getAdvancement(normalize(name));
        if (adv == null) {
            return false;
        }
        int max = Uaa.getMaxProgression(adv);
        Uaa.setProgression(adv, p, Math.min(max, value));
        return true;
    }

    /** Skript effect: {@code add %integer% to [the] progress …}. */
    public static boolean addProgress(Player p, String name, int amount) {
        Object adv = Uaa.getAdvancement(normalize(name));
        if (adv == null) {
            return false;
        }
        int current = Uaa.getProgression(adv, p);
        int max = Uaa.getMaxProgression(adv);
        Uaa.setProgression(adv, p, Math.min(max, current + amount));
        return true;
    }

    /** Skript: {@code getAdvancementTitle(name)}. */
    public static String getAdvancementTitle(String name) {
        Object adv = Uaa.getAdvancement(normalize(name));
        if (adv == null) {
            return "";
        }
        Object display = Uaa.call(adv, "getDisplay");
        Object title = display == null ? null : Uaa.call(display, "getTitle");
        if (title == null) {
            return "";
        }
        return title instanceof net.kyori.adventure.text.Component c
                ? Text.plain(c) : String.valueOf(title);
    }

    /** Skript: {@code getAdvancementProgress(player, name)}. */
    public static int getAdvancementProgress(Player p, String name) {
        Object adv = Uaa.getAdvancement(normalize(name));
        if (adv == null) {
            return 0;
        }
        return Uaa.getProgression(adv, p);
    }

    /** Skript: {@code getAllCustomAdvancements()} — name → advancement map. */
    public static Map<String, Object> getAllCustomAdvancements() {
        Map<String, Object> out = new HashMap<>();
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
        return out;
    }

    // ------------------------------------------------------------------
    // setupBlissTab
    // ------------------------------------------------------------------

    private void setupBlissTab() {
        if (!Uaa.available) {
            return; // warned once during init
        }
        try {
            if (Uaa.isTabRegistered("bliss")) {
                Uaa.unregisterTab("bliss");
            }
            Object tab = Uaa.createTab("bliss");

            // root
            Object rootDisplay = Uaa.display(
                    icon(Material.PRISMARINE_SHARD, 4),
                    "<dark_purple>Bliss Smp", "TASK", 0, 7, "");
            Object root = Uaa.newRoot(tab, "my_root", rootDisplay,
                    "textures/block/deepslate_tiles.png");

            Map<String, Object> advs = new HashMap<>();
            advs.put("shattered", Uaa.newBase("shattered",
                    Uaa.display(icon(Material.AMETHYST_SHARD, 100),
                            "Shattered", "TASK", 1, 5,
                            "<gray>Reach the broken gem status"), root, 1));
            ItemStack upgraderIcon = Vars.getTemp("upgrader") instanceof ItemStack u
                    ? u.clone() : new ItemStack(Material.NETHER_STAR);
            ItemStack traderIcon = Vars.getTemp("trader") instanceof ItemStack t
                    ? t.clone() : new ItemStack(Material.ENDER_PEARL);
            advs.put("next_level", Uaa.newBase("next_level",
                    Uaa.display(upgraderIcon,
                            "The next level", "TASK", 2, 6,
                            "<green>Upgrade your gem with a upgrade item"), root, 1));
            advs.put("trader", Uaa.newBase("trader",
                    Uaa.display(traderIcon,
                            "Time for a change", "TASK", 1, 6,
                            "<green>Switch your gem with a trader"), root, 1));
            advs.put("restoration", Uaa.newBase("restoration",
                    Uaa.display(icon(Material.NAUTILUS_SHELL, 210),
                            "Reawakening", "TASK", 2, 5,
                            "<green>Sucessfully complete a restoration ritual"), root, 1));
            advs.put("overflowing", Uaa.newBase("overflowing",
                    Uaa.display(icon(Material.NAUTILUS_SHELL, 300),
                            "Overflowing", "TASK", 1, 4,
                            "<green>Achieve pristine +5 energy status"), root, 1));
            advs.put("repair", Uaa.newBase("repair",
                    Uaa.display(icon(Material.NAUTILUS_SHELL, 200),
                            "Good As New", "TASK", 1, 3,
                            "<green>Fully use a Repair Kit"), root, 1));
            advs.put("phase", Uaa.newBase("phase",
                    Uaa.display(new ItemStack(Material.TOTEM_OF_UNDYING),
                            "Saved by the dice", "TASK", 1, 8,
                            "<green>Avoid death with an astra phase"), root, 1));
            // {-dag} is set right before setupBlissTab in on load → CMD 230
            advs.put("dagger", Uaa.newBase("dagger",
                    Uaa.display(dagIcon != null ? dagIcon
                                    : icon(Material.NAUTILUS_SHELL, 230),
                            "Piercing precesion", "TASK", 2, 8,
                            "<green>Hit a player with 5 consecutive daggers"), root, 5));
            advs.put("zip_away", Uaa.newBase("zip_away",
                    Uaa.display(new ItemStack(Material.COPPER_BLOCK),
                            "Zip Away", "CHALLENGE", 1, 9,
                            "<dark_purple>Travel across 1000 copper block"), root, 1000));
            advs.put("flux", Uaa.newBase("flux",
                    Uaa.display(new ItemStack(Material.LIGHTNING_ROD),
                            "Overcharged", "CHALLENGE", 2, 9,
                            "<dark_purple>Fill 100% capacity of your watt cell"), root, 100));
            advs.put("puff", Uaa.newBase("puff",
                    Uaa.display(icon(Material.AMETHYST_SHARD, 5),
                            "Almost Fell From Grace", "CHALLENGE", 1, 10,
                            "<dark_purple>Prevent 30,000 points of fall damage because of a Puff Gem"),
                    root, 30000));
            advs.put("track", Uaa.newBase("track",
                    Uaa.display(new ItemStack(Material.RABBIT_STEW),
                            "It's Rabbit Season", "GOAL", 1, 11,
                            "<green>Track a player with strength ability 17 times"), root, 17));
            advs.put("wealth", Uaa.newBase("wealth",
                    Uaa.display(new ItemStack(Material.ENCHANTING_TABLE),
                            "Boundry Break", "GOAL", 1, 12,
                            "<green>Use Wealth Gem's Amplification power to break enchantment limit"),
                    root, 1));

            Uaa.registerAdvancements(tab, root, new HashSet<>(advs.values()));
            for (Player p : Bukkit.getOnlinePlayers()) {
                Uaa.grant(root, p);
            }
            Uaa.showTab(tab, Bukkit.getOnlinePlayers());
        } catch (Throwable t) {
            plugin.getLogger().warning(
                    "advancements.sk: UltimateAdvancementAPI tab setup failed: " + t);
        }
    }

    private static ItemStack icon(Material material, int cmd) {
        ItemStack stack = new ItemStack(material);
        var meta = stack.getItemMeta();
        if (meta != null) {
            meta.setCustomModelData(cmd);
            stack.setItemMeta(meta);
        }
        return stack;
    }

    // ------------------------------------------------------------------
    // events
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
        public void onJoin(org.bukkit.event.player.PlayerJoinEvent event) {
            // add 1 to progress of "bliss/my_root" for player
            if (!addProgress(event.getPlayer(), "bliss/my_root", 1)) {
                BlissGemOps.advance(event.getPlayer(), "bliss:my_root");
            }
        }

        @EventHandler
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
                return; // target block is set → guard
            }
            // if all: …
            if (!p.isSneaking()) {
                return;
            }
            ItemStack held = p.getInventory().getItemInMainHand();
            if (!(held.getType().isAir() || Bliss.isSword(held) || Bliss.isAxe(held))) {
                return; // handCheck
            }
            Integer offhandEnergy = Bliss.getEnergy(p.getInventory().getItemInOffHand());
            if (offhandEnergy == null || offhandEnergy <= 3) {
                return;
            }
            if (!Bliss.isWieldingGemOrGold(p.getInventory().getItemInOffHand(), "flux")) {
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
            p.teleport(loc);
            if (!addProgress(p, "bliss/zip_away", 1)) {
                BlissGemOps.advance(p, "bliss:zip_away");
            }
        }
    }

    // ------------------------------------------------------------------
    // reflective bridge to UltimateAdvancementAPI
    // ------------------------------------------------------------------

    static final class Uaa {

        static boolean available;
        private static boolean attempted;
        private static Plugin owner;
        private static Object api;

        private static Method mGetAdvancement;
        private static Method mIsTabRegistered;
        private static Method mUnregisterTab;
        private static Method mCreateTab;
        private static Method mRegister;
        private static Method mShowTab;
        private static Constructor<?> cDisplay;
        private static Constructor<?> cRoot;
        private static Constructor<?> cBase;
        private static final Map<Class<?>, Map<String, Method>> METHOD_CACHE = new HashMap<>();

        static synchronized void init(Plugin plugin) {
            if (attempted) {
                return;
            }
            attempted = true;
            owner = plugin;
            try {
                Class<?> apiCls = Class.forName(
                        "com.fren_gor.ultimateAdvancementAPI.UltimateAdvancementAPI");
                api = apiCls.getMethod("getInstance", Plugin.class).invoke(null, plugin);
                mGetAdvancement = find(apiCls, "getAdvancement", 1);
                mIsTabRegistered = find(apiCls, "isAdvancementTabRegistered", 1);
                mUnregisterTab = find(apiCls, "unregisterAdvancementTab", 1);
                mCreateTab = find(apiCls, "createAdvancementTab", 1);

                Class<?> dispCls = Class.forName(
                        "com.fren_gor.ultimateAdvancementAPI.advancement.display.AdvancementDisplay");
                cDisplay = findDisplayCtor(dispCls);
                Class<?> rootCls = Class.forName(
                        "com.fren_gor.ultimateAdvancementAPI.advancement.RootAdvancement");
                cRoot = findCtor(rootCls, 4);
                Class<?> baseCls = Class.forName(
                        "com.fren_gor.ultimateAdvancementAPI.advancement.BaseAdvancement");
                cBase = findCtor(baseCls, 4);
                Class<?> tabCls = Class.forName(
                        "com.fren_gor.ultimateAdvancementAPI.advancement.AdvancementTab");
                mRegister = find(tabCls, "registerAdvancements", 2);
                mShowTab = find(tabCls, "showTab", 1);
                available = true;
            } catch (Throwable t) {
                available = false;
                plugin.getLogger().warning(
                        "advancements.sk: UltimateAdvancementAPI not present — Bliss tab "
                                + "disabled, progression falls back to vanilla advancements ("
                                + t + ")");
            }
        }

        private static Method find(Class<?> cls, String name, int params)
                throws NoSuchMethodException {
            for (Method m : cls.getMethods()) {
                if (m.getName().equals(name) && m.getParameterCount() == params) {
                    return m;
                }
            }
            throw new NoSuchMethodException(cls.getName() + "." + name);
        }

        private static Constructor<?> findCtor(Class<?> cls, int params)
                throws NoSuchMethodException {
            for (Constructor<?> c : cls.getConstructors()) {
                if (c.getParameterCount() == params) {
                    return c;
                }
            }
            throw new NoSuchMethodException(cls.getName() + " ctor(" + params + ")");
        }

        /**
         * {@code (ItemStack, String title, FrameType, boolean, boolean, int, int,
         * String…|List)} — the last argument is a varargs String[] or a List.
         */
        private static Constructor<?> findDisplayCtor(Class<?> cls)
                throws NoSuchMethodException {
            for (Constructor<?> c : cls.getConstructors()) {
                Class<?>[] p = c.getParameterTypes();
                if (p.length >= 7
                        && p[0].isAssignableFrom(ItemStack.class)
                        && p[1] == String.class
                        && (p[2].isEnum() || p[2].getSimpleName().contains("Frame"))
                        && p[3] == boolean.class && p[4] == boolean.class
                        && (p[5] == int.class || p[5] == Integer.class)
                        && (p[6] == int.class || p[6] == Integer.class)) {
                    return c;
                }
            }
            // some builds put the frame first or use Material — widen the search
            for (Constructor<?> c : cls.getConstructors()) {
                Class<?>[] p = c.getParameterTypes();
                if (p.length >= 7 && p[1] == String.class
                        && p[3] == boolean.class && p[4] == boolean.class) {
                    return c;
                }
            }
            throw new NoSuchMethodException(cls.getName() + " display ctor");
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
                    m = null;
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
            if (!available) {
                return null;
            }
            try {
                return mGetAdvancement.invoke(api, normalized);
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

        static Object display(ItemStack icon, String title, String frame,
                              int x, int y, String description) throws Throwable {
            Object frameObj = Enum.valueOf(
                    (Class<Enum>) Class.forName(
                            "com.fren_gor.ultimateAdvancementAPI.advancement.display"
                                    + ".AdvancementFrameType"),
                    frame);
            String legacyTitle = Text.legacySection(title);
            String legacyDesc = description == null || description.isEmpty()
                    ? "" : Text.legacySection(description);
            Class<?>[] p = cDisplay.getParameterTypes();
            Class<?> last = p[p.length - 1];
            Object descArg;
            if (last.isArray() && last.getComponentType() == String.class) {
                descArg = legacyDesc.isEmpty() ? new String[0] : new String[]{legacyDesc};
            } else {
                descArg = legacyDesc.isEmpty() ? List.of() : List.of(legacyDesc);
            }
            // (icon, title, frame, true, true, x, y, desc)
            return cDisplay.newInstance(icon, legacyTitle, frameObj,
                    true, true, x, y, descArg);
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
                                         Collection<?> advancements) throws Throwable {
            mRegister.invoke(tab, root, advancements);
        }

        static void grant(Object root, Player p) {
            call(root, "grant", p);
        }

        static void showTab(Object tab, Collection<? extends Player> players) {
            try {
                Class<?>[] p = mShowTab.getParameterTypes();
                if (p.length == 1 && p[0].isArray()) {
                    mShowTab.invoke(tab, (Object) players.toArray());
                } else {
                    mShowTab.invoke(tab, players);
                }
            } catch (Throwable ignored) {
                // best effort
            }
        }

        static List<Object> getTabs() {
            List<Object> out = new ArrayList<>();
            if (!available) {
                return out;
            }
            try {
                Method m = find(api.getClass(), "getTabs", 0);
                Object tabs = m.invoke(api);
                if (tabs instanceof Iterable<?> it) {
                    it.forEach(out::add);
                }
            } catch (Throwable ignored) {
                // best effort
            }
            return out;
        }

        @SuppressWarnings("unchecked")
        static Map<?, ?> advancementMap(Object tab) {
            // Skript accesses the public field `advancements`; fall back to a getter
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
