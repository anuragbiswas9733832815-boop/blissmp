package com.blissmp.features.mythical;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.features.mythical.prismatic.PrismaticEdge;
import com.blissmp.commands.CommandManager;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Text;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Conversion of {@code Mythical/prismatic.sk} — the Prismatic Blade: mana
 * pool with regen, the ring of custom-model display dots around the holder,
 * the arc slash, the charged {@code long slash} (cone hit + block carving
 * with per-sid restore lists), the parry (perfect window, durability cost,
 * pushback), and the charge/parry/arm-swing input state machine.
 *
 * <p>Skript quirks kept: all {@code sin/cos} are degrees; the clock is a
 * session temp tick counter that stamps cooldown deadlines; the long slash
 * waits one tick per inner particle (112 ticks) before the regen wait;
 * {@code prismParticle} stays a console command; item damage is written
 * directly to the meta instead of the {@code item modify} console command
 * (same component, same value).</p>
 */
public final class PrismaticFeature implements Feature {

    private static final int[] CMD_TABLE = {656, 608, 616, 632, 640, 648,
            664};
    private static final String FX_TAG = "prismfx";
    /** The blade's lore-free identity: diamond sword, CMD14. */
    private static final int BLADE_CMD = 14;

    private Listener listener;
    private PrismaticEdge edge;
    private BukkitTask clockTask;
    private BukkitTask regenTask;
    private BukkitTask ringTask;

    @Override
    public String name() {
        return "Mythical/prismatic.sk";
    }

    @Override
    public void enable(BlissMP plugin) {
        // on load — session state (all temps, like Skript)
        for (int i = 1; i <= 7; i++) {
            Vars.setTemp("-prism::cmd::" + i, CMD_TABLE[i - 1]);
        }
        Vars.setTemp("-prism::clock", 0);
        Vars.setTemp("-prism::t", 0);
        Vars.setTemp("-prism::carve", true);
        Vars.setTemp("-prism::carvelen", 6);
        Vars.setTemp("-prism::regen", 200);
        Vars.setTemp("-prism::longdmg", 4);
        Vars.setTemp("-prism::sid", 0);
        Vars.deleteTemp("-prism::pending::*");
        Vars.deleteTemp("-prism::rs::*");
        Vars.deleteTemp("-prism::lc::*");
        Vars.deleteTemp("-prism::active::*");
        Vars.deleteTemp("-prism::dots::*");
        Vars.deleteTemp("-prism::cd::*");
        Vars.setTemp("-item::PEdgeItem", PrismaticEdge.createItem());
        edge = new PrismaticEdge();
        edge.enable(plugin);
        clearDisplays();

        listener = new PrismaticListener();
        plugin.getServer().getPluginManager().registerEvents(listener, plugin);
        plugin.getCommands().register(bladeHandler(), "prismaticblade", "pedge");
        plugin.getCommands().register(slashHandler(), "prismslash");
        plugin.getCommands().register(longHandler(), "prismlong");
        plugin.getCommands().register(edgeEffectsHandler(), "pedgefx");

        // every tick — the clock
        clockTask = plugin.getServer().getScheduler().runTaskTimer(
                plugin, () -> {
                    Object c = Vars.getTemp("-prism::clock");
                    int clock = c instanceof Number n ? n.intValue() : 0;
                    Vars.setTemp("-prism::clock", clock + 1);
                    edge.tick();
                }, 1L, 1L);
        // every5 ticks — mana regen + ring start/stop
        regenTask = plugin.getServer().getScheduler().runTaskTimer(
                plugin, this::tickRegenRing, 5L, 5L);
        // every tick — ring animation
        ringTask = plugin.getServer().getScheduler().runTaskTimer(
                plugin, this::tickRing, 1L, 1L);
    }

    @Override
    public void disable() {
        if (clockTask != null) {
            clockTask.cancel();
            clockTask = null;
        }
        if (regenTask != null) {
            regenTask.cancel();
            regenTask = null;
        }
        if (ringTask != null) {
            ringTask.cancel();
            ringTask = null;
        }
        if (edge != null) {
            edge.disable();
            edge = null;
        }
        restoreAll();
        clearDisplays();
        if (listener != null) {
            HandlerList.unregisterAll(listener);
            listener = null;
        }
    }

    // ------------------------------------------------------------------
    // helpers
    // ------------------------------------------------------------------

    private static String uuidKey(Player player) {
        return player.getUniqueId().toString();
    }

    private static int clock() {
        Object c = Vars.getTemp("-prism::clock");
        return c instanceof Number n ? n.intValue() : 0;
    }

    private static double degSin(double degrees) {
        return Math.sin(Math.toRadians(degrees));
    }

    private static double degCos(double degrees) {
        return Math.cos(Math.toRadians(degrees));
    }

    private static void send(Player player, String legacy) {
        player.sendMessage(Text.mm(legacy));
    }

    /** {@code prismCdReady(p, key)} */
    private static boolean cdReady(Player player, String key) {
        Object deadline = Vars.getTemp(
                "-prism::cd::" + uuidKey(player) + "::" + key);
        if (deadline == null) {
            return true;
        }
        return clock() >= (deadline instanceof Number n
                ? n.intValue() : Integer.MAX_VALUE);
    }

    /** {@code prismCdSet(p, key, ticks)} */
    private static void cdSet(Player player, String key, int ticks) {
        Vars.setTemp("-prism::cd::" + uuidKey(player) + "::" + key,
                clock() + ticks);
    }

    /** {@code prismCdLeft(p, key)} */
    private static int cdLeft(Player player, String key) {
        Object deadline = Vars.getTemp(
                "-prism::cd::" + uuidKey(player) + "::" + key);
        if (deadline == null) {
            return 0;
        }
        int left = (deadline instanceof Number n ? n.intValue() : 0)
                - clock();
        return Math.max(0, left);
    }

