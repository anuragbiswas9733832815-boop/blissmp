package com.blissmp.features.events;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.commands.CommandManager;
import com.blissmp.managers.Vars;
import com.blissmp.utils.GlowingLib;
import com.blissmp.utils.Text;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Shulker;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.util.RayTraceResult;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Conversion of {@code Events and Lore/progportal.sk} — the Ancient City
 * portal event: wand-driven frame selection, redstone-marker scanning (which
 * dresses each socket with reinforced deepslate), Enchanted Obsidian socketing
 * with glowing shulker markers, the {@code ppLight} opening analysis that
 * carves the nether-portal plane out of the frame interior, {@code ppUnlight}
 * teardown, and the frame protections (no water, no breaking while lit).
 *
 * <p>Externals: {@code GlowingEntitiesLib} goes through
 * {@link GlowingLib}; {@code {-enchobi}} is stored under the dash-less key
 * {@code enchobi} — the convention {@code RecipesFeature} /
 * {@code MenuFeature} already use for the on-load item templates.</p>
 */
public final class ProgPortalFeature implements Feature {

    private static final String[] SUBCOMMANDS = {
            "enable", "disable", "wand", "scan", "corner1", "corner2",
            "slot", "undo", "clear", "unlight", "light", "info"};

    private Listener listener;

    @Override
    public String name() {
        return "Events and Lore/progportal.sk";
    }

    @Override
    public void enable(BlissMP plugin) {
        listener = new PortalListener();
        plugin.getServer().getPluginManager().registerEvents(listener, plugin);
        plugin.getCommands().register(new CommandManager.CommandHandler() {
            @Override
            public boolean execute(org.bukkit.command.CommandSender sender,
                                   String label, String[] args) {
                if (!(sender instanceof Player player)) {
                    return true;
                }
                return progportal(player, args);
            }

            @Override
            public List<String> tabComplete(
                    org.bukkit.command.CommandSender sender, String label,
                    String[] args) {
                return args.length <= 1
                        ? List.of(SUBCOMMANDS) : List.of();
            }
        }, "progportal");
        buildEnchantedObsidian();
    }

    @Override
    public void disable() {
        if (listener != null) {
            HandlerList.unregisterAll(listener);
            listener = null;
        }
    }

    private static void send(Player player, String legacy) {
        player.sendMessage(Text.mm(legacy));
    }

    private static void broadcast(String legacy) {
        Component component = Text.mm(legacy);
        for (Player player : Bukkit.getOnlinePlayers()) {
            player.sendMessage(component);
        }
    }

    /** {@code on load} — the Enchanted Obsidian template. */
    private static void buildEnchantedObsidian() {
        ItemStack enchobi = new ItemStack(Material.OBSIDIAN);
        ItemMeta meta = enchobi.getItemMeta();
        if (meta != null) {
            meta.displayName(Text.mm("&dEnchanted Obsidian"));
            meta.addEnchant(org.bukkit.enchantments.Enchantment.MENDING, 1,
                    true);
            meta.setMaxStackSize(1);
            meta.addItemFlags(org.bukkit.inventory.ItemFlag.HIDE_ENCHANTS);
            enchobi.setItemMeta(meta);
        }
        // dash-less key — matches MenuFeature/BlissCommands template reads
        Vars.setTemp("enchobi", enchobi);
    }

    // ------------------------------------------------------------------
    // helpers
    // ------------------------------------------------------------------

    public static String ppKey(Location l) {
        World world = l.getWorld();
        return (world != null ? world.getName() : "null") + ":"
                + (int) Math.floor(l.getX()) + ":"
                + (int) Math.floor(l.getY()) + ":"
                + (int) Math.floor(l.getZ());
    }

    /** Skript {@code location of target block} — ray trace, default range5. */
    private static Block targetBlock(Player player) {
        RayTraceResult trace = player.rayTraceBlocks(5);
        return trace != null ? trace.getHitBlock() : null;
    }

