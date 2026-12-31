package com.blissmp.features.dev;

import com.blissmp.BlissMP;
import com.blissmp.commands.CommandManager;
import com.blissmp.Feature;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import com.blissmp.managers.Vars;
import com.destroystokyo.paper.event.player.PlayerArmorChangeEvent;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntitySpawnEvent;
import org.bukkit.event.entity.EntityTeleportEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Java port of {@code Dev/lost_souls.sk} — the Progression 4 "Lost Souls" event:
 * a timed story sequence with synchronized song subtitles, then a persistent
 * particle compass beacon (spinning cached rings, cherry-blossom outline,
 * galaxy core, direction needles) that tracks the three soul villagers or the
 * players carrying their tracker items, with altitude proximity hints.
 * Particle velocity packets (Skript "with a velocity of …") have no Bukkit API —
 * spawned static at the same offsets, animated per tick instead.
 */
public class LostSoulsFeature implements Feature {

    /* Script options ({@…}) */
    static final int SONG_TICKS = 504;
    static final double BEACON_HEIGHT = 10.0;
    static final double NEEDLE_MIN = 4.0;
    static final double NEEDLE_MAX = 10.0;
    static final double NEEDLE_STRETCH = 0.05;
    static final double HINT_RANGE = 100.0;
    static final double GALAXY_SPEED = 0.0025;

    /* Static story data (on load) */
    static final String[] LINE_TEXT = {
            null,
            "we are the last of our kind.",
            "three souls who yet remain",
            "find us",
            "before all is truly lost",
            "we beg of you",
            "rise against our captors",
            "and restore what once was",
            "do not falter",
            "do not be swayed by the shimmer of emeralds",
            "or our super duper",
            "really...",
            "crazy good trades..",
            "You",
            "Hold the hope of our people",
            "bring us home",
            "and rekindle the spirit of the villages"
    };
    static final int[] LINE_TICK = {
            0, 0, 35, 75, 95, 135, 155, 190, 225, 245, 290, 325, 340, 375, 390, 425, 445
    };
    static final Color[] SOUL_COLOR = {
            null,
            Color.fromRGB(210, 230, 255),
            Color.fromRGB(140, 255, 200),
            Color.fromRGB(255, 170, 255)
    };

    /* Event/session state */
    static volatile boolean compassActive;
    static volatile boolean active;          // song session
    static volatile boolean beginningActive;
    static int elapsed;
    static int lineIndex;

    /* Cached geometry: ring id 1..6 → 90 points of {x,y,z}; cherry 360 points */
    static final Map<Integer, double[][]> RINGS = new ConcurrentHashMap<>();
    static final double[][] CHERRY = new double[360][3];

    /* Live compass state */
    static final double[] SPIN = new double[7];
    static double outline;
    static int coreTick;
    static double corePhase;
    static Location core;

    /* Soul entities / carriers */
    static final Map<Integer, Entity> SOUL = new ConcurrentHashMap<>();
    static final Map<Integer, Player> CARRIER = new ConcurrentHashMap<>();
    static final LostSoulRefreshQueue CARRIER_QUEUED = new LostSoulRefreshQueue();
    static final Set<UUID> PLACE_SCAN_QUEUED = ConcurrentHashMap.newKeySet();
    static final Set<UUID> PENDING_VILLAGER = ConcurrentHashMap.newKeySet();
    static final Map<UUID, String> HINT_STATE = new ConcurrentHashMap<>();

    static int songTask = -1;

    @Override
    public String name() {
        return "Dev/lost_souls.sk";
    }