    /** {@code prismCdCut(p, key, ticks)} */
    private static void cdCut(Player player, String key, int ticks) {
        if (cdLeft(player, key) > ticks) {
            cdSet(player, key, ticks);
        }
    }

    /** Kill leftover {@code prismfx} displays (load + unload). */
    private static void clearDisplays() {
        for (World world : Bukkit.getWorlds()) {
            for (Entity entity : world.getEntities()) {
                if (entity instanceof ItemDisplay
                        && entity.getScoreboardTags().contains(FX_TAG)) {
                    entity.remove();
                }
            }
        }
    }

    /** {@code prismHolding(p)} — diamond sword with CMD14. */
    private static boolean holding(Player player) {
        ItemStack item = player.getInventory().getItemInMainHand();
        if (item.getType() != Material.DIAMOND_SWORD) {
            return false;
        }
        return com.blissmp.utils.Bliss.hasCustomModelData(item.getItemMeta(), BLADE_CMD);
    }

    /** {@code prismMana(p)} — temp pool, defaults to100. */
    private static double mana(Player player) {
        String key = "-prism::mana::" + uuidKey(player);
        Object v = Vars.getTemp(key);
        if (!(v instanceof Number)) {
            Vars.setTemp(key, 100);
            return 100;
        }
        return ((Number) v).doubleValue();
    }

    /** {@code prismSpend(p, cost)} */
    private static boolean spend(Player player, double cost) {
        double m = mana(player);
        if (m < cost) {
            return false;
        }
        Vars.setTemp("-prism::mana::" + uuidKey(player), m - cost);
        return true;
    }

    /** {@code prismGiveMana(p, amt)} — capped at100. */
    private static void giveMana(Player player, double amount) {
        Vars.setTemp("-prism::mana::" + uuidKey(player),
                Math.min(mana(player) + amount, 100));
    }

    /**
     * {@code prismView(o, h, fwd, side, rise)} — Skript's view offset with
     * degree trig.
     */
    private static Location view(Location o, double h, double fwd,
                                 double side, double rise) {
        double yaw = o.getYaw();
        double pitch = o.getPitch();
        double x = o.getX() + (0 - degSin(yaw)) * degCos(pitch) * fwd
                + (0 - degCos(yaw)) * side
                + (0 - degSin(yaw)) * degSin(pitch) * rise;
        double y = o.getY() + h + (0 - degSin(pitch)) * fwd
                + degCos(pitch) * rise;
        double z = o.getZ() + degCos(yaw) * degCos(pitch) * fwd
                + (0 - degSin(yaw)) * side
                + degCos(yaw) * degSin(pitch) * rise;
        return new Location(o.getWorld(), x, y, z);
    }

    /** {@code prismHue(h)} */
    private static Color hue(double h) {
        return Color.fromRGB(
                (int) Math.round(190 + 65 * degSin(h)),
                (int) Math.round(190 + 65 * degSin(h + 120)),
                (int) Math.round(190 + 65 * degSin(h + 240)));
    }