    private static void playAt(Location loc, String key, float volume,
                               float pitch) {
        if (loc == null || loc.getWorld() == null) {
            return;
        }
        Sound sound = Sound.sound(
                com.blissmp.utils.Bliss.soundKey(key),
                Sound.Source.MASTER, volume, pitch);
        for (Player viewer : loc.getWorld().getPlayers()) {
            viewer.playSound(sound, loc.getX(), loc.getY(), loc.getZ());
        }
    }

    private static boolean withinCorners(Location p) {
        Location c1 = (Location) Vars.getTemp("-progportal::c1");
        Location c2 = (Location) Vars.getTemp("-progportal::c2");
        if (c1 == null || c2 == null || p.getWorld() != c1.getWorld()) {
            return false;
        }
        double minX = Math.min(c1.getX(), c2.getX());
        double maxX = Math.max(c1.getX(), c2.getX());
        double minY = Math.min(c1.getY(), c2.getY());
        double maxY = Math.max(c1.getY(), c2.getY());
        double minZ = Math.min(c1.getZ(), c2.getZ());
        double maxZ = Math.max(c1.getZ(), c2.getZ());
        return p.getX() >= minX && p.getX() <= maxX
                && p.getY() >= minY && p.getY() <= maxY
                && p.getZ() >= minZ && p.getZ() <= maxZ;
    }