    @Override
    public void enable(BlissMP plugin) {
        cacheLostSoulRing(1, 5, 5, 35);
        cacheLostSoulRing(2, 5, 5, 35);
        cacheLostSoulRing(3, 7, 7, -35);
        cacheLostSoulRing(4, 7, 7, -35);
        cacheLostSoulRing(5, 9, 9, -25);
        cacheLostSoulRing(6, 9, 9, -25);
        cacheLostSoulCherry();

        listener = new Handler();
        Bukkit.getPluginManager().registerEvents(listener, plugin);

        plugin.getCommands().register(new LostSoulsCommand(), "lostsouls", "blissgems:lostsouls");
        plugin.getCommands().register(new LostSoulsDashCommand(), "lost-souls");

        // every 1 tick: marker square trail (Skript velocity trails → static, per-tick)
        scheduledTasks.add(Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (!compassActive || core == null) return;
            Location m = beacon();
            if (m == null) return;
            Location a = m.clone().add(-1.5, 0.12, -1.5);
            Location b = m.clone().add(1.5, 0.12, -1.5);
            Location c = m.clone().add(1.5, 0.12, 1.5);
            Location d = m.clone().add(-1.5, 0.12, 1.5);
            trail(a, b);
            trail(b, c);
            trail(c, d);
            trail(d, a);
        }, 1L, 1L));

        // every 1 tick: rings, cherry outline, core, needles
        scheduledTasks.add(Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (!compassActive || core == null) return;
            Location loc = core;

            drawCompassRing(1, false, loc, SPIN[1]);   SPIN[1] -= 0.3438;
            drawCompassRing(2, true, loc, SPIN[2]);    SPIN[2] += 0.4584;
            drawCompassRing(3, false, loc, SPIN[3]);   SPIN[3] += 0.3438;
            drawCompassRing(4, true, loc, SPIN[4]);    SPIN[4] -= 0.2292;
            drawCompassRing(5, true, loc, SPIN[5]);    SPIN[5] += 0.1146;
            drawCompassRing(6, false, loc, SPIN[6]);   SPIN[6] -= 0.3438;
            for (int i = 1; i <= 6; i++) {
                if (SPIN[i] > 360) SPIN[i] -= 360;
                if (SPIN[i] < -360) SPIN[i] += 360;
            }

            drawLostSoulsCherry(loc, (int) outline);
            outline += 2;

            coreTick++;
            if (coreTick >= 4) {
                coreTick = 0;
                tickLostSoulsCore(loc);
            }

            for (int i = 1; i <= 3; i++) {
                Entity target = lostSoulTarget(i);
                if (target != null && target.isValid()) {
                    drawSoulNeedle(loc, target.getLocation(), SOUL_COLOR[i], target);
                }
            }
        }, 1L, 1L));

        // every 5 ticks: rescan missing souls nearby
        scheduledTasks.add(Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (!compassActive) return;
            Location b = beacon();
            if (b == null) return;
            boolean missing = false;
            for (int i = 1; i <= 3; i++) {
                Entity s = SOUL.get(i);
                if (s == null) missing = true;
                else if (!s.isValid()) { SOUL.remove(i); missing = true; }
            }
            if (missing) {
                for (Entity e : b.getWorld().getNearbyEntities(new BoundingBox(
                        b.getX() - 64, b.getY() - 64, b.getZ() - 64,
                        b.getX() + 64, b.getY() + 64, b.getZ() + 64))) {
                    if (e instanceof Villager v && inSoulRange(b, v, 64)) registerLostSoulVillager(v);
                }
            }
        }, 5L, 5L));

        // every 40 ticks: rescan missing souls very far
        scheduledTasks.add(Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (!compassActive) return;
            Location b = beacon();
            if (b == null) return;
            boolean missing = false;
            for (int i = 1; i <= 3; i++) {
                Entity s = SOUL.get(i);
                if (s == null) missing = true;
                else if (!s.isValid()) { SOUL.remove(i); missing = true; }
            }
            if (missing) {
                for (Villager v : b.getWorld().getEntitiesByClass(Villager.class)) {
                    if (inSoulRange(b, v, 2000)) registerLostSoulVillager(v);
                }
            }
        }, 40L, 40L));
    }

    private Listener listener;
    private final List<org.bukkit.scheduler.BukkitTask> scheduledTasks = new ArrayList<>();

    @Override
    public void disable() {
        if (listener != null) {
            HandlerList.unregisterAll(listener);
            listener = null;
        }
        for (org.bukkit.scheduler.BukkitTask t : scheduledTasks) {
            if (t != null && !t.isCancelled()) t.cancel();
        }
        scheduledTasks.clear();
        if (songTask != -1) {
            Bukkit.getScheduler().cancelTask(songTask);
            songTask = -1;
        }
        active = false;
        compassActive = false;
        beginningActive = false;
        core = null;
        SOUL.clear();
        CARRIER.clear();
        CARRIER_QUEUED.clear();
        PLACE_SCAN_QUEUED.clear();
        PENDING_VILLAGER.clear();
        HINT_STATE.clear();
    }

    /* ------------------------------------------------------------------ */
    /* Vars-backed shared locations (blissdev also writes these)          */
    /* ------------------------------------------------------------------ */

    static Location beacon() {
        Object o = Vars.getTemp("-lostsouls::beacon");
        if (o instanceof Location l && l.getWorld() != null) return l;
        Location saved = Vars.getLocation("lostsouls::beacon");
        if (saved != null && saved.getWorld() != null) {
            Vars.setTemp("-lostsouls::beacon", saved);
            return saved;
        }
        return null;
    }

    static Location markerCenter() {
        Object o = Vars.getTemp("-lostsouls::markerCenter");
        if (o instanceof Location l && l.getWorld() != null) return l;
        return beacon();
    }

    static void setBeacon(Location l) {
        Vars.setTemp("-lostsouls::beacon", l);
        Vars.setTemp("-lostsouls::markerActive", true);
        Vars.setTemp("-lostsouls::markerCenter", l);
        Vars.set("lostsouls::beacon", l);
    }

    /* ------------------------------------------------------------------ */
    /* Commands                                                            */
    /* ------------------------------------------------------------------ */

    static final class LostSoulsCommand implements CommandManager.CommandHandler {
        @Override
        public boolean execute(CommandSender sender, String label, String[] args) {
            if (!Bliss.isOpOrAdmin(sender)) {
                Text.send(sender, "&cOnly operators can use /lostsouls.");
                return true;
            }
            if (args.length == 0) {
                Text.send(sender, "&6/lostsouls start&7 - begins the Lost Souls story sequence");
                Text.send(sender, "&6/lostsouls set&7 - sets the compass's location to where you're standing");
                Text.send(sender, "&6/lostsouls info&7 - shows the Lost Souls event info");
                return true;
            }
            switch (args[0].toLowerCase(Locale.ROOT)) {
                case "start" -> startLostSoulsSession();
                case "set" -> {
                    if (!(sender instanceof Player player)) {
                        Text.send(sender, "&cRun /lostsouls set in game.");
                        return true;
                    }
                    Location l = player.getLocation();
                    l.setX(Math.floor(l.getX()) + 0.5);
                    l.setZ(Math.floor(l.getZ()) + 0.5);
                    setBeacon(l);
                    player.sendMessage(Text.mm("&aCompass location set to your position."));
                }
                case "info" -> Text.send(sender, "&6Lost Souls&7 - Progression 4 event. Set the compass's location with /lostsouls set and summon the three souls with /villagersoul DukeDennis|DarrenWatkins|KaiCenat, then run /lostsouls start. Once the story ends, the particle compass beacon appears tracking each summoned soul's live location.");
                default -> Text.send(sender, "&cUsage: &6/lostsouls <start|set|info>");
            }
            return true;
        }

        @Override
        public List<String> tabComplete(CommandSender sender, String label, String[] args) {
            if (args.length == 1) {
                return CommandManager.filter(List.of("start", "set", "info"), args[0]);
            }
            return List.of();
        }
    }

    static final class LostSoulsDashCommand implements CommandManager.CommandHandler {
        @Override
        public boolean execute(CommandSender sender, String label, String[] args) {
            if (!Bliss.isOpOrAdmin(sender)) {
                Text.send(sender, "&cOnly operators can use /lost-souls.");
                return true;
            }
            if (args.length > 0 && args[0].equalsIgnoreCase("beginning")) {
                if (!(sender instanceof Player player)) {
                    Text.send(sender, "&cRun /lost-souls beginning in game.");
                    return true;
                }
                startLostSoulsBeginning(player);
            } else if (args.length > 0 && args[0].equalsIgnoreCase("start")) {
                startLostSoulsSession();
            } else if (args.length > 0 && args[0].equalsIgnoreCase("set")) {
                if (!(sender instanceof Player player)) {
                    Text.send(sender, "&cRun /lost-souls set in game.");
                    return true;
                }
                Location l = player.getLocation();
                l.setX(Math.floor(l.getX()) + 0.5);
                l.setZ(Math.floor(l.getZ()) + 0.5);
                setBeacon(l);
                player.sendMessage(Text.mm("&aCompass location set to your position."));
            } else {
                Text.send(sender, "&6/lost-souls <beginning|start|set>");
            }
            return true;
        }

        @Override
        public List<String> tabComplete(CommandSender sender, String label, String[] args) {
            if (args.length == 1) {
                return CommandManager.filter(List.of("beginning", "start", "set"), args[0]);
            }
            return List.of();
        }
    }

    /* ------------------------------------------------------------------ */
    /* Carrier tracking                                                    */
    /* ------------------------------------------------------------------ */

    /**
     * Safely reads a PDC entry as text without throwing Paper 1.21's
     * {@link IllegalArgumentException} when the underlying NBT tag has a
     * different type (e.g. {@code IntTag} on an Energy Bottle).
     */
    public static String safePdcValueText(PersistentDataContainer pdc,
                                          org.bukkit.NamespacedKey key) {
        if (pdc == null || key == null) {
            return null;
        }
        try {
            if (pdc.has(key, PersistentDataType.STRING)) {
                return pdc.get(key, PersistentDataType.STRING);
            }
            if (pdc.has(key, PersistentDataType.INTEGER)) {
                Integer v = pdc.get(key, PersistentDataType.INTEGER);
                return v != null ? String.valueOf(v) : null;
            }
            if (pdc.has(key, PersistentDataType.BYTE)) {
                Byte v = pdc.get(key, PersistentDataType.BYTE);
                return v != null ? String.valueOf(v) : null;
            }
            if (pdc.has(key, PersistentDataType.LONG)) {
                Long v = pdc.get(key, PersistentDataType.LONG);
                return v != null ? String.valueOf(v) : null;
            }
            if (pdc.has(key, PersistentDataType.SHORT)) {
                Short v = pdc.get(key, PersistentDataType.SHORT);
                return v != null ? String.valueOf(v) : null;
            }
            if (pdc.has(key, PersistentDataType.DOUBLE)) {
                Double v = pdc.get(key, PersistentDataType.DOUBLE);
                return v != null ? String.valueOf(v) : null;
            }
            if (pdc.has(key, PersistentDataType.FLOAT)) {
                Float v = pdc.get(key, PersistentDataType.FLOAT);
                return v != null ? String.valueOf(v) : null;
            }
        } catch (IllegalArgumentException ignored) {
            // Compound/list/custom tag types are never soul identifiers.
        }
        return null;
    }

    /** lostSoulIndexFromItem */
    public static int lostSoulIndexFromItem(ItemStack item) {
        if (item == null || item.getType() == Material.AIR) return 0;
        ItemMeta meta = item.getItemMeta();
        if (meta != null && meta.hasDisplayName()) {
            String name = Text.plain(meta.displayName());
            if (name.contains("DukeDennis")) return 1;
            if (name.contains("DarrenWatkins")) return 2;
            if (name.contains("KaiCenat")) return 3;
        }
        if (meta != null && meta.hasLore()) {
            for (net.kyori.adventure.text.Component line : meta.lore()) {
                String l = Text.plain(line);
                if (l.contains("DukeDennis")) return 1;
                if (l.contains("DarrenWatkins")) return 2;
                if (l.contains("KaiCenat")) return 3;
            }
        }
        if (meta != null) {
            PersistentDataContainer pdc = meta.getPersistentDataContainer();
            for (org.bukkit.NamespacedKey key : pdc.getKeys()) {
                String keyText = key.toString().toLowerCase(Locale.ROOT);
                if (!keyText.contains("tracker") && !keyText.contains("soul")) {
                    continue;
                }
                String tagText = safePdcValueText(pdc, key);
                if (tagText == null) continue;
                if (tagText.contains("DukeDennis")) return 1;
                if (tagText.contains("DarrenWatkins")) return 2;
                if (tagText.contains("KaiCenat")) return 3;
                if (tagText.equals("1") || tagText.equals("01")) return 1;
                if (tagText.equals("2") || tagText.equals("02")) return 2;
                if (tagText.equals("3") || tagText.equals("03")) return 3;
            }
        }
        return 0;
    }

    /** refreshLostSoulCarrier */
    public static void refreshLostSoulCarrier(Player p) {
        for (int i = 1; i <= 3; i++) {
            Player c = CARRIER.get(i);
            if (c != null && c.getUniqueId().equals(p.getUniqueId())) CARRIER.remove(i);
        }
        for (ItemStack stack : p.getInventory().getContents()) {
            int index = lostSoulIndexFromItem(stack);
            if (index > 0) CARRIER.put(index, p);
        }
    }

    /** queueLostSoulCarrierRefresh */
    public static void queueLostSoulCarrierRefresh(Player p) {
        UUID uuid = p.getUniqueId();
        Object token = CARRIER_QUEUED.claim(uuid);
        if (token == null) return;
        try {
            Bukkit.getScheduler().runTaskLater(BlissMP.getInstance(), () -> {
                if (!CARRIER_QUEUED.finish(uuid, token)) return;
                if (compassActive && p.isOnline() && Bukkit.getPlayer(uuid) == p) refreshLostSoulCarrier(p);
            }, 1L);
        } catch (RuntimeException ex) {
            CARRIER_QUEUED.finish(uuid, token);
            throw ex;
        }
    }

    static void refreshAllLostSoulCarriers() {
        for (Player p : Bukkit.getOnlinePlayers()) refreshLostSoulCarrier(p);
    }

    /* ------------------------------------------------------------------ */
    /* Soul villagers                                                      */
    /* ------------------------------------------------------------------ */

    /** registerLostSoulVillager */
    public static void registerLostSoulVillager(Villager v) {
        if (!compassActive || v == null || !v.isValid()) return;
        String n = v.getName();
        net.kyori.adventure.text.Component cn = v.customName();
        if (n == null && cn != null) n = Text.plain(cn);
        if (n == null) return;
        if (n.contains("DukeDennis")) { SOUL.put(1, v); }
        else if (n.contains("DarrenWatkins")) { SOUL.put(2, v); }
        else if (n.contains("KaiCenat")) { SOUL.put(3, v); }
    }

    static void retryLostSoulVillager(Entity v) {
        if (v == null) return;
        UUID id = v.getUniqueId();
        if (!PENDING_VILLAGER.add(id)) return;
        Bukkit.getScheduler().runTaskLater(BlissMP.getInstance(), () -> {
            if (v instanceof Villager vil) registerLostSoulVillager(vil);
            Bukkit.getScheduler().runTaskLater(BlissMP.getInstance(), () -> {
                if (v instanceof Villager vil) registerLostSoulVillager(vil);
                Bukkit.getScheduler().runTaskLater(BlissMP.getInstance(), () -> {
                    if (v instanceof Villager vil) registerLostSoulVillager(vil);
                    PENDING_VILLAGER.remove(id);
                }, 10L);
            }, 3L);
        }, 1L);
    }

    /** lostSoulTarget: tracked soul entity, else the online carrier */
    public static Entity lostSoulTarget(int index) {
        Entity e = SOUL.get(index);
        if (e != null && e.isValid()) return e;
        Player c = CARRIER.get(index);
        if (c != null && c.isOnline()) return c;
        return null;
    }

    private static boolean inSoulRange(Location center, Villager villager, double radius) {
        if (!villager.isValid() || !villager.getWorld().equals(center.getWorld())) return false;
        Location loc = villager.getLocation();
        return LostSoulScanRules.withinRadius(loc.getX() - center.getX(), loc.getY() - center.getY(),
                loc.getZ() - center.getZ(), radius);
    }

    static void refreshLostSoulEntities(Location center) {
        SOUL.clear();
        for (Villager v : center.getWorld().getEntitiesByClass(Villager.class)) {
            if (!inSoulRange(center, v, 2000)) continue;
            net.kyori.adventure.text.Component cn = v.customName();
            String n = cn != null ? Text.plain(cn) : v.getName();
            if (n == null) continue;
            if (n.contains("DukeDennis")) SOUL.put(1, v);
            else if (n.contains("DarrenWatkins")) SOUL.put(2, v);
            else if (n.contains("KaiCenat")) SOUL.put(3, v);
        }
    }

    /* ------------------------------------------------------------------ */
    /* Story session                                                       */
    /* ------------------------------------------------------------------ */

    static void startLostSoulsSession() {
        Vars.deleteTemp("-lostsouls::markerActive");
        if (active) return;
        active = true;
        elapsed = -1;
        lineIndex = 0;

        Location b = beacon();
        if (b != null) refreshLostSoulEntities(b);

        Title.Times times = Title.Times.times(Duration.ZERO, Duration.ofMillis(200), Duration.ZERO);
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.showTitle(Title.title(Text.mm("&6&lLost Souls:"), Text.mm(""), times));
            p.playSound(net.kyori.adventure.sound.Sound.sound(
                    net.kyori.adventure.key.Key.key("bliss.prog4"),
                    net.kyori.adventure.sound.Sound.Source.MASTER, 10f, 1f));
        }

        songTask = Bukkit.getScheduler().runTaskTimer(BlissMP.getInstance(), () -> {
            if (!active) return;
            elapsed++;
            int next = lineIndex + 1;
            if (next <= 16 && elapsed >= LINE_TICK[next]) {
                lineIndex = next;
                String line = LINE_TEXT[next];
                Title.Times t600 = Title.Times.times(Duration.ZERO, Duration.ofMillis(6000), Duration.ZERO);
                for (Player p : Bukkit.getOnlinePlayers()) {
                    p.showTitle(Title.title(Text.mm("&6&lLost Souls:"), Text.mm("&f" + line), t600));
                }
            }
            if (elapsed >= SONG_TICKS) {
                if (songTask != -1) {
                    Bukkit.getScheduler().cancelTask(songTask);
                    songTask = -1;
                }
                if (active) {
                    active = false;
                    for (Player p : Bukkit.getOnlinePlayers()) {
                        p.playSound(net.kyori.adventure.sound.Sound.sound(
                                net.kyori.adventure.key.Key.key("ritualvfx:beamstart"),
                                net.kyori.adventure.sound.Sound.Source.MASTER, 10f, 1f));
                    }
                    Bukkit.getScheduler().runTaskLater(BlissMP.getInstance(), () -> {
                        for (Player p : Bukkit.getOnlinePlayers()) {
                            p.playSound(net.kyori.adventure.sound.Sound.sound(
                                    net.kyori.adventure.key.Key.key("ritualvfx:beam_shoot"),
                                    net.kyori.adventure.sound.Sound.Source.MASTER, 10f, 1f));
                            p.showTitle(Title.title(Text.mm(""), Text.mm(""),
                                    Title.Times.times(Duration.ZERO, Duration.ofMillis(100), Duration.ZERO)));
                        }
                        Bukkit.broadcast(Text.mm("&e(!) Find the lost souls."));
                        activateLostSoulsCompass();
                    }, 10L);
                }
            }
        }, 1L, 1L).getTaskId();
    }

    /** activateLostSoulsCompass */
    public static boolean activateLostSoulsCompass() {
        for (Player p : Bukkit.getOnlinePlayers()) HINT_STATE.remove(p.getUniqueId());
        Location b = beacon();
        if (b == null) {
            Bukkit.broadcast(Text.mm("&cLost Souls: story ended but no compass location is set (/lostsouls set)."));
            return false;
        }
        compassActive = true;
        refreshLostSoulEntities(b);
        refreshAllLostSoulCarriers();
        sendLostSoulProximityHints();
        startLostSoulsBeacon(b);
        return true;
    }

    static void startLostSoulsBeacon(Location center) {
        core = center.clone().add(0, BEACON_HEIGHT, 0);
        for (int i = 1; i <= 6; i++) SPIN[i] = 0;
        outline = 0;
        coreTick = 0;
        corePhase = 0;
    }

    static void sendLostSoulProximityHints() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            Location playerLoc = player.getLocation();
            String state = "none";
            double closest = 9999;
            double targetY = playerLoc.getY();
            for (int i = 1; i <= 3; i++) {
                Entity e = lostSoulTarget(i);
                if (e == null || !e.isValid()) continue;
                if (!e.getWorld().equals(playerLoc.getWorld())) continue;
                Location el = e.getLocation();
                double dist = playerLoc.distance(el);
                if (dist <= HINT_RANGE && dist < closest) {
                    closest = dist;
                    targetY = el.getY();
                }
            }
            if (closest <= HINT_RANGE) {
                if (playerLoc.getY() > targetY + 1) state = "below";
                else if (playerLoc.getY() >= targetY - 2) state = "around";
            }
            UUID uuid = player.getUniqueId();
            if (!Objects.equals(HINT_STATE.get(uuid), state)) {
                HINT_STATE.put(uuid, state);
                if (state.equals("below")) player.sendMessage(Text.mm("&e(!) Beneath the ground!"));
                else if (state.equals("around")) player.sendMessage(Text.mm("&e(!) Around the ground"));
            }
        }
    }

    /* ------------------------------------------------------------------ */
    /* Beginning sequence                                                  */
    /* ------------------------------------------------------------------ */

    static double toDeg(double rad) {
        return rad * 180 / Math.PI;
    }

    /** lostSoulsBeginningSoulPoint */
    static Location soulPoint(Location center, int soul, double phase) {
        double t = phase * 0.12;
        double base = soul == 2 ? 120 : (soul == 3 ? 240 : 0);
        double height = 5 + Math.sin(t * 2.2 + soul) * 1.8 + Math.sin(t * 0.7) * 0.8;
        double angle = base + Math.sin(t * 1.5 + soul) * 35;
        double radius = 2.5 + Math.sin(t * 1.1 + soul) * 1;
        double x = Math.cos(Math.toRadians(angle)) * radius;
        double z = Math.sin(Math.toRadians(angle)) * radius;
        x += Math.sin(t * 3 + soul) * 1.4;
        z += Math.cos(t * 2 + soul) * 1.4;
        return center.clone().add(x, height, z);
    }

    static void drawBeginningSoul(Location loc, Color color, double pulse) {
        loc.getWorld().spawnParticle(Particle.SOUL_FIRE_FLAME, loc, 4, 0, 0, 0, 0);
        loc.getWorld().spawnParticle(Particle.DUST, loc, 12,
                0, 0, 0, 0, new Particle.DustOptions(color, 2.5f));
        for (int n = 1; n <= 10; n++) {
            double ang = pulse * 18 + n * 36;
            double r = 0.35 + n * 0.08;
            double x = Math.cos(Math.toRadians(ang)) * r;
            double z = Math.sin(Math.toRadians(ang)) * r;
            double y = Math.sin(Math.toRadians(pulse * 20 + n * 25)) * 0.25;
            loc.getWorld().spawnParticle(Particle.DUST, loc.clone().add(x, y, z), 1,
                    0, 0, 0, 0, new Particle.DustOptions(color, 1.8f));
        }
    }

    static void drawBeginningCircle(Location loc, double size, double phase) {
        for (int n = 1; n <= 90; n++) {
            double a = (n - 1) * 4;
            double r = size / 2;
            double x = Math.cos(Math.toRadians(a + phase)) * r;
            double z = Math.sin(Math.toRadians(a + phase)) * r;
            loc.getWorld().spawnParticle(Particle.FLAME, loc.clone().add(x, 0.1, z), 1, 0, 0, 0, 0);
        }
        for (int n = 1; n <= 45; n++) {
            double a2 = (n - 1) * 8;
            double r2 = 2;
            double x = Math.cos(Math.toRadians(a2 - phase)) * r2;
            double z = Math.sin(Math.toRadians(a2 - phase)) * r2;
            loc.getWorld().spawnParticle(Particle.FLAME, loc.clone().add(x, 0.25, z), 1, 0, 0, 0, 0);
        }
    }

    static void startLostSoulsBeginning(Player p) {
        if (beginningActive) return;
        Location b = beacon();
        if (b == null) {
            p.sendMessage(Text.mm("&cLost Souls pedestal is not set."));
            return;
        }
        beginningActive = true;
        Location center = b.clone().add(0, 1, 0);
        new org.bukkit.scheduler.BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                if (!beginningActive) {
                    cancel();
                    return;
                }
                if (!center.isChunkLoaded()) {
                    beginningActive = false;
                    cancel();
                    return;
                }
                t++;
                if (LostSoulBeginningRules.renderFrame(t)) {
                    try {
                        double h = 5 + Math.sin(Math.toRadians(t * 10)) * 1.5;
                        for (int id = 1; id <= 3; id++) {
                            double angle = LostSoulBeginningRules.soulAngle(t, id);
                            double radius = 2 + Math.sin(Math.toRadians(t * 4)) * 0.5;
                            Location pos = center.clone().add(
                                    Math.cos(Math.toRadians(angle)) * radius, h,
                                    Math.sin(Math.toRadians(angle)) * radius);
                            drawBeginningSoul(pos, SOUL_COLOR[id], t);
                        }
                        if (LostSoulBeginningRules.showCircle(t)) drawBeginningCircle(center, 8, t);
                        for (int line = 1; line <= 4; line++) {
                            for (int point = 1; point <= 20; point++) {
                                double a = LostSoulBeginningRules.spiralAngle(t, line, point);
                                double r = point / 2.0;
                                Location pnt = center.clone().add(
                                        Math.cos(Math.toRadians(a)) * r, point / 10.0,
                                        Math.sin(Math.toRadians(a)) * r);
                                center.getWorld().spawnParticle(Particle.END_ROD, pnt, 1, 0, 0, 0, 0);
                                center.getWorld().spawnParticle(Particle.ENCHANT, pnt, 1, 0, 0, 0, 0);
                            }
                        }
                    } catch (RuntimeException ex) {
                        beginningActive = false;
                        cancel();
                        BlissMP.getInstance().getLogger().warning("Lost Souls beginning stopped: " + ex.getMessage());
                    }
                } else {
                    cancel();
                    try {
                        center.getWorld().playSound(center, "entity.generic.explode", 1f, 1f);
                        center.getWorld().spawnParticle(Particle.SOUL_FIRE_FLAME, center, 6,
                                0.2, 0.2, 0.2, 0);
                        center.getWorld().spawnParticle(Particle.LAVA, center, 3,
                                0.2, 0.2, 0.2, 0);
                        center.getWorld().dropItemNaturally(center, new ItemStack(Material.MUSIC_DISC_5));
                        Bukkit.getScheduler().runTaskLater(BlissMP.getInstance(),
                                () -> beginningActive = false, 20L);
                    } catch (RuntimeException ex) {
                        beginningActive = false;
                        BlissMP.getInstance().getLogger().warning("Lost Souls beginning completion failed: " + ex.getMessage());
                    }
                }
            }
        }.runTaskTimer(BlissMP.getInstance(), 1L, 1L);
    }

    /* ------------------------------------------------------------------ */
    /* Geometry caches                                                     */
    /* ------------------------------------------------------------------ */

    static void cacheLostSoulRing(int id, double radiusX, double radiusZ, double tiltDeg) {
        double tiltSin = Math.sin(Math.toRadians(tiltDeg));
        double tiltCos = Math.cos(Math.toRadians(tiltDeg));
        double[][] pts = new double[90][3];
        for (int n = 1; n <= 90; n++) {
            double ang = (n - 1) * 4;
            double x0 = Math.cos(Math.toRadians(ang)) * radiusX;
            double z0 = Math.sin(Math.toRadians(ang)) * radiusZ;
            double negZ0 = -z0;
            pts[n - 1][0] = x0;
            pts[n - 1][1] = negZ0 * tiltSin;
            pts[n - 1][2] = z0 * tiltCos;
        }
        RINGS.put(id, pts);
    }

    static void cacheLostSoulCherry() {
        double rad = 5;
        double radSin = Math.sin(Math.toRadians(rad));
        double radCos = Math.cos(Math.toRadians(rad));
        for (int a = 0; a < 360; a++) {
            double x0 = Math.cos(Math.toRadians(toDeg(a))) * 10;
            double z0 = Math.sin(Math.toRadians(toDeg(a))) * 10;
            double x1 = x0 * radCos - z0 * radSin;
            double z1 = x0 * radSin + z0 * radCos;
            double y2 = -(z1 * radSin);
            double z2 = z1 * radCos;
            double x3 = x1 * radCos - y2 * radSin;
            double y3 = x1 * radSin + y2 * radCos;
            CHERRY[a][0] = x3;
            CHERRY[a][1] = y3;
            CHERRY[a][2] = z2;
        }
    }

    static void drawLostSoulsCherry(Location loc, int index) {
        int i = Math.floorMod(index, 360);
        double[] v = CHERRY[i];
        loc.getWorld().spawnParticle(Particle.CHERRY_LEAVES, loc.clone().add(v[0], v[1], v[2]),
                5, 0, 0, 0, 0);
    }

    static void drawCompassRing(int id, boolean useSpark, Location loc, double spin) {
        double[][] pts = RINGS.get(id);
        if (pts == null) return;
        double spinCos = Math.cos(Math.toRadians(spin));
        double spinSin = Math.sin(Math.toRadians(spin));
        Particle particle = useSpark ? Particle.ELECTRIC_SPARK : Particle.WAX_ON;
        for (double[] p : pts) {
            double x1 = p[0] * spinCos - p[2] * spinSin;
            double z1 = p[0] * spinSin + p[2] * spinCos;
            loc.getWorld().spawnParticle(particle, loc.clone().add(x1, p[1], z1), 1, 0, 0, 0, 0);
        }
    }

    /* ------------------------------------------------------------------ */
    /* Galaxy core                                                         */
    /* ------------------------------------------------------------------ */

    static void tickLostSoulsCore(Location loc) {
        double c = corePhase;
        for (int layer = 0; layer < 4; layer++) {
            double lfrac = layer / 4.0;
            double lbase = c * 0.65 + layer * 0.55;
            drawLostSoulsLayerPoints(loc, c, layer, lfrac, lbase);
        }
        for (int n = 1; n <= 6; n++) {
            double ang = (2 * Math.PI / 6) * (n - 1) + c * 0.8;
            double y = Math.sin(Math.toRadians(2 * Math.toDegrees(ang) + c * 0.25)) * 0.08;
            double cosAng = Math.cos(ang);
            double sinAng = Math.sin(ang);
            spawnScrape(loc.clone().add(cosAng, y, sinAng),
                    -cosAng * GALAXY_SPEED, -(y * 0.004), -sinAng * GALAXY_SPEED);
        }
        for (int n = 1; n <= 6; n++) {
            double ang = (2 * Math.PI / 6) * (n - 1) + (-c) * 0.95;
            double y = Math.sin(Math.toRadians(2 * Math.toDegrees(ang) + c * 0.3)) * 0.06;
            double cosAng = Math.cos(ang);
            double sinAng = Math.sin(ang);
            spawnScrape(loc.clone().add(cosAng * 0.48, y, sinAng * 0.48),
                    -cosAng * GALAXY_SPEED, -(y * 0.004), -sinAng * GALAXY_SPEED);
        }
        loc.getWorld().spawnParticle(Particle.WAX_ON, loc, 6, 0.13, 0.08, 0.13, 0);

        c += 0.11;
        if (c >= 2 * Math.PI) c -= 2 * Math.PI;
        corePhase = c;
    }

    static void drawLostSoulsLayerPoints(Location loc, double c, int layer, double lfrac, double lbase) {
        for (int i = 0; i < 10; i++) {
            double pfrac = i / 10.0;
            double cycle = ((pfrac + c * 0.12 + lfrac) % 1 + 1) % 1;
            double r = 1 - cycle;
            double ang = 2 * Math.PI * pfrac + lbase + cycle * 2 * Math.PI;
            double y = Math.sin(Math.toRadians(2 * Math.toDegrees(ang) + c * 0.32 + layer)) * 0.12
                    + Math.sin(Math.toRadians(cycle * Math.PI)) * 0.18;
            double cosAng = Math.cos(ang);
            double sinAng = Math.sin(ang);
            spawnScrape(loc.clone().add(cosAng * r, y, sinAng * r),
                    -cosAng * GALAXY_SPEED, -(y * 0.006), -sinAng * GALAXY_SPEED);
        }
    }

    /** Velocity particles have no Bukkit API — static spawn (offsets animate per tick). */
    static void spawnScrape(Location at, double vx, double vy, double vz) {
        at.getWorld().spawnParticle(Particle.SCRAPE, at, 1, 0, 0, 0, 0);
    }

    /* ------------------------------------------------------------------ */
    /* Needle + trail drawing                                              */
    /* ------------------------------------------------------------------ */

    static void drawSoulNeedle(Location coreLoc, Location soulLoc, Color color, Entity target) {
        if (!coreLoc.getWorld().equals(soulLoc.getWorld())) return;
        Vector diff = soulLoc.toVector().subtract(coreLoc.toVector());
        double dx = diff.getX();
        double dz = diff.getZ();
        double distance = Math.sqrt(dx * dx + dz * dz);
        if (distance < 0.5) return;

        Vector direction = new Vector(dx / distance, 0, dz / distance);
        double length = Math.min(NEEDLE_MAX,
                Math.min(distance, NEEDLE_MIN + distance * NEEDLE_STRETCH));
        int points = Math.max(1, (int) Math.round(length / 0.35));
        Vector step = direction.clone().multiply(length / points);
        Vector offset = new Vector(0, 0, 0);
        for (int i = 0; i < points; i++) {
            offset.add(step);
            coreLoc.getWorld().spawnParticle(Particle.DUST, coreLoc.clone().add(offset), 1,
                    0, 0, 0, 0, new Particle.DustOptions(color, 1.5f));
        }
        Location tip = coreLoc.clone().add(offset);
        tip.setY(tip.getY() + 0.12);

        World w;
        if (target instanceof Player) w = target.getWorld();
        else w = soulLoc.getWorld();
        switch (w.getEnvironment()) {
            case NETHER -> w.spawnParticle(Particle.FLAME, tip, 1, 0, 0, 0, 0);
            case THE_END -> w.spawnParticle(Particle.DRAGON_BREATH, tip, 1, 0, 0, 0, 0, 1.0f);
            default -> w.spawnParticle(Particle.END_ROD, tip, 1, 0, 0, 0, 0);
        }
    }

    /** Skript trail particle moving A→B over 1 tick (Paper Trail data = target+color). */
    static void trail(Location from, Location to) {
        from.getWorld().spawnParticle(Particle.TRAIL, from, 1, 0, 0, 0, 0,
                new Particle.Trail(to, Color.WHITE, 1));
    }

    /* ------------------------------------------------------------------ */
    /* Events                                                              */
    /* ------------------------------------------------------------------ */

    static final class Handler implements Listener {
        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        public void onSlotChange(PlayerItemHeldEvent e) {
            if (compassActive) queueLostSoulCarrierRefresh(e.getPlayer());
        }

        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        public void onInventoryClick(InventoryClickEvent e) {
            if (compassActive && e.getWhoClicked() instanceof Player p) queueLostSoulCarrierRefresh(p);
        }

        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        public void onInventoryDrag(InventoryDragEvent e) {
            if (compassActive && e.getWhoClicked() instanceof Player p) queueLostSoulCarrierRefresh(p);
        }

        @EventHandler(priority = EventPriority.MONITOR)
        public void onInventoryClose(InventoryCloseEvent e) {
            if (compassActive && e.getPlayer() instanceof Player p) queueLostSoulCarrierRefresh(p);
        }

        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        public void onSwapHands(PlayerSwapHandItemsEvent e) {
            if (compassActive) queueLostSoulCarrierRefresh(e.getPlayer());
        }

        @EventHandler(priority = EventPriority.MONITOR)
        public void onPlayerDeath(PlayerDeathEvent e) {
            if (compassActive) queueLostSoulCarrierRefresh(e.getEntity());
        }

        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        public void onArmorChange(PlayerArmorChangeEvent e) {
            if (compassActive && e.getPlayer() != null) queueLostSoulCarrierRefresh(e.getPlayer());
        }

        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        public void onPickup(EntityPickupItemEvent e) {
            if (!compassActive || !(e.getEntity() instanceof Player p)) return;
            if (lostSoulIndexFromItem(e.getItem().getItemStack()) > 0) queueLostSoulCarrierRefresh(p);
        }

        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        public void onDrop(PlayerDropItemEvent e) {
            if (!compassActive) return;
            if (lostSoulIndexFromItem(e.getItemDrop().getItemStack()) > 0) {
                queueLostSoulCarrierRefresh(e.getPlayer());
            }
        }

        @EventHandler(priority = EventPriority.MONITOR)
        public void onJoin(PlayerJoinEvent e) {
            if (compassActive) queueLostSoulCarrierRefresh(e.getPlayer());
        }

        @EventHandler(priority = EventPriority.MONITOR)
        public void onQuit(PlayerQuitEvent e) {
            for (int i = 1; i <= 3; i++) {
                Player c = CARRIER.get(i);
                if (c != null && c.getUniqueId().equals(e.getPlayer().getUniqueId())) CARRIER.remove(i);
            }
            CARRIER_QUEUED.cancel(e.getPlayer().getUniqueId());
            HINT_STATE.remove(e.getPlayer().getUniqueId());
        }

        @EventHandler(priority = EventPriority.MONITOR)
        public void onVillagerSpawn(EntitySpawnEvent e) {
            if (compassActive && e.getEntity() instanceof Villager v) retryLostSoulVillager(v);
        }

        @EventHandler(priority = EventPriority.MONITOR)
        public void onVillagerTeleport(EntityTeleportEvent e) {
            if (e.getEntity() instanceof Villager && compassActive) retryLostSoulVillager(e.getEntity());
        }

        @EventHandler(priority = EventPriority.MONITOR)
        public void onVillagerClick(PlayerInteractEntityEvent e) {
            if (compassActive && e.getRightClicked() instanceof Villager v) {
                registerLostSoulVillager(v);
            }
        }

        @EventHandler(priority = EventPriority.MONITOR)
        public void onRightClick(PlayerInteractEvent e) {
            if (!compassActive || e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
            if (e.getClickedBlock() == null) return;
            Player player = e.getPlayer();
            UUID uuid = player.getUniqueId();
            if (PLACE_SCAN_QUEUED.contains(uuid)) return;
            PLACE_SCAN_QUEUED.add(uuid);
            Location clicked = e.getClickedBlock().getLocation();
            Bukkit.getScheduler().runTaskLater(BlissMP.getInstance(), () -> {
                for (Entity en : clicked.getWorld().getNearbyEntities(new BoundingBox(
                        clicked.getX() - 10, clicked.getY() - 10, clicked.getZ() - 10,
                        clicked.getX() + 10, clicked.getY() + 10, clicked.getZ() + 10))) {
                    if (en instanceof Villager v) registerLostSoulVillager(v);
                }
                Bukkit.getScheduler().runTaskLater(BlissMP.getInstance(), () -> {
                    for (Entity en : clicked.getWorld().getNearbyEntities(new BoundingBox(
                            clicked.getX() - 14, clicked.getY() - 14, clicked.getZ() - 14,
                            clicked.getX() + 14, clicked.getY() + 14, clicked.getZ() + 14))) {
                        if (en instanceof Villager v) registerLostSoulVillager(v);
                    }
                    PLACE_SCAN_QUEUED.remove(uuid);
                }, 2L);
            }, 1L);
        }

        @EventHandler(priority = EventPriority.MONITOR)
        public void onVillagerDeath(EntityDeathEvent e) {
            if (!compassActive || !(e.getEntity() instanceof Villager v)) return;
            net.kyori.adventure.text.Component cn = v.customName();
            String n = cn != null ? Text.plain(cn) : v.getName();
            if (n == null) return;
            if (n.contains("DukeDennis")) {
                Entity s = SOUL.get(1);
                if (s != null && s.equals(v)) SOUL.remove(1);
            } else if (n.contains("DarrenWatkins")) {
                Entity s = SOUL.get(2);
                if (s != null && s.equals(v)) SOUL.remove(2);
            } else if (n.contains("KaiCenat")) {
                Entity s = SOUL.get(3);
                if (s != null && s.equals(v)) SOUL.remove(3);
            }
        }
    }

    /**
     * Cross-file entry point for blissdev (trackLostSoul / summon helpers).
     * Stores the tracked soul entity by index.
     */
    public static void trackLostSoul(int index, Entity entity) {
        if (entity == null) SOUL.remove(index);
        else SOUL.put(index, entity);
    }
}