    /** {@code prismParticle(p, kind, l, spread, speed, count)} — console. */
    @SuppressWarnings("unused")
    private static void prismParticle(Player player, String kind,
                                      Location l, double spread,
                                      double speed, int count) {
        String cmd = "minecraft:execute as " + player.getUniqueId()
                + " at @s run particle " + kind + " "
                + l.getX() + " " + l.getY() + " " + l.getZ() + " "
                + spread + " " + spread + " " + spread + " "
                + speed + " " + count + " force";
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd);
    }

    /** {@code prismSound(p, sound, pitch)} — {@code minecraft:} prefixed. */
    private static void sound(Player player, String sound, float pitch) {
        player.playSound(player.getLocation(),
                "minecraft:" + sound, 1.0f, pitch);
    }

    /** {@code prismCustomSound(p, sound)} — full key. */
    private static void customSound(Player player, String sound) {
        player.playSound(player.getLocation(), sound, 1.0f, 1.0f);
    }

    /** {@code prismDisplay(l, model, size, tp)} — tagged item display. */
    private static ItemDisplay display(Location l, int model, double size,
                                       int tp) {
        ItemDisplay d = l.getWorld().spawn(l, ItemDisplay.class);
        d.setPersistent(false);
        d.addScoreboardTag(FX_TAG);
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            com.blissmp.utils.Bliss.setCustomModelData(meta, model);
            item.setItemMeta(meta);
        }
        d.setItemStack(item);
        d.setBillboard(Display.Billboard.CENTER);
        d.setTeleportDuration(tp);
        d.setShadowRadius(0);
        d.setBrightness(new Display.Brightness(15, 15));
        d.setTransformation(new Transformation(
                new Vector3f(0, 0, 0), new Quaternionf(),
                new Vector3f((float) size, (float) size, (float) size),
                new Quaternionf()));
        return d;
    }

    /** {@code prismRingPos(o, i, t)} */
    private static Location ringPos(Location o, int i, double t) {
        double a = 3.75 * i + t;
        return new Location(o.getWorld(),
                o.getX() + degCos(a) * 2.4,
                o.getY() + 0.05,
                o.getZ() + degSin(a) * 2.4);
    }

    /** {@code prismStart(p)} — spawn the96-dot ring. */
    private static void startRing(Player player) {
        String u = uuidKey(player);
        Vars.setTemp("-prism::active::*",
                appendPlayer(Vars.getTempList("-prism::active::*"),
                        player));
        List<Object> dots = new ArrayList<>();
        for (int i = 1; i <= 96; i++) {
            int cm = 624;
            if (i % 6 == 0) {
                int k = (int) (Math.floor(i / 6.0) % 7) + 1;
                cm = (Integer) Vars.getTemp("-prism::cmd::" + k);
            }
            Location pos = ringPos(player.getLocation(), i,
                    tempDouble("-prism::t"));
            dots.add(display(pos, cm, 1.5, 1));
        }
        Vars.setTemp("-prism::dots::" + u + "::*", dots);
    }

    private static List<Object> appendPlayer(List<Object> list,
                                             Player player) {
        List<Object> out = list == null ? new ArrayList<>() : list;
        if (!out.contains(player)) {
            out = new ArrayList<>(out);
            out.add(player);
        }
        return out;
    }

    private static double tempDouble(String key) {
        Object v = Vars.getTemp(key);
        return v instanceof Number n ? n.doubleValue() : 0;
    }

    /** {@code prismStop(p)} */
    private static void stopRing(Player player) {
        String u = uuidKey(player);
        List<Object> active = Vars.getTempList("-prism::active::*");
        if (active != null) {
            List<Object> copy = new ArrayList<>(active);
            copy.remove(player);
            Vars.setTemp("-prism::active::*", copy);
        }
        List<Object> dots = Vars.getTempList(
                "-prism::dots::" + u + "::*");
        if (dots != null) {
            for (Object dot : dots) {
                if (dot instanceof Entity entity) {
                    entity.remove();
                }
            }
        }
        Vars.deleteTemp("-prism::dots::" + u + "::*");
    }

    /** {@code prismFollowDots(p)} */
    private static void followDots(Player player) {
        String u = uuidKey(player);
        List<Object> dots = Vars.getTempList(
                "-prism::dots::" + u + "::*");
        if (dots == null) {
            return;
        }
        Location o = player.getLocation();
        int i = 0;
        for (Object dot : dots) {
            i++;
            if (dot instanceof Entity entity && entity.isValid()) {
                entity.teleport(ringPos(o, i, tempDouble("-prism::t")));
            }
        }
    }

    /** {@code prismArc(p)} — the90-point slash arc. */
    private static void arc(Player player) {
        Location o = player.getLocation();
        double tilt = ThreadLocalRandom.current().nextDouble(-35, 35);
        double cr = degCos(tilt);
        double sr = degSin(tilt);
        for (int n = 1; n <= 90; n++) {
            double f = (n - 45.5) / 45.5;
            double s = f * 4.2;
            double fw = 3.4 - 0.12 * s * s;
            Location l = view(o, 1.8, fw, s * cr, s * sr);
            double sz = 1.7 - 0.9 * Math.abs(f);
            if (n % 2 == 0) {
                player.spawnParticle(Particle.DUST, l, 2,
                        0.05, 0.05, 0.05, 0,
                        new Particle.DustOptions(
                                Color.fromRGB(205, 205, 210),
                                (float) sz));
            } else {
                player.spawnParticle(Particle.DUST, l, 2,
                        0.05, 0.05, 0.05, 0,
                        new Particle.DustOptions(
                                Color.fromRGB(140, 140, 146),
                                (float) sz));
            }
            if (n % 2 == 0) {
                player.spawnParticle(Particle.ELECTRIC_SPARK, l, 3,
                        0.12, 0.12, 0.12, 0.05);
            }
        }
    }

    /** {@code prismBurst(p, perfect)} */
    private static void burst(Player player, boolean perfect) {
        Location o = player.getLocation();
        int n = perfect ? 40 : 24;
        double r = perfect ? 2 : 1.3;
        for (int i = 1; i <= n; i++) {
            double a = i * (360.0 / n);
            Location l = view(o, 1.4, 1.8, degCos(a) * r, degSin(a) * r);
            player.spawnParticle(Particle.ELECTRIC_SPARK, l, 1,
                    0.05, 0.05, 0.05, 0.06);
        }
        if (perfect) {
            Location l = view(o, 1.4, 1.8, 0, 0);
            player.spawnParticle(Particle.END_ROD, l, 14,
                    0.3, 0.3, 0.3, 0.12);
        }
    }

    /** {@code prismProtected(b)} */
    private static boolean protectedBlock(Block b) {
        String name = b.getType().name().toLowerCase(Locale.ROOT);
        return name.contains("bedrock") || name.contains("obsidian")
                || name.contains("reinforced");
    }

    /**
     * {@code prismCarve(o, fwd, side, y0, sid)} — find the surface along
     * the view ray and cut the top two blocks (recorded for restore).
     */
    private static double carve(Location o, double fwd, double side,
                                double y0, int sid) {
        Location l = view(o, 0, fwd, side, 0);
        double x = l.getX();
        double z = l.getZ();
        World w = l.getWorld();
        String key = ((int) Math.floor(x)) + "_" + ((int) Math.floor(z));
        if (Vars.isTempSet("-prism::cc::" + sid + "::" + key)) {
            return y0;
        }
        Vars.setTemp("-prism::cc::" + sid + "::" + key, true);
        double fy = y0;
        boolean found = false;
        for (int i = 1; i <= 4 && !found; i++) {
            int yy = (int) Math.floor(y0) + 2 - i;
            Block b = w.getBlockAt((int) Math.floor(x), yy,
                    (int) Math.floor(z));
            Block up = b.getRelative(0, 1, 0);
            if (b.getType() != Material.AIR
                    && up.getType() == Material.AIR) {
                found = true;
                fy = yy;
            }
        }
        if (found && tempDouble("-prism::regen") > 0) {
            for (int i = 1; i <= 2; i++) {
                int yy = (int) fy - (i - 1);
                Location loc = new Location(w, Math.floor(x), yy,
                        Math.floor(z));
                Block cb = loc.getBlock();
                if (cb.getType() != Material.AIR
                        && !protectedBlock(cb)) {
                    // regen>0 guard: Skript only records+carves then
                    List<Object> locs = Vars.getTempList(
                            "-prism::rs::" + sid + "::l::*");
                    List<Object> data = Vars.getTempList(
                            "-prism::rs::" + sid + "::d::*");
                    List<Object> newLocs = locs == null
                            ? new ArrayList<>() : new ArrayList<>(locs);
                    List<Object> newData = data == null
                            ? new ArrayList<>() : new ArrayList<>(data);
                    newLocs.add(loc);
                    newData.add(cb.getBlockData());
                    Vars.setTemp("-prism::rs::" + sid + "::l::*",
                            newLocs);
                    Vars.setTemp("-prism::rs::" + sid + "::d::*",
                            newData);
                    cb.setType(Material.AIR);
                }
            }
        } else if (found) {
            // regen ==0 — Skript still carves, just without recording
            for (int i = 1; i <= 2; i++) {
                int yy = (int) fy - (i - 1);
                Location loc = new Location(w, Math.floor(x), yy,
                        Math.floor(z));
                Block cb = loc.getBlock();
                if (cb.getType() != Material.AIR
                        && !protectedBlock(cb)) {
                    cb.setType(Material.AIR);
                }
            }
        }
        return fy;
    }

    /** {@code prismRestore(sid)} */
    private static void restore(int sid) {
        List<Object> locs = Vars.getTempList(
                "-prism::rs::" + sid + "::l::*");
        List<Object> data = Vars.getTempList(
                "-prism::rs::" + sid + "::d::*");
        if (locs != null && data != null) {
            for (int i = 0; i < locs.size() && i < data.size(); i++) {
                if (locs.get(i) instanceof Location loc
                        && data.get(i) instanceof BlockData blockData
                        && loc.getWorld() != null) {
                    loc.getBlock().setBlockData(blockData);
                }
            }
        }
        Vars.deleteTemp("-prism::rs::" + sid + "::*");
        List<Object> pending = Vars.getTempList("-prism::pending::*");
        if (pending != null) {
            Vars.setTemp("-prism::pending::*", removePendingId(pending, sid));
        }
    }

    /** Removes a numeric slash ID by value (not list index) from the pending list. */
    public static List<Object> removePendingId(List<Object> pending, int sid) {
        List<Object> copy = new ArrayList<>(pending);
        copy.removeIf(v -> v instanceof Number n && n.intValue() == sid);
        return copy;
    }

    private static void restoreAll() {
        List<Object> pending = Vars.getTempList("-prism::pending::*");
        if (pending == null) {
            return;
        }
        for (Object sid : new ArrayList<>(pending)) {
            if (sid instanceof Number n) {
                restore(n.intValue());
            }
        }
    }

    /** {@code prismLongReady(p)} */
    private static boolean longReady(Player player) {
        String u = uuidKey(player);
        Object last = Vars.getTemp("-prism::lc::" + u);
        if (!(last instanceof Number lastNumber)) {
            return false;
        }
        int gap = clock() - lastNumber.intValue();
        if (gap < 2 || gap > 12) {
            return false;
        }
        if (!cdReady(player, "long")) {
            return false;
        }
        return mana(player) >= 20;
    }

    /** {@code prismLongHit(p)} — the forward cone. */
    private static void longHit(Player player) {
        Location o = player.getLocation();
        double fx = 0 - degSin(o.getYaw());
        double fz = degCos(o.getYaw());
        for (Entity e : player.getWorld().getNearbyEntities(o, 7, 7, 7)) {
            if (!(e instanceof LivingEntity living) || living == player) {
                continue;
            }
            if (living.getType().name().toLowerCase(Locale.ROOT)
                    .contains("armor stand")) {
                continue;
            }
            Location el = living.getLocation();
            double dx = el.getX() - o.getX();
            double dz = el.getZ() - o.getZ();
            double dy = el.getY() - o.getY();
            double dist = Math.sqrt(dx * dx + dz * dz);
            double dot = 1;
            if (dist > 0.1) {
                dot = (dx * fx + dz * fz) / dist;
            }
            if (dot >= 0.45 && Math.abs(dy) <= 3) {
                living.damage(tempDouble("-prism::longdmg") * 2.0); // Skript hearts -> HP
            }
        }
    }

    /**
     * {@code prismClickKind(p)} — swing state machine:2 = charged long,
     *1 = arc slash,0 = nothing.
     */
    private static int clickKind(Player player) {
        String u = uuidKey(player);
        Object last = Vars.getTemp("-prism::lc::" + u);
        if (last instanceof Number lastNumber) {
            int gap = clock() - lastNumber.intValue();
            if (gap >= 2 && gap <= 12 && cdReady(player, "long")
                    && spend(player, 20)) {
                Vars.deleteTemp("-prism::lc::" + u);
                cdSet(player, "long", 50);
                cdSet(player, "slash", 12);
                return 2;
            }
        }
        Vars.setTemp("-prism::lc::" + u, clock());
        if (trySlash(player)) {
            return 1;
        }
        return 0;
    }

    /** {@code prismTrySlash(p)} */
    private static boolean trySlash(Player player) {
        if (!cdReady(player, "slash")) {
            return false;
        }
        cdSet(player, "slash", 8);
        arc(player);
        return true;
    }

    /** {@code prismLongSlash(p)} — carve + sweep, then restore later. */
    private static void longSlash(Player player) {
        Location o = player.getLocation();
        o.setPitch(0);
        int sid = (tempInt("-prism::sid") + 1);
        Vars.setTemp("-prism::sid", sid);
        if (tempInt("-prism::regen") > 0) {
            List<Object> pending = Vars.getTempList("-prism::pending::*");
            List<Object> copy = pending == null
                    ? new ArrayList<>() : new ArrayList<>(pending);
            copy.add(sid);
            Vars.setTemp("-prism::pending::*", copy);
        }
        double t = ThreadLocalRandom.current().nextInt(10, 25 + 1);
        if (ThreadLocalRandom.current().nextInt(0, 2) == 0) {
            t = -t;
        }
        double ct = degCos(t);
        double st = degSin(t);
        sound(player, "entity.player.attack.sweep", 0.6f);
        customSound(player, "prismatic:prismaticblade.slash");
        longHit(player);
        if (Boolean.TRUE.equals(Vars.getTemp("-prism::carve"))) {
            double fy = Math.floor(o.getY()) - 1;
            double sl = ThreadLocalRandom.current().nextInt(20, 50 + 1);
            if (ThreadLocalRandom.current().nextInt(0, 2) == 0) {
                sl = -sl;
            }
            double cs = degCos(sl);
            double sn = degSin(sl);
            double half = tempDouble("-prism::carvelen") / 2;
            int steps = (tempInt("-prism::carvelen") * 2) + 1;
            for (int n = 1; n <= steps; n++) {
                double sVal = ((n - 1) / 2.0) - half;
                double bow = 0.07 * sVal * sVal;
                double sd2 = sVal * cs - bow * sn;
                double fw2 = 4.5 + sVal * sn + bow * cs;
                fy = carve(o, fw2, sd2, fy, sid);
                carve(o, fw2 + cs, sd2 - sn, fy, sid);
            }
            Vars.deleteTemp("-prism::cc::" + sid + "::*");
        }
        // the8×14 sweep — Skript waits one tick per inner draw
        final int[] k = {0};
        final BukkitTask[] task = new BukkitTask[1];
        task[0] = Bukkit.getScheduler().runTaskTimer(BlissMP.getInstance(),
                () -> {
                    k[0]++;
                    double ang = (k[0] - 56.5) / 56.5 * 32;
                    double u = 12 * degSin(ang);
                    double v = 12 * degCos(ang) - 12;
                    double sd = u * ct - v * st;
                    double ri = u * st + v * ct;
                    double fw = 5 - 0.05 * u * u;
                    Location l = view(o, 3, fw, sd, ri);
                    Color col = hue(k[0] * 3.2);
                    double sz = 1.8 - 0.8
                            * (Math.abs(ang) / 32);
                    player.spawnParticle(Particle.DUST, l, 2,
                            0.07, 0.07, 0.07, 0,
                            new Particle.DustOptions(col,
                                    (float) sz));
                    if (k[0] % 2 == 0) {
                        player.spawnParticle(
                                Particle.ELECTRIC_SPARK, l, 3,
                                0.14, 0.14, 0.14, 0.05);
                    }
                    player.spawnParticle(Particle.END_ROD, l, 3,
                            0.1, 0.1, 0.1, 0.02);
                    if (k[0] >= 112) {
                        if (task[0] != null) {
                            task[0].cancel();
                        }
                        int regen = tempInt("-prism::regen");
                        BlissMP plugin = BlissMP.getInstance();
                        if (regen > 0 && plugin != null && plugin.isEnabled()) {
                            Bukkit.getScheduler().runTaskLater(
                                    plugin,
                                    () -> restore(sid), regen);
                        }
                    }
                }, 0L, 1L);
    }

    private static int tempInt(String key) {
        Object v = Vars.getTemp(key);
        return v instanceof Number n ? n.intValue() : 0;
    }

    /** {@code prismFrame(p, o, sc, dist)} — the parry corner frame. */
    private static void frame(Player player, Location o, double sc,
                              double dist) {
        double[] cx = {-1, 1, 1, -1};
        double[] cy = {1, 1, -1, -1};
        double[] nx = {0, -1, 0, 1};
        double[] ny = {-1, 0, 1, 0};
        for (int k = 1; k <= 4; k++) {
            int k2 = k + 1 > 4 ? 1 : k + 1;
            double ax = cx[k - 1] * 0.9;
            double ay = cy[k - 1] * 1.05;
            double bx = cx[k2 - 1] * 0.9;
            double by = cy[k2 - 1] * 1.05;
            double inx = nx[k - 1];
            double iny = ny[k - 1];
            for (int n = 1; n <= 24; n++) {
                double t = (n - 1) / 23.0;
                double curve = degSin(t * 180) * 0.4 * sc;
                double lx = (ax + (bx - ax) * t) * sc + inx * curve;
                double ly = (ay + (by - ay) * t) * sc + iny * curve;
                Location l = view(o, 1.62, dist, lx, ly);
                player.spawnParticle(Particle.ELECTRIC_SPARK, l, 1,
                        0.03, 0.03, 0.03, 0.02);
            }
        }
    }

    /** {@code prismParryFx(p)} —30-tick frame animation. */
    private static void parryFx(Player player) {
        String u = uuidKey(player);
        final int[] tick = {0};
        final boolean[] alive = {true};
        final BukkitTask[] task = new BukkitTask[1];
        task[0] = Bukkit.getScheduler().runTaskTimer(BlissMP.getInstance(),
                () -> {
                    tick[0]++;
                    if (Vars.isTempSet("-prism::phit::" + u)) {
                        alive[0] = false;
                    } else if (tick[0] > 30) {
                        alive[0] = false;
                        cdSet(player, "parry",
                                cdLeft(player, "parry") + 20);
                    } else if (!player.isOnline()) {
                        alive[0] = false;
                    } else {
                        double ease = 1;
                        if (tick[0] <= 18) {
                            double q = tick[0] / 18.0;
                            ease = 1 - (1 - q) * (1 - q) * (1 - q);
                        }
                        double sc = 0.25 + 0.75 * ease;
                        double dist = 0.6 + (2.5 - 0.6) * ease;
                        frame(player, player.getLocation(), sc, dist);
                    }
                    if (!alive[0]) {
                        task[0].cancel();
                        Vars.deleteTemp("-prism::phit::" + u);
                        Vars.deleteTemp("-prism::parry::" + u);
                    }
                }, 1L, 1L);
    }

    /** {@code prismParry(p)} */
    private static void parry(Player player) {
        String u = uuidKey(player);
        if (Vars.isTempSet("-prism::parry::" + u)) {
            return;
        }
        if (!cdReady(player, "parry")) {
            return;
        }
        if (!spend(player, 25)) {
            return;
        }
        cdSet(player, "parry", 60);
        Vars.setTemp("-prism::pstart::" + u, clock());
        Vars.setTemp("-prism::parry::" + u, true);
        sound(player, "item.shield.block", 1.4f);
        customSound(player, "prismatic:prismaticblade.parry");
        parryFx(player);
    }

    /** {@code prismParryCost(dmg, heavy)} */
    private static int parryCost(double dmg, boolean heavy) {
        int c = (int) Math.ceil(dmg * 0.45);
        if (c < 3) {
            c = 3;
        }
        if (heavy && c < 9) {
            c = 9;
        }
        return Math.min(c, 10);
    }

    // ------------------------------------------------------------------
    // per-tick tasks
    // ------------------------------------------------------------------

    private void tickRegenRing() {
        List<Object> active = Vars.hasTempChildren("-prism::active::")
                ? Vars.getTempList("-prism::active::*")
                : null;
        for (Player player : Bukkit.getOnlinePlayers()) {
            double m = mana(player);
            if (m < 100) {
                Vars.setTemp("-prism::mana::"
                        + uuidKey(player), Math.min(m + 1.5, 100));
            }
            boolean isActive = active != null && active.contains(player);
            if (holding(player)) {
                if (!isActive) {
                    startRing(player);
                    active = Vars.getTempList("-prism::active::*");
                }
            } else if (isActive) {
                stopRing(player);
                active = Vars.hasTempChildren("-prism::active::")
                        ? Vars.getTempList("-prism::active::*")
                        : null;
            }
        }
    }

    private void tickRing() {
        List<Object> active = Vars.getTempList("-prism::active::*");
        if (active == null || active.isEmpty()) {
            return;
        }
        Vars.setTemp("-prism::t", tempDouble("-prism::t") + 1.5);
        for (Object entry : new ArrayList<>(active)) {
            if (!(entry instanceof Player player)
                    || !player.isOnline()) {
                List<Object> copy = new ArrayList<>(active);
                copy.remove(entry);
                Vars.setTemp("-prism::active::*", copy);
            } else {
                followDots(player);
            }
        }
    }

    // ------------------------------------------------------------------
    // commands
    // ------------------------------------------------------------------

    /** Creates a fresh Prismatic Blade item stack. */
    public static ItemStack buildBladeItem() {
        ItemStack item = new ItemStack(Material.DIAMOND_SWORD);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(Text.mm(
                    "&x&F&F&B&C&E&0ᴘ&x&F&4&C&1&E&1ʀ&x&E&8&C&5&E&2"
                            + "ɪ&x&D&D&C&A&E&3ꜱ&x&D&2&C&F&E&5ᴍ"
                            + "&x&C&7&D&4&E&6ᴀ&x&B&B&D&8&E&7ᴛ"
                            + "&x&B&0&D&D&E&8ɪ&x&A&E&E&2&E&6ᴄ "
                            + "&x&A&A&E&C&E&3ʙ&x&A&9&F&0&E&1ʟ"
                            + "&x&A&7&F&5&D&Fᴀ&x&A&5&F&A&D&Eᴅ"
                            + "&x&A&3&F&F&D&Cᴇ"));
            com.blissmp.utils.Bliss.setCustomModelData(meta, BLADE_CMD);
            item.setItemMeta(meta);
        }
        return item;
    }

    private CommandManager.CommandHandler bladeHandler() {
        return new CommandManager.CommandHandler() {
            @Override
            public boolean execute(org.bukkit.command.CommandSender sender,
                                   String label, String[] args) {
                if (!com.blissmp.utils.Bliss.isOpOrAdmin(sender)
                        && !sender.hasPermission("prismaticblade.give")) {
                    Text.send(sender, "&cYou don't have permission to use this command.");
                    return true;
                }
                if (args.length >= 1) {
                    String sub = args[0].toLowerCase(Locale.ROOT);
                    if ("cd".equals(sub)) {
                        Player target = args.length >= 2
                                ? com.blissmp.utils.Bliss.resolveOnlinePlayer(args[1])
                                : (sender instanceof Player p ? p : null);
                        if (target == null) {
                            Text.send(sender, "&cUsage: /" + label + " cd [player]");
                            return true;
                        }
                        Vars.deleteTemp("-prism::cd::" + uuidKey(target) + "::*");
                        edge.clearCooldown(target);
                        Vars.setTemp("-prism::mana::" + uuidKey(target), 100.0);
                        Text.send(sender, "<##A3FFDC>Reset Blade cooldowns and mana and Edge cooldowns for &f"
                                + target.getName() + "<##A3FFDC>.");
                        return true;
                    }
                    if ("clear".equals(sub)) {
                        restoreAll();
                        clearDisplays();
                        edge.clearVisuals();
                        Text.send(sender, "<##A3FFDC>Cleared Prismatic Blade and Edge displays.");
                        return true;
                    }
                    if ("charge".equals(sub)) {
                        if (!(sender instanceof Player player)) {
                            Text.send(sender, "&cOnly players can set their Edge charge.");
                            return true;
                        }
                        double charge;
                        try {
                            charge = args.length > 1 ? Double.parseDouble(args[1]) : 0;
                            if (!Double.isFinite(charge)) throw new NumberFormatException();
                        } catch (NumberFormatException ex) {
                            Text.send(sender, "&cUsage: /" + label + " charge [0-9]");
                            return true;
                        }
                        edge.setCharge(player, charge);
                        Text.send(sender, "<##A3FFDC>Prismatic Edge charge: &f" + Math.max(0, Math.min(9, charge)));
                        return true;
                    }
                    if ("edge".equals(sub)) {
                        Player target = args.length >= 2
                                ? com.blissmp.utils.Bliss.resolveOnlinePlayer(args[1])
                                : (sender instanceof Player p ? p : null);
                        if (target == null) {
                            Text.send(sender, "&cUsage: /" + label + " edge [player]");
                            return true;
                        }
                        target.getInventory().addItem(PrismaticEdge.createItem());
                        Text.send(sender, "<##A3FFDC>Gave the partially ported Prismatic Edge to &f" + target.getName());
                        return true;
                    }
                    if ("give".equals(sub)) {
                        Player target = args.length >= 2
                                ? com.blissmp.utils.Bliss.resolveOnlinePlayer(args[1])
                                : (sender instanceof Player p ? p : null);
                        if (target == null) {
                            Text.send(sender, "&cPlayer not found. Usage: /" + label + " give <player>");
                            return true;
                        }
                        target.getInventory().addItem(buildBladeItem());
                        Text.send(sender, "<##A3FFDC>Gave &fPrismatic Blade <##A3FFDC>to &f"
                                + target.getName() + "<##A3FFDC>.");
                        return true;
                    }
                    Player target = com.blissmp.utils.Bliss.resolveOnlinePlayer(args[0]);
                    if (target != null) {
                        target.getInventory().addItem(buildBladeItem());
                        Text.send(sender, "<##A3FFDC>Gave &fPrismatic Blade <##A3FFDC>to &f"
                                + target.getName() + "<##A3FFDC>.");
                        return true;
                    }
                    Text.send(sender, "&cUsage: /" + label + " [give|edge|charge|cd|clear] [player]");
                    return true;
                }
                if (!(sender instanceof Player player)) {
                    Text.send(sender, "&cUsage: /" + label + " give <player>");
                    return true;
                }
                player.getInventory().addItem(buildBladeItem());
                Text.send(sender, "<##A3FFDC>Gave you the &fPrismatic Blade<##A3FFDC>.");
                return true;
            }

            @Override
            public List<String> tabComplete(org.bukkit.command.CommandSender sender,
                                            String label, String[] args) {
                if (args.length == 1) {
                    List<String> opts = new ArrayList<>(List.of("give", "edge", "charge", "cd", "clear"));
                    for (Player p : Bukkit.getOnlinePlayers()) opts.add(p.getName());
                    return CommandManager.filter(opts, args[0]);
                }
                if (args.length == 2 && ("give".equalsIgnoreCase(args[0])
                        || "edge".equalsIgnoreCase(args[0]) || "cd".equalsIgnoreCase(args[0]))) {
                    List<String> names = new ArrayList<>();
                    for (Player p : Bukkit.getOnlinePlayers()) names.add(p.getName());
                    return CommandManager.filter(names, args[1]);
                }
                return List.of();
            }
        };
    }

    private CommandManager.CommandHandler edgeEffectsHandler() {
        return new CommandManager.CommandHandler() {
            @Override public boolean execute(org.bukkit.command.CommandSender sender, String label, String[] args) {
                if (!sender.isOp()) { Text.send(sender, "&cYou don't have permission to use this command."); return true; }
                if (args.length != 2) { Text.send(sender, "&cUsage: /" + label + " <star|spark|spin|mini|slash|long|world> <player>"); return true; }
                Player target = com.blissmp.utils.Bliss.resolveOnlinePlayer(args[1]);
                if (target == null) { Text.send(sender, "&cPlayer not found."); return true; }
                if (!edge.effect(target, args[0])) Text.send(sender, "&cUnknown Prismatic Edge effect.");
                return true;
            }
            @Override public List<String> tabComplete(org.bukkit.command.CommandSender sender, String label, String[] args) {
                if (!sender.isOp()) return List.of();
                if (args.length == 1) return CommandManager.filter(List.of("star", "spark", "spin", "mini", "slash", "long", "world"), args[0]);
                if (args.length == 2) {
                    List<String> names = new ArrayList<>();
                    for (Player player : Bukkit.getOnlinePlayers()) names.add(player.getName());
                    return CommandManager.filter(names, args[1]);
                }
                return List.of();
            }
        };
    }

    private CommandManager.CommandHandler slashHandler() {
        return new CommandManager.CommandHandler() {
            @Override
            public boolean execute(org.bukkit.command.CommandSender sender,
                                   String label, String[] args) {
                if (sender instanceof Player player) {
                    arc(player);
                }
                return true;
            }
        };
    }

    private CommandManager.CommandHandler longHandler() {
        return new CommandManager.CommandHandler() {
            @Override
            public boolean execute(org.bukkit.command.CommandSender sender,
                                   String label, String[] args) {
                if (sender instanceof Player player) {
                    longSlash(player);
                }
                return true;
            }
        };
    }

    // ------------------------------------------------------------------
    // events
    // ------------------------------------------------------------------

    private final class PrismaticListener implements Listener {

        /** Arm swing — charged long slash release. */
        @EventHandler
        public void onArmSwing(PlayerAnimationEvent event) {
            Player player = event.getPlayer();
            if (!holding(player)) {
                return;
            }
            if (clickKind(player) == 2) {
                longSlash(player);
            }
        }

        /** Right click — parry. */
        @EventHandler
        public void onRightClick(PlayerInteractEvent event) {
            if (event.getHand() != org.bukkit.inventory.EquipmentSlot.HAND) {
                return;
            }
            if (event.getAction() != Action.RIGHT_CLICK_AIR
                    && event.getAction() != Action.RIGHT_CLICK_BLOCK) {
                return;
            }
            Player player = event.getPlayer();
            if (holding(player)) {
                parry(player);
            }
        }

        /** Attacking without enough charge — sweep sound. */
        @EventHandler(ignoreCancelled = true)
        public void onAttackSound(EntityDamageByEntityEvent event) {
            if (!(event.getDamager() instanceof Player attacker)) {
                return;
            }
            if (!holding(attacker)) {
                return;
            }
            if (cdReady(attacker, "slash") && !longReady(attacker)) {
                attacker.playSound(attacker.getLocation(),
                        "prismatic:prismaticblade.slash", 1.0f, 1.0f);
            }
        }

        /** Taking a hit while parrying — perfect window or durability. */
        @EventHandler(ignoreCancelled = true)
        public void onDamaged(EntityDamageEvent event) {
            if (!(event.getEntity() instanceof Player victim)) {
                return;
            }
            if (!(event instanceof EntityDamageByEntityEvent byEntity)) {
                return;
            }
            Entity attacker = byEntity.getDamager();
            String u = uuidKey(victim);
            if (!Vars.isTempSet("-prism::parry::" + u)) {
                return;
            }
            if (!holding(victim)) {
                return;
            }
            Vars.deleteTemp("-prism::parry::" + u);
            Vars.setTemp("-prism::phit::" + u, true);
            double dmg = event.getDamage();

            boolean mace = false;
            if (attacker instanceof Player attackerPlayer) {
                mace = attackerPlayer.getInventory()
                        .getItemInMainHand().getType().name()
                        .toLowerCase(Locale.ROOT).contains("mace");
            } else if (attacker instanceof LivingEntity living) {
                mace = living.getEquipment() != null
                        && living.getEquipment().getItemInMainHand()
                        .getType().name().toLowerCase(Locale.ROOT)
                        .contains("mace");
            }
            boolean heavy = mace || dmg >= 12;

            int pstart = tempInt("-prism::pstart::" + u);
            if (clock() - pstart <= 8) {
                // perfect parry
                event.setCancelled(true);
                customSound(victim,
                        "prismatic:prismaticblade.parry.perfect");
                burst(victim, true);
                giveMana(victim, 25);
                cdCut(victim, "parry", 10);
                if (attacker instanceof LivingEntity living) {
                    pushBack(living, victim, mace ? 2 : 1.2);
                }
            } else {
                int cost = parryCost(dmg, heavy);
                ItemStack tool = victim.getInventory()
                        .getItemInMainHand();
                Integer damageValue = tool.getData(
                        io.papermc.paper.datacomponent
                                .DataComponentTypes.DAMAGE);
                int taken = damageValue == null ? 0 : damageValue;
                int maxDur = tool.getType().getMaxDurability();
                int left = maxDur - taken;
                event.setCancelled(true);
                burst(victim, false);
                if (cost >= left) {
                    victim.getInventory().setItemInMainHand(
                            new ItemStack(Material.AIR));
                    sound(victim, "item.shield.break", 1.0f);
                } else {
                    tool.setData(io.papermc.paper.datacomponent
                            .DataComponentTypes.DAMAGE, taken + cost);
                    victim.getInventory().setItemInMainHand(tool);
                    sound(victim, "item.shield.block", 0.8f);
                    cdCut(victim, "parry", 40);
                }
                if (attacker instanceof LivingEntity living) {
                    pushBack(living, victim,
                            mace ? 1.6 : 1.2);
                }
            }
        }

        /** Skript {@code push X backwards at speed s}. */
        private void pushBack(LivingEntity target, Player from,
                              double speed) {
            Location dir = target.getLocation();
            double yaw = Math.toRadians(dir.getYaw());
            // backwards = opposite of the target's own facing
            // backwards = opposite of the entity's facing
            double vx = Math.sin(yaw) * speed;
            double vz = -Math.cos(yaw) * speed;
            target.setVelocity(target.getVelocity().add(
                    new org.bukkit.util.Vector(vx, 0, vz)));
        }

        @EventHandler
        public void onQuit(PlayerQuitEvent event) {
            Player player = event.getPlayer();
            String u = uuidKey(player);
            stopRing(player);
            Vars.deleteTemp("-prism::cd::" + u + "::*");
            Vars.deleteTemp("-prism::lc::" + u);
            Vars.deleteTemp("-prism::pstart::" + u);
            Vars.deleteTemp("-prism::parry::" + u);
            Vars.deleteTemp("-prism::phit::" + u);
        }

        @EventHandler
        public void onDeath(PlayerDeathEvent event) {
            Player victim = event.getEntity();
            stopRing(victim);
            String u = uuidKey(victim);
            Vars.deleteTemp("-prism::cd::" + u + "::*");
            Vars.deleteTemp("-prism::lc::" + u);
            Vars.deleteTemp("-prism::parry::" + u);
            Vars.deleteTemp("-prism::phit::" + u);
        }
    }
}