    private static boolean isWand(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return false;
        }
        var meta = item.getItemMeta();
        if (meta == null) {
            return false;
        }
        Component name = meta.displayName();
        if (name == null) {
            return false;
        }
        return net.kyori.adventure.text.serializer.legacy
                .LegacyComponentSerializer.legacyAmpersand()
                .serialize(name).equals("&5Portal Wand");
    }

    private static List<Object> tempList(String key) {
        List<Object> list = Vars.getTempList(key);
        return list != null ? list : new ArrayList<>();
    }

    private static void clearList(String key) {
        Vars.deleteTemp(key);
    }

    private static void addToList(String key, Object value) {
        List<Object> list = tempList(key);
        list.add(value);
        Vars.setTemp(key, list);
    }

    private static void removeFromList(String key, Object value) {
        List<Object> list = tempList(key);
        list.remove(value);
        Vars.setTemp(key, list);
    }

    // ------------------------------------------------------------------
    // command
    // ------------------------------------------------------------------

    private boolean progportal(Player player, String[] args) {
        String sub = args.length > 0
                ? args[0].toLowerCase(Locale.ROOT) : "";
        switch (sub) {
            case "enable" -> {
                Vars.setTemp("-progportal::active", true);
                send(player, "&aProg portal event &lENABLED&a - sockets now "
                        + "accept Enchanted Obsidian.");
            }
            case "disable" -> {
                Vars.deleteTemp("-progportal::active");
                send(player, "&cProg portal event &lDISABLED&c.");
            }
            case "wand" -> {
                ItemStack wand = new ItemStack(Material.BLAZE_ROD);
                ItemMeta meta = wand.getItemMeta();
                if (meta != null) {
                    meta.displayName(Text.mm("&5Portal Wand"));
                    meta.lore(List.of(
                            Text.mm("&7Left-click: frame corner 1"),
                            Text.mm("&7Right-click: frame corner 2"),
                            Text.mm("&7Then run &d/progportal scan")));
                    wand.setItemMeta(meta);
                }
                player.getInventory().addItem(wand);
                send(player, "&aPortal Wand given. Select the frame's two "
                        + "opposite outer corners, then run "
                        + "&d/progportal scan");
            }
            case "scan" -> scan(player);
            case "corner1" -> {
                Block block = targetBlock(player);
                if (block == null) {
                    return true;
                }
                Vars.setTemp("-progportal::c1", block.getLocation());
                Vars.deleteTemp("-progportal::autoBounds");
                send(player, "&aPortal corner 1 set to &e"
                        + Vars.getTemp("-progportal::c1"));
            }
            case "corner2" -> {
                Block block = targetBlock(player);
                if (block == null) {
                    return true;
                }
                Vars.setTemp("-progportal::c2", block.getLocation());
                Vars.deleteTemp("-progportal::autoBounds");
                send(player, "&aPortal corner 2 set to &e"
                        + Vars.getTemp("-progportal::c2"));
            }
            case "slot" -> addSlot(player);
            case "undo" -> undoSlot(player);
            case "clear" -> clear(player);
            case "unlight" -> {
                ppUnlight();
                send(player, "&aPortal blocks removed and slots re-armed.");
            }
            case "light" -> ppLight();
            case "info" -> info(player);
            default -> send(player, "&7/progportal enable|disable|wand|scan"
                    + "|corner1|corner2|slot|undo|clear|unlight|info");
        }
        return true;
    }

    /** {@code scan} — walk the selection for redstone markers. */
    private void scan(Player player) {
        if (!Vars.isTempSet("-progportal::w1")
                || !Vars.isTempSet("-progportal::w2")) {
            send(player, "&cSelect both frame corners with the Portal Wand "
                    + "first.");
            return;
        }
        clearList("-progportal::slot::*");
        clearList("-progportal::filled::*");
        clearList("-progportal::order::*");
        Vars.deleteTemp("-progportal::lit");

        Location w1 = (Location) Vars.getTemp("-progportal::w1");
        Location w2 = (Location) Vars.getTemp("-progportal::w2");
        int x1 = (int) Math.floor(Math.min(w1.getX(), w2.getX()));
        int x2 = (int) Math.floor(Math.max(w1.getX(), w2.getX()));
        int y1 = (int) Math.floor(Math.min(w1.getY(), w2.getY()));
        int y2 = (int) Math.floor(Math.max(w1.getY(), w2.getY()));
        int z1 = (int) Math.floor(Math.min(w1.getZ(), w2.getZ()));
        int z2 = (int) Math.floor(Math.max(w1.getZ(), w2.getZ()));
        World world = w1.getWorld();

        for (int x = x1; x <= x2; x++) {
            for (int y = y1; y <= y2; y++) {
                for (int z = z1; z <= z2; z++) {
                    Location l = new Location(world, x, y, z);
                    if (l.getBlock().getType() == Material.REDSTONE_BLOCK) {
                        String k = ppKey(l);
                        Vars.setTemp("-progportal::slot::" + k, l);
                        addToList("-progportal::order::*", k);
                        l.getBlock().setType(Material.AIR);
                    }
                }
            }
        }
        int slotCount = tempList("-progportal::slot::*").size();
        if (slotCount == 0) {
            send(player, "&cNo redstone markers found in the selection. "
                    + "Place a redstone block on each socket spot, then "
                    + "scan again.");
            return;
        }
        Vars.setTemp("-progportal::c1", new Location(world, x1, y1, z1));
        Vars.setTemp("-progportal::c2", new Location(world, x2, y2, z2));
        Vars.setTemp("-progportal::autoBounds", true);

        for (Object entry : tempList("-progportal::slot::*")) {
            if (!(entry instanceof Location slot)) {
                continue;
            }
            int sy = (int) Math.floor(slot.getY());
            int sa;
            int a1;
            int a2;
            if (x2 - x1 >= z2 - z1) {
                sa = (int) Math.floor(slot.getX());
                a1 = x1;
                a2 = x2;
            } else {
                sa = (int) Math.floor(slot.getZ());
                a1 = z1;
                a2 = z2;
            }
            int dBot = sy - y1;
            int dTop = y2 - sy;
            int dMin = sa - a1;
            int dMax = a2 - sa;
            int kx = 0;
            int ky = 0;
            int kz = 0;
            int smallest = Math.min(Math.min(dBot, dTop),
                    Math.min(dMin, dMax));
            if (smallest == dBot) {
                ky = 1;
            } else if (smallest == dTop) {
                ky = -1;
            } else if (smallest == dMin) {
                if (x2 - x1 >= z2 - z1) {
                    kx = 1;
                } else {
                    kz = 1;
                }
            } else {
                if (x2 - x1 >= z2 - z1) {
                    kx = -1;
                } else {
                    kz = -1;
                }
            }
            ppDress(slot, kx, ky, kz);
        }
        send(player, "&aScan complete: &e" + slotCount + " &aslot(s) "
                + "registered.");
        if (slotCount != 8) {
            send(player, "&eHeads up: the reference frame uses 8 slots - "
                    + "you have " + slotCount + ".");
        }
        send(player, "&aThe portal will light inside the frame opening when "
                + "all slots are filled.");
    }

    private void addSlot(Player player) {
        Block block = targetBlock(player);
        if (block == null) {
            return;
        }
        Location l = block.getLocation();
        String k = ppKey(l);
        if (Vars.isTempSet("-progportal::slot::" + k)) {
            send(player, "&cThat block is already a slot.");
            return;
        }
        Vars.setTemp("-progportal::slot::" + k, l);
        addToList("-progportal::order::*", k);
        send(player, "&aSlot &e" + tempList("-progportal::slot::*").size()
                + "&a added at &e" + l);
    }

    private void undoSlot(Player player) {
        List<Object> order = tempList("-progportal::order::*");
        if (order.isEmpty()) {
            send(player, "&cNo slots to remove.");
            return;
        }
        Object k = order.get(order.size() - 1);
        Vars.deleteTemp("-progportal::slot::" + k);
        Vars.deleteTemp("-progportal::filled::" + k);
        removeFromList("-progportal::order::*", k);
        send(player, "&aRemoved slot &e" + k + "&a. &7("
                + tempList("-progportal::slot::*").size() + " left)");
    }

    private void clear(Player player) {
        Vars.deleteTemp("-progportal::c1");
        Vars.deleteTemp("-progportal::autoBounds");
        Vars.deleteTemp("-progportal::c2");
        clearList("-progportal::slot::*");
        clearList("-progportal::filled::*");
        clearList("-progportal::order::*");
        Vars.deleteTemp("-progportal::lit");
        for (World w : Bukkit.getWorlds()) {
            for (Entity entity : w.getEntitiesByClass(Shulker.class)) {
                if (entity.getScoreboardTags().contains("ppglow")) {
                    entity.remove();
                }
            }
        }
        send(player, "&aPortal setup wiped.");
    }

    private void info(Player player) {
        send(player, "&7Corner 1: &e" + Vars.getTemp("-progportal::c1"));
        send(player, "&7Corner 2: &e" + Vars.getTemp("-progportal::c2"));
        send(player, "&7Slots: &e" + tempList("-progportal::slot::*").size()
                + " &7(filled: &e"
                + tempList("-progportal::filled::*").size() + "&7)");
        send(player, Vars.isTempSet("-progportal::active")
                ? "&7Event: &aenabled" : "&7Event: &cdisabled");
        send(player, Vars.isTempSet("-progportal::lit")
                ? "&7Lit: &etrue" : "&7Lit: &efalse");
    }

    // ------------------------------------------------------------------
    // ppDress / ppLight / ppUnlight
    // ------------------------------------------------------------------

    /** {@code ppDress(l, kx, ky, kz)} — reinforce the5 neighbouring faces. */
    public static void ppDress(Location l, int kx, int ky, int kz) {
        int[][] dirs = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0},
                {0, 0, 1}, {0, 0, -1}};
        int fx = (int) Math.floor(l.getX());
        int fy = (int) Math.floor(l.getY());
        int fz = (int) Math.floor(l.getZ());
        for (int[] dir : dirs) {
            if (dir[0] == kx && dir[1] == ky && dir[2] == kz) {
                continue; // Skript's nested `is` checks → single continue
            }
            Location t = new Location(l.getWorld(),
                    fx + dir[0], fy + dir[1], fz + dir[2]);
            t.getBlock().setType(Material.REINFORCED_DEEPSLATE);
        }
    }

    /** {@code ppLight()} — analyse the opening and fill it with portal. */
    public static void ppLight() {
        Location c1 = (Location) Vars.getTemp("-progportal::c1");
        Location c2 = (Location) Vars.getTemp("-progportal::c2");
        if (c1 == null || c2 == null) {
            broadcast("&cPortal corners are not set - an admin must run "
                    + "/progportal corner1 and corner2.");
            return;
        }
        Vars.setTemp("-progportal::lit", true);
        int x1 = (int) Math.floor(Math.min(c1.getX(), c2.getX()));
        int x2 = (int) Math.floor(Math.max(c1.getX(), c2.getX()));
        int y1 = (int) Math.floor(Math.min(c1.getY(), c2.getY()));
        int y2 = (int) Math.floor(Math.max(c1.getY(), c2.getY()));
        int z1 = (int) Math.floor(Math.min(c1.getZ(), c2.getZ()));
        int z2 = (int) Math.floor(Math.max(c1.getZ(), c2.getZ()));
        World world = c1.getWorld();
        playAt(c1, "block.end_portal.spawn", 40f, 0.8f);
        broadcast("<##A26BFA>&lThe Ancient City portal roars to life!");

        boolean axisX = x2 - x1 >= z2 - z1;
        String axis = axisX ? "x" : "z";
        int a1 = axisX ? x1 : z1;
        int a2 = axisX ? x2 : z2;
        int t1 = axisX ? z1 : x1;
        int t2 = axisX ? z2 : x2;
        int ylo = y1;
        int yhi = y2;
        int alo = a1;
        int ahi = a2;

        if (Vars.isTempSet("-progportal::autoBounds")
                && tempList("-progportal::slot::*").size() > 0) {
            Integer tmin = null;
            Integer tmax = null;
            for (Object entry : tempList("-progportal::slot::*")) {
                if (!(entry instanceof Location slot)) {
                    continue;
                }
                int tc = (int) Math.floor(axisX ? slot.getZ() : slot.getX());
                if (tmin == null) {
                    tmin = tc;
                    tmax = tc;
                }
                if (tc < tmin) {
                    tmin = tc;
                }
                if (tc > tmax) {
                    tmax = tc;
                }
            }
            if (tmin != null) {
                t1 = tmin;
                t2 = tmax;
            }

            // widest air row → keep rows at ≥60 % of it
            int max = 0;
            Map<Integer, Integer> rows = new HashMap<>();
            for (int y = y1; y <= y2; y++) {
                int n = 0;
                for (int a = a1; a <= a2; a++) {
                    for (int t = t1; t <= t2; t++) {
                        Location l = axisX
                                ? new Location(world, a, y, t)
                                : new Location(world, t, y, a);
                        if (l.getBlock().getType() == Material.AIR) {
                            n++;
                        }
                    }
                }
                rows.put(y, n);
                max = Math.max(max, n);
            }
            Integer yloBox = null;
            Integer yhiBox = null;
            for (int y = y1; y <= y2; y++) {
                if (rows.getOrDefault(y, 0) >= max * 0.6) {
                    if (yloBox == null) {
                        yloBox = y;
                    }
                    yhiBox = y;
                }
            }
            if (yloBox != null) {
                ylo = yloBox;
                yhi = yhiBox;
            }

            // widest air column inside the kept rows → ≥60 % of it
            int cmax = 0;
            Map<Integer, Integer> cols = new HashMap<>();
            for (int a = a1; a <= a2; a++) {
                int n = 0;
                for (int y = ylo; y <= yhi; y++) {
                    for (int t = t1; t <= t2; t++) {
                        Location l = axisX
                                ? new Location(world, a, y, t)
                                : new Location(world, t, y, a);
                        if (l.getBlock().getType() == Material.AIR) {
                            n++;
                        }
                    }
                }
                cols.put(a, n);
                cmax = Math.max(cmax, n);
            }
            Integer aloBox = null;
            Integer ahiBox = null;
            for (int a = a1; a <= a2; a++) {
                if (cols.getOrDefault(a, 0) >= cmax * 0.6) {
                    if (aloBox == null) {
                        aloBox = a;
                    }
                    ahiBox = a;
                }
            }
            if (aloBox != null) {
                alo = aloBox;
                ahi = ahiBox;
            }
        }

        BlockData bd = Bukkit.createBlockData(
                "minecraft:nether_portal[axis=" + axis + "]");
        for (int a = alo; a <= ahi; a++) {
            for (int y = ylo; y <= yhi; y++) {
                for (int t = t1; t <= t2; t++) {
                    Location l = axisX
                            ? new Location(world, a, y, t)
                            : new Location(world, t, y, a);
                    Material type = l.getBlock().getType();
                    if (type != Material.REINFORCED_DEEPSLATE
                            && type != Material.OBSIDIAN) {
                        l.getBlock().setBlockData(bd, false);
                    }
                }
            }
        }
    }

    /** {@code ppUnlight()} — strip the portal and re-arm the sockets. */
    public static void ppUnlight() {
        Vars.deleteTemp("-progportal::lit");
        clearList("-progportal::filled::*");
        for (World w : Bukkit.getWorlds()) {
            for (Entity entity : w.getEntitiesByClass(Shulker.class)) {
                if (entity.getScoreboardTags().contains("ppglow")) {
                    entity.remove();
                }
            }
        }
        Location c1 = (Location) Vars.getTemp("-progportal::c1");
        Location c2 = (Location) Vars.getTemp("-progportal::c2");
        if (c1 != null && c2 != null) {
            World world = c1.getWorld();
            int x1 = (int) Math.floor(Math.min(c1.getX(), c2.getX()));
            int x2 = (int) Math.floor(Math.max(c1.getX(), c2.getX()));
            int y1 = (int) Math.floor(Math.min(c1.getY(), c2.getY()));
            int y2 = (int) Math.floor(Math.max(c1.getY(), c2.getY()));
            int z1 = (int) Math.floor(Math.min(c1.getZ(), c2.getZ()));
            int z2 = (int) Math.floor(Math.max(c1.getZ(), c2.getZ()));
            for (int x = x1; x <= x2; x++) {
                for (int y = y1; y <= y2; y++) {
                    for (int z = z1; z <= z2; z++) {
                        Block block = new Location(world, x, y, z).getBlock();
                        if (block.getType() == Material.NETHER_PORTAL) {
                            block.setType(Material.AIR);
                        }
                    }
                }
            }
        }
        for (Object entry : tempList("-progportal::slot::*")) {
            if (entry instanceof Location slot && slot.getWorld() != null) {
                slot.getBlock().setType(Material.AIR);
            }
        }
    }

    // ------------------------------------------------------------------
    // events
    // ------------------------------------------------------------------

    private final class PortalListener implements Listener {

        /** Portal wand — left click picks corner 1, right click corner 2. */
        @EventHandler
        public void onWandClick(PlayerInteractEvent event) {
            if (event.getHand() != EquipmentSlot.HAND) {
                return;
            }
            Action action = event.getAction();
            if (action != Action.LEFT_CLICK_BLOCK
                    && action != Action.RIGHT_CLICK_BLOCK) {
                return;
            }
            if (!isWand(event.getPlayer().getInventory().getItemInMainHand())) {
                return;
            }
            Block block = event.getClickedBlock();
            if (block == null) {
                return; // `event-block is set`
            }
            event.setCancelled(true);
            if (action == Action.LEFT_CLICK_BLOCK) {
                Vars.setTemp("-progportal::w1", block.getLocation());
                send(event.getPlayer(), "&5Frame corner 1 &7-> &e"
                        + Vars.getTemp("-progportal::w1"));
            } else {
                Vars.setTemp("-progportal::w2", block.getLocation());
                send(event.getPlayer(), "&5Frame corner 2 &7-> &e"
                        + Vars.getTemp("-progportal::w2"));
            }
        }

        /** Socketing the Enchanted Obsidian. */
        @EventHandler
        public void onPlaceObsidian(BlockPlaceEvent event) {
            if (!Boolean.TRUE.equals(Vars.get("Prog1"))) {
                return; // bare Skript line guards the whole block
            }
            if (event.getBlockPlaced().getType() != Material.OBSIDIAN) {
                return;
            }
            Player player = event.getPlayer();
            String k = ppKey(event.getBlockPlaced().getLocation());
            if (!Vars.isTempSet("-progportal::slot::" + k)) {
                return;
            }
            if (!Vars.isTempSet("-progportal::active")) {
                event.setCancelled(true);
                send(player, "&cThe portal is dormant.");
                return;
            }
            ItemStack held = player.getInventory().getItemInMainHand();
            String heldName = "";
            var heldMeta = held.hasItemMeta() ? held.getItemMeta() : null;
            if (heldMeta != null && heldMeta.displayName() != null) {
                heldName = net.kyori.adventure.text.serializer.legacy
                        .LegacyComponentSerializer.legacyAmpersand()
                        .serialize(heldMeta.displayName());
            }
            if (!heldName.contains("Enchanted Obsidian")) {
                event.setCancelled(true);
                send(player, "&cOnly &dEnchanted Obsidian &cfits into the "
                        + "portal frame.");
                return;
            }
            if (Vars.isTempSet("-progportal::filled::" + k)) {
                event.setCancelled(true);
                return;
            }
            Vars.setTemp("-progportal::filled::" + k, true);
            int n = tempList("-progportal::filled::*").size();
            int total = tempList("-progportal::slot::*").size();
            Block placed = event.getBlockPlaced();
            playAt(placed.getLocation(), "block.respawn_anchor.charge",
                    2f, 0.8f);
            Location centre = new Location(placed.getWorld(),
                    Math.floor(placed.getX()) + 0.5,
                    Math.floor(placed.getY()) + 0.5,
                    Math.floor(placed.getZ()) + 0.5);
            placed.getWorld().spawnParticle(Particle.WITCH, centre, 20,
                    0.4, 0.4, 0.4, 0);
            Shulker shulker = placed.getWorld().spawn(
                    placed.getLocation().subtract(0, 1, 0), Shulker.class);
            shulker.setAI(false);
            shulker.setVisibleByDefault(false);
            shulker.setGravity(false);
            shulker.setInvulnerable(true);
            shulker.addScoreboardTag("ppglow");
            for (Player viewer : Bukkit.getOnlinePlayers()) {
                GlowingLib.setGlowing(shulker, viewer, NamedTextColor.YELLOW);
            }
            broadcast("<##A26BFA>An Enchanted Obsidian locks into the city "
                    + "portal... <##FFE4AB>" + n + "<##A26BFA>/"
                    + "<##FFE4AB>" + total);
            if (n >= total) {
                Bukkit.getScheduler().runTaskLater(BlissMP.getInstance(),
                        ProgPortalFeature::ppLight, 5L);
            }
        }

        /** No water inside the frame — bucketed in. */
        @EventHandler
        public void onBucketEmpty(PlayerBucketEmptyEvent event) {
            if (withinCorners(event.getBlock().getLocation())) {
                event.setCancelled(true);
                send(event.getPlayer(), "&cThe portal frame repels the "
                        + "water.");
            }
        }

        /** No water inside the frame — flowing in. */
        @EventHandler
        public void onFlow(BlockFromToEvent event) {
            if (withinCorners(event.getBlock().getLocation())) {
                event.setCancelled(true);
            }
        }

        /** Late joiners still see the socket glow (per-viewer lib). */
        @EventHandler
        public void onJoin(PlayerJoinEvent event) {
            Player player = event.getPlayer();
            Bukkit.getScheduler().runTaskLater(BlissMP.getInstance(), () -> {
                if (!player.isOnline()) {
                    return;
                }
                for (World w : Bukkit.getWorlds()) {
                    for (Entity entity : w.getEntitiesByClass(
                            Shulker.class)) {
                        if (entity.getScoreboardTags().contains("ppglow")) {
                            GlowingLib.setGlowing(
                                    entity, player, NamedTextColor.YELLOW);
                        }
                    }
                }
            }, 2L * 20L);
        }

        /** Protect the socketed obsidian and the portal itself. */
        @EventHandler
        public void onBlockBreak(BlockBreakEvent event) {
            if (!Boolean.TRUE.equals(Vars.get("Prog1"))) {
                return; // bare Skript line guards the whole block
            }
            Block block = event.getBlock();
            Player player = event.getPlayer();
            if (block.getType() == Material.OBSIDIAN) {
                String k = ppKey(block.getLocation());
                if (Vars.isTempSet("-progportal::filled::" + k)
                        && player.getGameMode() != GameMode.CREATIVE) {
                    event.setCancelled(true);
                    send(player, "&cThe portal holds its obsidian tight.");
                }
            } else if (block.getType() == Material.NETHER_PORTAL) {
                if (Vars.isTempSet("-progportal::lit")
                        && player.getGameMode() != GameMode.CREATIVE) {
                    event.setCancelled(true);
                }
            }
        }
    }
}
