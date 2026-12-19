package com.blissmp.features.dev;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.commands.CommandManager.CommandHandler;
import com.blissmp.features.gems.speed.SpeedGemFeature;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Fireball;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * {@code Dev/blisswave.sk} — the Bliss Wave event: waves of VexBot-controlled
 * gem bots spawned around a player, with per-gem AI kits, abilities, boss bar
 * and particle theatre.
 *
 * <p>VexBot integration is console-command based and optional (row note):
 * {@code vexbot spawn x y z} detects the new player, {@code vexbot givekit
 * blissp4 <name>} gears it; without VexBot running {@code bwSummon} simply
 * finds no new player and the wave aborts with the admin hint.</p>
 *
 * <p>All Skript state lives in temp Vars with the {@code -} prefix kept:
 * {@code -BW::active/session/center/amount/wave/phase/bar/total/empty},
 * {@code -BW::bots::}/{@code -BW::gem::}/{@code -BW::tag::} (tag = TextDisplay
 * UUID), {@code -BW::target/cd/gcd/swing/unlucky/lockuntil/locktype/heartlock/
 * proj/projowner::}, {@code -BWcfg::*} options.</p>
 */
public class BlissWaveFeature implements Feature {

    // ------------------------------------------------------------------
    // Options (blisswave.sk header)
    // ------------------------------------------------------------------
    private static final String PREFIX = "<##A01FFF>&lʙʟɪss <##FE04B4>&lᴡᴀᴠᴇ &8» &7";
    private static final String TITLE =
            "<##A01FFF>&lʙ<##B01BEB>&lʟ<##C017D7>&lɪ<##D012C3>&ls<##E00EAF>&ls "
            + "<##EF0A9B>&lᴡ<##F50E7A>&lᴀ<##F9285A>&lᴠ<##FE4F3A>&lᴇ";
    private static final String SPAWN_COMMAND = "vexbot spawn %{_x}% %{_y}% %{_z}%";
    private static final String KIT_COMMAND = "vexbot givekit blissp4 %{_bn}%";
    private static final boolean BACKUP_KIT = true;
    private static final boolean SKRIPT_PVP = true;
    private static final double HIT_RANGE = 3.2;
    private static final long HIT_DELAY_MS = 550;
    private static final double CHASE_SPEED = 0.3;
    private static final String CLEANUP_COMMAND = "none";
    private static final String TEAM_NAME = "blisswave";
    private static final String TARGET_COMMAND = "none";
    private static final int DEFAULT_BOTS = 15;
    private static final int EXTRA_PER_WAVE = 2;
    private static final int MAX_BOTS = 50;
    private static final int MAX_WAVES = 5;
    private static final int BREAK_TIME = 5;
    private static final List<String> GEMS = List.of("fire", "flux", "life", "puff",
            "speed", "strength", "wealth", "astra");
    private static final double AGGRO_RANGE = 30;
    private static final double ARENA_RADIUS = 60;
    private static final int ABILITY_CHANCE = 45;
    private static final boolean CLEAR_BOT_DROPS = true;
    private static final boolean GIVE_GEM_ITEM = true;

    // ------------------------------------------------------------------
    // Small helpers
    // ------------------------------------------------------------------
    private static BlissMP plugin() {
        return BlissMP.getPlugin(BlissMP.class);
    }

    private static void later(long ticks, Runnable r) {
        if (ticks <= 0) {
            r.run();
            return;
        }
        Bukkit.getScheduler().runTaskLater(plugin(), r, ticks);
    }

    private static long now() {
        return System.currentTimeMillis();
    }

    private static void send(Player p, String s) {
        p.sendMessage(Text.mm(s));
    }

    private static void actionbar(Player p, String s) {
        p.sendActionBar(Text.mm(s));
    }

    private static void soundAt(Location l, String key, float vol, float pitch) {
        if (l == null || l.getWorld() == null) {
            return;
        }
        l.getWorld().playSound(Sound.sound(com.blissmp.utils.Bliss.soundKey(key), Sound.Source.MASTER,
                vol, pitch), l.getX(), l.getY(), l.getZ());
    }

    private static void soundTo(Player p, String key, float vol, float pitch) {
        p.playSound(Sound.sound(com.blissmp.utils.Bliss.soundKey(key), Sound.Source.MASTER,
                vol, pitch), p.getLocation().getX(), p.getLocation().getY(),
                p.getLocation().getZ());
    }

    private static void titleTo(Player p, String title, String sub,
                                double inSec, double staySec, double outSec) {
        var times = Title.Times.times(Duration.ofMillis((long) (inSec * 1000)),
                Duration.ofMillis((long) (staySec * 1000)),
                Duration.ofMillis((long) (outSec * 1000)));
        p.showTitle(Title.title(Text.mm(title), Text.mm(sub), times));
    }

    private static boolean chance(int pct) {
        return ThreadLocalRandom.current().nextInt(100) < pct;
    }

    private static int randInt(int lo, int hi) {
        return ThreadLocalRandom.current().nextInt(lo, hi + 1);
    }

    private static double randDouble(double lo, double hi) {
        return ThreadLocalRandom.current().nextDouble(lo, hi);
    }

    private static Location offset(Location l, Vector v) {
        return l.clone().add(v);
    }

    private static void setLen(Vector v, double len) {
        if (v.lengthSquared() > 0) {
            v.normalize().multiply(len);
        }
    }

    // ------------------------------------------------------------------
    // Temp-var accessors (Skript -BW::* kept verbatim)
    // ------------------------------------------------------------------
    private static Object tget(String key) {
        return Vars.getTemp(key);
    }

    private static void tset(String key, Object value) {
        Vars.setTemp(key, value);
    }

    private static void tdel(String key) {
        Vars.deleteTemp(key);
    }

    private static boolean ttrue(String key) {
        return Boolean.TRUE.equals(Vars.getTemp(key));
    }

    private static boolean sessionOk(long sid) {
        Object s = Vars.getTemp("-BW::session");
        return s instanceof Long l && l == sid;
    }

    private static long session() {
        Object s = Vars.getTemp("-BW::session");
        return s instanceof Long l ? l : -1L;
    }

    private static String phase() {
        Object s = Vars.getTemp("-BW::phase");
        return s == null ? "" : s.toString();
    }

    /** Direct children of a temp list key ({@code key::*}) as a value list. */
    @SuppressWarnings("unchecked")
    private static List<Object> tempList(String listKey) {
        Object v = Vars.getTemp(listKey);
        if (v instanceof List) {
            return new ArrayList<>((List<Object>) v);
        }
        return new ArrayList<>();
    }

    private static int botCount() {
        return tempList("-BW::bots::*").size();
    }

    // ------------------------------------------------------------------
    // Boss bar (field + -BW::bar for parity)
    // ------------------------------------------------------------------
    private BossBar bar;

    private void barShow(Player p) {
        if (bar != null) {
            p.showBossBar(bar);
        }
    }

    private void barHide(Player p) {
        if (bar != null) {
            p.hideBossBar(bar);
        }
    }

    private void barColor(BossBar.Color c) {
        if (bar != null) {
            bar.color(c);
        }
    }

    private void barProgress(double pct) {
        if (bar != null) {
            bar.progress((float) Math.max(0, Math.min(100, pct)) / 100f);
        }
    }

    private void barTitle(String t) {
        if (bar != null) {
            bar.name(Text.mm(t));
        }
    }

    // ------------------------------------------------------------------
    // Feature lifecycle
    // ------------------------------------------------------------------
    private org.bukkit.scheduler.BukkitRunnable meleeTask;
    private org.bukkit.scheduler.BukkitRunnable thinkTask;
    private org.bukkit.scheduler.BukkitRunnable emptyTask;

    @Override
    public String name() {
        return "blisswave";
    }

    @Override
    public void enable(BlissMP p) {
        // on load: option mirror + hard reset
        tset("-BWcfg::backup-kit", String.valueOf(BACKUP_KIT));
        tset("-BWcfg::cleanup-command", CLEANUP_COMMAND);
        tset("-BWcfg::clear-bot-drops", String.valueOf(CLEAR_BOT_DROPS));
        tset("-BWcfg::give-gem-item", String.valueOf(GIVE_GEM_ITEM));
        tset("-BWcfg::skript-pvp", String.valueOf(SKRIPT_PVP));
        tset("-BWcfg::target-command", TARGET_COMMAND);
        bwHardReset();

        listener = new Handler();
        Bukkit.getPluginManager().registerEvents(listener, p);
        p.getCommands().register(new BlissWaveCommand(), "blisswave");

        // every 2 ticks: tag follow + bot melee
        meleeTask = new org.bukkit.scheduler.BukkitRunnable() {
            @Override
            public void run() {
                meleeTick();
            }
        };
        meleeTask.runTaskTimer(p, 2L, 2L);

        // every 10 ticks: think + bar + roster
        thinkTask = new org.bukkit.scheduler.BukkitRunnable() {
            @Override
            public void run() {
                thinkTick();
            }
        };
        thinkTask.runTaskTimer(p, 10L, 10L);

        // every 2 seconds: idle-defeat check
        emptyTask = new org.bukkit.scheduler.BukkitRunnable() {
            @Override
            public void run() {
                emptyTick();
            }
        };
        emptyTask.runTaskTimer(p, 40L, 40L);
    }

    private Listener listener;

    @Override
    public void disable() {
        if (listener != null) {
            HandlerList.unregisterAll(listener);
            listener = null;
        }
        bwHardReset(); // on unload
        if (meleeTask != null) {
            meleeTask.cancel();
            meleeTask = null;
        }
        if (thinkTask != null) {
            thinkTask.cancel();
            thinkTask = null;
        }
        if (emptyTask != null) {
            emptyTask.cancel();
            emptyTask = null;
        }
    }

    // ------------------------------------------------------------------
    // Core state
    // ------------------------------------------------------------------
    /** {@code bwHardReset()} — prog: kill everything and wipe -BW::*. */
    private void bwHardReset() {
        for (Object tag : tempList("-BW::tag::*")) {
            Entity e = resolveEntity(tag);
            if (e != null) {
                e.remove();
            }
        }
        for (Object bot : tempList("-BW::bots::*")) {
            if (bot instanceof Player b && !b.isDead()) {
                b.setHealth(0);
            }
        }
        if (bar != null) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                p.hideBossBar(bar);
            }
            bar = null;
        }
        // direct scalars + every single-level subtree (nested cd keys are
        // per-bot-uuid and go stale harmlessly)
        tdel("-BW::*");
        tdel("-BW::bots::*");
        tdel("-BW::gem::*");
        tdel("-BW::tag::*");
        tdel("-BW::target::*");
        tdel("-BW::swing::*");
        tdel("-BW::unlucky::*");
        tdel("-BW::lockuntil::*");
        tdel("-BW::locktype::*");
        tdel("-BW::heartlock::*");
        tdel("-BW::proj::*");
        tdel("-BW::projowner::*");
        tdel("-BW::gcd::*");
        tdel("-BW::bar");
    }

    private static Entity resolveEntity(Object stored) {
        if (stored instanceof Entity e) {
            return e;
        }
        if (stored != null) {
            try {
                return Bukkit.getEntity(UUID.fromString(stored.toString()));
            } catch (IllegalArgumentException ex) {
                return null;
            }
        }
        return null;
    }

    /** {@code bwTeamSetup()} — namespaced console team commands to avoid plugin overrides. */
    private static void bwTeamSetup() {
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "minecraft:team remove " + TEAM_NAME);
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "minecraft:team add " + TEAM_NAME);
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(),
                "minecraft:team modify " + TEAM_NAME + " friendlyFire false");
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(),
                "minecraft:team modify " + TEAM_NAME + " color light_purple");
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(),
                "minecraft:team modify " + TEAM_NAME + " prefix \"[Wave] \"");
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(),
                "minecraft:team modify " + TEAM_NAME + " collisionRule pushOtherTeams");
    }

    /** {@code bwSetTarget(b, t)} — prog.sk target var (+ optional command). */
    private static void bwSetTarget(Player b, Player t) {
        String u = b.getUniqueId().toString();
        if (tget("-BW::target::" + u) == t) {
            return;
        }
        tset("-BW::target::" + u, t);
        if ("none".equals(tget("-BWcfg::target-command"))) {
            return;
        }
        String cmd = String.valueOf(tget("-BWcfg::target-command"))
                .replace("%{_bn}%", b.getName())
                .replace("%{_tn}%", t.getName());
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd);
    }

    /** {@code bwKit(b)} — full netherite VexBot kit. */
    private static void bwKit(Player b) {
        b.getInventory().setHelmet(enchant(new ItemStack(Material.NETHERITE_HELMET),
                new Enchant(org.bukkit.enchantments.Enchantment.PROTECTION, 4),
                new Enchant(org.bukkit.enchantments.Enchantment.UNBREAKING, 3)));
        b.getInventory().setChestplate(enchant(new ItemStack(Material.NETHERITE_CHESTPLATE),
                new Enchant(org.bukkit.enchantments.Enchantment.PROTECTION, 4),
                new Enchant(org.bukkit.enchantments.Enchantment.UNBREAKING, 3)));
        b.getInventory().setLeggings(enchant(new ItemStack(Material.NETHERITE_LEGGINGS),
                new Enchant(org.bukkit.enchantments.Enchantment.PROTECTION, 4),
                new Enchant(org.bukkit.enchantments.Enchantment.UNBREAKING, 3)));
        b.getInventory().setBoots(enchant(new ItemStack(Material.NETHERITE_BOOTS),
                new Enchant(org.bukkit.enchantments.Enchantment.PROTECTION, 4),
                new Enchant(org.bukkit.enchantments.Enchantment.FEATHER_FALLING, 4),
                new Enchant(org.bukkit.enchantments.Enchantment.UNBREAKING, 3)));
        b.getInventory().setItem(0, enchant(new ItemStack(Material.NETHERITE_SWORD),
                new Enchant(org.bukkit.enchantments.Enchantment.SHARPNESS, 5),
                new Enchant(org.bukkit.enchantments.Enchantment.UNBREAKING, 3),
                new Enchant(org.bukkit.enchantments.Enchantment.FIRE_ASPECT, 2)));
        b.getInventory().setItem(1, enchant(new ItemStack(Material.NETHERITE_AXE),
                new Enchant(org.bukkit.enchantments.Enchantment.SHARPNESS, 5),
                new Enchant(org.bukkit.enchantments.Enchantment.UNBREAKING, 3)));
        b.getInventory().setItem(2, new ItemStack(Material.GOLDEN_APPLE, 16));
        b.getInventory().setItem(3, new ItemStack(Material.TOTEM_OF_UNDYING, 3));
        b.getInventory().setItemInOffHand(new ItemStack(Material.TOTEM_OF_UNDYING));
        b.getInventory().setHeldItemSlot(0);
    }

    private record Enchant(org.bukkit.enchantments.Enchantment e, int lvl) {}

    private static ItemStack enchant(ItemStack it, Enchant... ens) {
        ItemMeta meta = it.getItemMeta();
        for (Enchant en : ens) {
            if (en.e() != null) {
                meta.addEnchant(en.e(), en.lvl(), true);
            }
        }
        it.setItemMeta(meta);
        return it;
    }

    /** {@code bwFace(b, t)}. */
    private static void bwFace(Player b, Player t) {
        Location lc = b.getLocation();
        lc.setDirection(t.getLocation().toVector().subtract(b.getLocation().toVector()));
        b.setRotation(lc.getYaw(), lc.getPitch());
    }

    /** {@code bwMelee(b)} — chase/attack AI (every 2 ticks). */
    private void bwMelee(Player b) {
        String u = b.getUniqueId().toString();
        Object tobj = tget("-BW::target::" + u);
        if (!(tobj instanceof Player t)) {
            return;
        }
        if (!bwValid(t)) {
            return;
        }
        if (t.getWorld() != b.getWorld()) {
            return;
        }
        double d = b.getLocation().distance(t.getLocation());
        if (d > AGGRO_RANGE) {
            return;
        }
        bwFace(b, t);
        if (d <= HIT_RANGE) {
            Object swing = tget("-BW::swing::" + u);
            long swingAt = swing instanceof Long s ? s : 0L;
            if (swingAt <= now()) {
                tset("-BW::swing::" + u, now() + HIT_DELAY_MS);
                b.swingMainHand();
                b.attack(t);
            }
        } else {
            Vector v = t.getLocation().toVector().subtract(b.getLocation().toVector());
            v.setY(0);
            if (v.length() > 0.1) {
                setLen(v, CHASE_SPEED);
                Vector old = b.getVelocity();
                if (Bliss.isOnGround(b)) {
                    Location ahead = b.getLocation().clone().add(0, 0.5, 0).add(v);
                    if (ahead.getBlock().getType().isSolid()) {
                        v.setY(0.42);
                    } else {
                        v.setY(old.getY());
                    }
                } else {
                    v.setY(old.getY());
                }
                b.setVelocity(v);
            }
        }
    }

    /** {@code bwPower()} / {@code bwCdScale()}. */
    private static double bwPower() {
        Object w = tget("-BW::wave");
        int wave = w instanceof Number n ? n.intValue() : 1;
        return 1 + (wave - 1) * 0.12;
    }

    private static double bwCdScale() {
        Object w = tget("-BW::wave");
        int wave = w instanceof Number n ? n.intValue() : 1;
        return Math.max(0.45, 1 - (wave - 1) * 0.08);
    }

    /** {@code bwIsBot(e)} / {@code bwValid(p)} / {@code bwFighters()}. */
    private static boolean bwIsBot(Entity e) {
        return tget("-BW::bots::" + e.getUniqueId()) != null;
    }

    private static boolean bwValid(Player p) {
        if (p.isDead()) {
            return false;
        }
        if (bwIsBot(p)) {
            return false;
        }
        return p.getGameMode() != org.bukkit.GameMode.CREATIVE
                && p.getGameMode() != org.bukkit.GameMode.SPECTATOR;
    }

    private static List<Player> bwFighters() {
        List<Player> out = new ArrayList<>();
        Object c = tget("-BW::center");
        if (!(c instanceof Location center)) {
            return out;
        }
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getWorld().equals(center.getWorld())
                    && p.getLocation().distance(center) <= ARENA_RADIUS && !bwIsBot(p)) {
                out.add(p);
            }
        }
        return out;
    }

    /** {@code bwReady(b, a)} / {@code bwUse(b, a, s)}. */
    private static boolean bwReady(Player b, String a) {
        String k = b.getUniqueId() + "::" + a;
        Object cd = tget("-BW::cd::" + k);
        if (cd == null) {
            return true;
        }
        return cd instanceof Long l && l <= now();
    }

    private static void bwUse(Player b, String a, double secs) {
        String k = b.getUniqueId() + "::" + a;
        tset("-BW::cd::" + k, now() + (long) (secs * 1000 * bwCdScale()));
        tset("-BW::gcd::" + b.getUniqueId(), now() + 2500);
    }

    /** {@code bwHit(b, t, hearts)} — hearts are doubled into HP. */
    private static void bwHit(Player b, Player t, double hearts) {
        if (t.isDead()) {
            return;
        }
        double amt = hearts * 2 * bwPower();
        t.setNoDamageTicks(0);
        if (!b.isDead()) {
            t.damage(amt, b);
        } else {
            t.damage(amt);
        }
    }

    // ------------------------------------------------------------------
    // Gem presentation tables
    // ------------------------------------------------------------------
    static String bwHex(String g) {
        return switch (g) {
            case "fire" -> "<##FE8120>";
            case "flux" -> "<##5ED7FF>";
            case "life" -> "<##FE04B4>";
            case "puff" -> "<##EFEFEF>";
            case "speed" -> "<##FEFD17>";
            case "strength" -> "<##F10103>";
            case "wealth" -> "<##0EC912>";
            default -> "<##A01FFF>";
        };
    }

    static String bwName(String g) {
        return switch (g) {
            case "fire" -> "ғɪʀᴇ";
            case "flux" -> "ғʟᴜx";
            case "life" -> "ʟɪғᴇ";
            case "puff" -> "ᴘᴜғғ";
            case "speed" -> "sᴘᴇᴇᴅ";
            case "strength" -> "sᴛʀᴇɴɢᴛʜ";
            case "wealth" -> "ᴡᴇᴀʟᴛʜ";
            default -> "ᴀsᴛʀᴀ";
        };
    }

    static Color bwRGB(String g) {
        return switch (g) {
            case "fire" -> Color.fromRGB(254, 129, 32);
            case "flux" -> Color.fromRGB(94, 215, 255);
            case "life" -> Color.fromRGB(254, 4, 180);
            case "puff" -> Color.fromRGB(239, 239, 239);
            case "speed" -> Color.fromRGB(254, 253, 23);
            case "strength" -> Color.fromRGB(241, 1, 3);
            case "wealth" -> Color.fromRGB(14, 201, 18);
            default -> Color.fromRGB(160, 31, 255);
        };
    }

    static int bwCMD(String g) {
        return switch (g) {
            case "fire" -> 2;
            case "flux" -> 16;
            case "life" -> 4;
            case "puff" -> 6;
            case "speed" -> 8;
            case "strength" -> 10;
            case "wealth" -> 12;
            default -> 14;
        };
    }

    static ItemStack bwGemItem(String g) {
        ItemStack i = new ItemStack(Material.PRISMARINE_SHARD);
        ItemMeta meta = i.getItemMeta();
        Bliss.setCustomModelData(meta, bwCMD(g));
        meta.displayName(Text.parse(bwHex(g) + "&l" + bwName(g) + " <##FFD773>ɢᴇᴍ"));
        meta.lore(List.of(Text.parse("&7Wielded by a <##FE04B4>Bliss Wave &7bot")));
        i.setItemMeta(meta);
        return i;
    }

    // ------------------------------------------------------------------
    // Particle helpers (draw = spawnParticle, force tag dropped)
    // ------------------------------------------------------------------
    private static void draw(Particle p, Location l, int count, Vector off,
                             double extra) {
        World w = l.getWorld();
        if (w == null) {
            return;
        }
        w.spawnParticle(p, l, count, off.getX(), off.getY(), off.getZ(), extra);
    }

    private static void drawData(Particle p, Location l, int count, Vector off,
                                 double extra, Object data) {
        World w = l.getWorld();
        if (w == null) {
            return;
        }
        w.spawnParticle(p, l, count, off.getX(), off.getY(), off.getZ(), extra, data);
    }

    private static Particle.DustOptions dust(Color c, double size) {
        return new Particle.DustOptions(c, (float) size);
    }

    private static final Vector ZERO = new Vector(0, 0, 0);

    /** {@code bwRing(l, r, c, size, count)}. */
    private static void bwRing(Location l, double r, Color c, double size, int count) {
        for (int i = 1; i <= count; i++) {
            double a = i * 360.0 / count;
            Vector v = SpeedGemFeature.sphericalV(r, a, 0);
            drawData(Particle.DUST, offset(l, v), 1, ZERO, 0, dust(c, size));
        }
    }

    /** {@code bwLine(a, b, c, size, step)}. */
    private static void bwLine(Location a, Location b, Color c, double size,
                               double step) {
        Vector v = b.toVector().subtract(a.toVector());
        double len = v.length();
        if (len <= 0.1) {
            return;
        }
        setLen(v, step);
        Location p = a.clone();
        int n = (int) Math.floor(len / step);
        for (int i = 0; i < n; i++) {
            drawData(Particle.DUST, p, 1, ZERO, 0, dust(c, size));
            p = offset(p, v);
        }
    }

    /** {@code bwFloor(l)} — scan down from +8 for a solid block. */
    private static Location bwFloor(Location l) {
        Location g = l.clone().add(0, 8, 0);
        for (int i = 0; i < 32; i++) {
            if (g.getBlock().getType().isSolid()) {
                World w = g.getWorld();
                return new Location(w, Math.floor(g.getX()),
                        Math.floor(g.getY()) + 1, Math.floor(g.getZ()));
            }
            g = g.clone().subtract(0, 1, 0);
        }
        return l;
    }

    /** {@code bwPopup(b, txt)} — rising text display, 26 ticks. */
    private void bwPopup(Player b, String txt) {
        World w = b.getWorld();
        Location start = b.getLocation().clone().add(0, 2.9, 0);
        TextDisplay td = w.spawn(start, TextDisplay.class);
        td.setPersistent(false);
        td.text(Text.parse(txt));
        td.setBillboard(org.bukkit.entity.Display.Billboard.CENTER);
        td.setShadowed(true);
        td.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
        td.setTeleportDuration(1);
        int[] i = {0};
        Runnable[] step = {null};
        step[0] = () -> {
            if (i[0] >= 26) {
                td.remove();
                return;
            }
            if (b.isDead()) {
                td.remove();
                return;
            }
            double up = 2.9 + (i[0] * 0.03);
            td.teleport(b.getLocation().clone().add(0, up, 0));
            i[0]++;
            later(1, step[0]);
        };
        step[0].run();
    }

    /** {@code bwTell(b, t, g, ability, verb)}. */
    private static void bwTell(Player b, Player t, String g, String ability,
                               String verb) {
        send(t, bwHex(g) + "🔮 " + bwHex(g) + b.getName() + " <##B8FFFB>" + verb
                + " " + bwHex(g) + ability);
    }

    // ------------------------------------------------------------------
    // Command: /blisswave
    // ------------------------------------------------------------------
    private class BlissWaveCommand implements CommandHandler {

        @Override
        public boolean execute(org.bukkit.command.CommandSender sender, String label,
                               String[] args) {
            if (!Bliss.isOpOrAdmin(sender) && !sender.hasPermission("blisswave.admin")) {
                Text.send(sender, PREFIX + "&cYou can't use this.");
                return true;
            }
            if (!(sender instanceof Player player)) {
                Text.send(sender, PREFIX + "&cRun /blisswave in game.");
                return true;
            }
            String sub = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "";
            switch (sub) {
                case "start" -> {
                    if (ttrue("-BW::active")) {
                        send(player, PREFIX + "&cA wave is already running. "
                                + "&7Use &f/blisswave stop &7first.");
                        return true;
                    }
                    int amt = DEFAULT_BOTS;
                    if (args.length > 1) {
                        try {
                            amt = Integer.parseInt(args[1]);
                        } catch (NumberFormatException ex) {
                            amt = DEFAULT_BOTS;
                        }
                    }
                    if (amt < 1) {
                        amt = 1;
                    }
                    if (amt > MAX_BOTS) {
                        amt = MAX_BOTS;
                    }
                    bwStart(player, amt);
                }
                case "stop" -> {
                    if (!ttrue("-BW::active")) {
                        send(player, PREFIX + "&cThere is no wave running.");
                        return true;
                    }
                    bwEnd("stopped");
                    send(player, PREFIX + "&fThe wave has been &cstopped&f.");
                }
                case "skip" -> {
                    if (!"fighting".equals(phase())) {
                        send(player, PREFIX + "&cYou can only skip while bots are fighting.");
                        return true;
                    }
                    send(player, PREFIX + "&fSkipping &dwave " + tget("-BW::wave") + "&f...");
                    bwClearBots();
                }
                case "status" -> {
                    if (!ttrue("-BW::active")) {
                        send(player, PREFIX + "&7No wave is running.");
                        return true;
                    }
                    int botsLeft = botCount();
                    send(player, PREFIX + "&fWave &d" + tget("-BW::wave") + "&7/&d"
                            + MAX_WAVES + " &8• &fPhase &e" + phase() + " &8• &fBots left &c"
                            + botsLeft + "&7/&c" + tget("-BW::total"));
                    for (Object o : tempList("-BW::bots::*")) {
                        if (!(o instanceof Player bot)) {
                            continue;
                        }
                        String g = String.valueOf(
                                tget("-BW::gem::" + bot.getUniqueId()));
                        send(player, "  &8▪ " + bwHex(g) + bot.getName() + " &8» "
                                + bwHex(g) + bwName(g) + " ɢᴇᴍ &8• &c❤ &f"
                                + Math.round(bot.getHealth()));
                    }
                }
                default -> {
                    send(player, "");
                    send(player, "  " + TITLE);
                    send(player, "");
                    send(player, "  &d/blisswave start &7[bots] &8» &fStart waves at your spot");
                    send(player, "  &d/blisswave stop &8» &fEnd the event and remove bots");
                    send(player, "  &d/blisswave skip &8» &fClear the current wave");
                    send(player, "  &d/blisswave status &8» &fSee wave and bot info");
                    send(player, "");
                }
            }
            return true;
        }

        @Override
        public List<String> tabComplete(org.bukkit.command.CommandSender sender,
                                        String label, String[] args) {
            if (args.length <= 1) {
                return List.of("start", "stop", "skip", "status");
            }
            return List.of();
        }
    }

    // ------------------------------------------------------------------
    // bwStart / wave chain
    // ------------------------------------------------------------------
    private void bwStart(Player p, int amt) {
        bwHardReset();
        tset("-BW::active", true);
        tset("-BW::session", now());
        tset("-BW::center", p.getLocation());
        tset("-BW::amount", amt);
        tset("-BW::wave", 0);
        tset("-BW::phase", "intro");
        bar = BossBar.bossBar(Text.mm(TITLE), 1f, BossBar.Color.PURPLE,
                BossBar.Overlay.PROGRESS);
        tset("-BW::bar", bar);
        long sid = session();
        bwTeamSetup();
        for (Player f : bwFighters()) {
            barShow(f);
            titleTo(f, TITLE, "&7The gems are restless...", 2, 2, 0.5);
            soundTo(f, "block.end_portal.spawn", 0.7f, 1.2f);
        }
        // 40 expanding rings, 1 tick apart
        int[] ring = {1};
        Runnable[] ringStep = {null};
        ringStep[0] = () -> {
            if (!sessionOk(sid)) {
                return;
            }
            Location c = (Location) tget("-BW::center");
            double r = 1.5 + (ring[0] * 0.3);
            bwRing(c.clone().add(0, 0.2, 0), r, Color.fromRGB(160, 31, 255), 1.6, 40);
            bwRing(c.clone().add(0, 0.25, 0), r * 0.8, Color.fromRGB(254, 4, 180), 1.2, 30);
            ring[0]++;
            if (ring[0] <= 40) {
                later(1, ringStep[0]);
            } else {
                countdown(1, sid);
            }
        };
        ringStep[0].run();
    }

    /** 3-2-1 countdown, then {@code bwNextWave()}. */
    private void countdown(int i, long sid) {
        if (!sessionOk(sid)) {
            return;
        }
        int n = 4 - i;
        for (Player f : bwFighters()) {
            titleTo(f, "<##FE04B4>&l" + n, "&7Get ready", 0, 1, 0.25);
            soundTo(f, "block.note_block.pling", 1f, (float) (0.8 + ((i - 1) * 0.2)));
        }
        if (i >= 3) {
            later(20, () -> {
                if (sessionOk(sid)) {
                    bwNextWave();
                }
            });
        } else {
            later(20, () -> countdown(i + 1, sid));
        }
    }

    private void bwNextWave() {
        long sid = session();
        int wave = ((Number) tget("-BW::wave")).intValue() + 1;
        tset("-BW::wave", wave);
        tset("-BW::phase", "spawning");
        tset("-BW::empty", 0);
        int amount = ((Number) tget("-BW::amount")).intValue();
        final int n = Math.min(amount + ((wave - 1) * EXTRA_PER_WAVE), MAX_BOTS);
        tset("-BW::total", n);
        barColor(BossBar.Color.PINK);
        barProgress(0);
        barTitle(TITLE + " &8» &fWave &d" + wave + "&7/&d" + MAX_WAVES
                + " &8• &7Summoning bots...");
        for (Player f : bwFighters()) {
            titleTo(f, TITLE, "&fWave <##FE04B4>&l" + wave + " &8• &c" + n
                    + " &fbots incoming", 0.25, 3, 0.75);
            soundTo(f, "event.raid.horn", 0.8f, 1f);
        }
        List<String> gems = GEMS;
        int[] i = {1};
        Runnable[] step = {null};
        step[0] = () -> {
            if (!sessionOk(sid)) {
                return;
            }
            if (i[0] > n) {
                finishSpawn(sid, n);
                return;
            }
            double ang = (i[0] * 360.0 / n) + randInt(-10, 10);
            double rad = randInt(7, 11);
            Vector v = SpeedGemFeature.sphericalV(rad, ang, 0);
            Location center = (Location) tget("-BW::center");
            Location spot = bwFloor(offset(center, v));
            String g = gems.get(ThreadLocalRandom.current().nextInt(gems.size()));
            bwPortal(spot, g, () -> {
                if (!sessionOk(sid)) {
                    return;
                }
                bwSummon(spot, g);
                barProgress((i[0] / (double) n) * 100);
                i[0]++;
                later(4, step[0]);
            });
        };
        step[0].run();
    }

    private void finishSpawn(long sid, int n) {
        if (!sessionOk(sid)) {
            return;
        }
        int total = botCount();
        tset("-BW::total", total);
        if (total == 0) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (Bliss.isOpOrAdmin(p) || p.hasPermission("blisswave.admin")) {
                    send(p, PREFIX + "&cNo bots showed up. Make sure VexBot/Citizens is installed.");
                }
            }
            bwEnd("stopped");
            return;
        }
        barColor(BossBar.Color.PURPLE);
        tset("-BW::phase", "fighting");
        for (Player f : bwFighters()) {
            actionbar(f, "<##FE04B4>&l⚔ &fFIGHT! &7Clear all &c" + total + " &7bots");
            soundTo(f, "entity.ender_dragon.growl", 0.5f, 1.4f);
        }
        bwCheckClear();
    }

    /** {@code bwPortal(l, g, then)} — 14-tick portal animation. */
    private void bwPortal(Location l, String g, Runnable then) {
        Color c = bwRGB(g);
        soundAt(l, "block.respawn_anchor.charge", 1f, 1.3f);
        soundAt(l, "entity.evoker.prepare_summon", 0.6f, 1.6f);
        int[] t = {1};
        Runnable[] step = {null};
        step[0] = () -> {
            int tt = t[0];
            bwRing(l.clone().add(0, 0.1, 0), 1.4 - (tt * 0.06), c, 1.3, 18);
            for (int k = 1; k <= 3; k++) {
                double a = (tt * 40) + ((k - 2) * 120);
                double h = tt * 0.2;
                Vector v = SpeedGemFeature.sphericalV(0.7, a, 0);
                Location base = l.clone().add(0, h, 0);
                drawData(Particle.DUST, offset(base, v), 1, ZERO, 0, dust(c, 1.6));
                draw(Particle.END_ROD, offset(base, v), 1, ZERO, 0);
            }
            t[0]++;
            if (t[0] <= 14) {
                later(1, step[0]);
            } else if (then != null) {
                then.run();
            }
        };
        step[0].run();
    }

    /** {@code bwSummon(spot, g)} — VexBot spawn + kit + tag display. */
    private void bwSummon(Location spot, String g) {
        double x = spot.getX();
        double y = spot.getY();
        double z = spot.getZ();
        List<Player> before = new ArrayList<>(Bukkit.getOnlinePlayers());
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(),
                SPAWN_COMMAND.replace("%{_x}%", String.valueOf(x))
                        .replace("%{_y}%", String.valueOf(y))
                        .replace("%{_z}%", String.valueOf(z)));
        final Player[] botHolder = {null};
        int[] tries = {0};
        Runnable[] scan = {null};
        scan[0] = () -> {
            if (tries[0] < 10) {
                tries[0]++;
                for (Player pl : Bukkit.getOnlinePlayers()) {
                    if (!before.contains(pl) && !bwIsBot(pl)) {
                        botHolder[0] = pl;
                        break;
                    }
                }
                if (botHolder[0] == null) {
                    later(2, scan[0]);
                    return;
                }
            }
            Player bot = botHolder[0];
            if (bot == null) {
                return;
            }
            finishSummon(bot, spot, g);
        };
        scan[0].run();
    }

    private void finishSummon(Player bot, Location spot, String g) {
        bot.teleport(spot);
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(),
                "minecraft:team join " + TEAM_NAME + " " + bot.getName());
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(),
                KIT_COMMAND.replace("%{_bn}%", bot.getName()));
        String u = bot.getUniqueId().toString();
        tset("-BW::bots::" + u, bot);
        tset("-BW::gem::" + u, g);
        World w = spot.getWorld();
        if (w != null) {
            w.strikeLightningEffect(spot);
        }
        Color c = bwRGB(g);
        Location above = spot.clone().add(0, 1, 0);
        drawData(Particle.DUST, above, 40, new Vector(0.5, 0.9, 0.5), 0, dust(c, 1.8));
        draw(Particle.FIREWORK, above, 20, new Vector(0.2, 0.5, 0.2), 0.12);
        soundAt(spot, "block.amethyst_block.resonate", 1.2f, 0.8f);
        TextDisplay td = bot.getWorld().spawn(
                bot.getLocation().clone().add(0, 2.35, 0), TextDisplay.class);
        td.setBillboard(org.bukkit.entity.Display.Billboard.CENTER);
        td.setShadowed(true);
        td.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
        td.setTeleportDuration(2);
        td.text(Text.parse(bwHex(g) + "&l" + bwName(g) + " ɢᴇᴍ"));
        tset("-BW::tag::" + u, td.getUniqueId().toString());
        later(10, () -> {
            if (bot.isDead()) {
                return;
            }
            if (BACKUP_KIT && (bot.getInventory().getChestplate() == null
                    || bot.getInventory().getChestplate().getType() == Material.AIR)) {
                bwKit(bot);
            }
            if (GIVE_GEM_ITEM) {
                bot.getInventory().addItem(bwGemItem(g));
            }
            bot.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 60, 0));
        });
    }

    // ------------------------------------------------------------------
    // Clear / break / victory / end
    // ------------------------------------------------------------------
    private void bwCheckClear() {
        if (!"fighting".equals(phase())) {
            return;
        }
        if (botCount() > 0) {
            return;
        }
        int wave = ((Number) tget("-BW::wave")).intValue();
        if (wave >= MAX_WAVES) {
            bwVictory();
        } else {
            bwBreak();
        }
    }

    private void bwBreak() {
        long sid = session();
        tset("-BW::phase", "break");
        barColor(BossBar.Color.GREEN);
        barProgress(100);
        int wave = ((Number) tget("-BW::wave")).intValue();
        for (Player f : bwFighters()) {
            titleTo(f, "<##0EC912>&lᴡᴀᴠᴇ ᴄʟᴇᴀʀᴇᴅ",
                    "&fWave &d" + wave + " &fis down &8• &7catch your breath",
                    0.25, 3, 0.75);
            soundTo(f, "ui.toast.challenge_complete", 0.8f, 1.2f);
            draw(Particle.TOTEM_OF_UNDYING, f.getLocation().clone().add(0, 1, 0), 30,
                    new Vector(0.4, 0.8, 0.4), 0.3);
            f.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 100, 1));
        }
        int[] i = {1};
        Runnable[] step = {null};
        step[0] = () -> {
            if (!sessionOk(sid)) {
                return;
            }
            int left = BREAK_TIME - i[0] + 1;
            barTitle(TITLE + " &8» &aWave cleared &8• &fNext wave in &e" + left + "s");
            barProgress((left / (double) BREAK_TIME) * 100);
            if (left <= 3) {
                for (Player f : bwFighters()) {
                    soundTo(f, "block.note_block.hat", 1f, 1.5f);
                }
            }
            i[0]++;
            if (i[0] <= BREAK_TIME) {
                later(20, step[0]);
            } else if (sessionOk(sid)) {
                bwNextWave();
            }
        };
        step[0].run();
    }

    private void bwVictory() {
        tset("-BW::phase", "done");
        for (Player f : bwFighters()) {
            titleTo(f, "<##FFD773>&lᴠɪᴄᴛᴏʀʏ",
                    "&fYou survived all &d" + MAX_WAVES + " &fwaves", 0.25, 4, 1);
            soundTo(f, "ui.toast.challenge_complete", 1f, 1f);
            soundTo(f, "entity.player.levelup", 1f, 0.8f);
        }
        Location c = (Location) tget("-BW::center");
        long sid = session();
        int[] i = {1};
        Runnable[] step = {null};
        step[0] = () -> {
            if (!sessionOk(sid)) {
                return;
            }
            double r = i[0] * 0.5;
            bwRing(c.clone().add(0, 0.3, 0), r, Color.fromRGB(255, 215, 115), 1.8, 50);
            draw(Particle.TOTEM_OF_UNDYING, c.clone().add(0, 3, 0), 6,
                    new Vector(2, 2, 2), 0.2);
            i[0]++;
            if (i[0] <= 30) {
                later(1, step[0]);
            } else {
                bwEnd("won");
            }
        };
        step[0].run();
    }

    private void bwEnd(String why) {
        if ("stopped".equals(why)) {
            for (Player f : bwFighters()) {
                titleTo(f, "<##F10103>&lᴡᴀᴠᴇ ᴇɴᴅᴇᴅ",
                        "&7The Bliss Wave was called off", 0.25, 2, 0.5);
            }
        }
        if ("failed".equals(why)) {
            int wave = ((Number) tget("-BW::wave")).intValue();
            for (Player f : bwFighters()) {
                titleTo(f, "<##F10103>&lᴅᴇғᴇᴀᴛᴇᴅ",
                        "&7Wave &d" + wave + " &7was too much", 0.25, 3, 0.75);
                soundTo(f, "entity.wither.death", 0.4f, 1.2f);
            }
        }
        tset("-BW::phase", "ending");
        bwClearBots();
        bwHardReset();
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "minecraft:team remove " + TEAM_NAME);
    }

    private void bwClearBots() {
        for (Object b : tempList("-BW::bots::*")) {
            if (!(b instanceof Player pl)) {
                continue;
            }
            String u = pl.getUniqueId().toString();
            if (!pl.isDead()) {
                pl.setHealth(0);
            }
            Entity tag = resolveEntity(tget("-BW::tag::" + u));
            if (tag != null) {
                tag.remove();
            }
            tdel("-BW::tag::" + u);
            tdel("-BW::bots::" + u);
            tdel("-BW::gem::" + u);
        }
        bwCheckClear();
    }

    /** {@code bwBotGone(b, killer)} — a bot died or quit. */
    private void bwBotGone(Player b, Entity killer) {
        String u = b.getUniqueId().toString();
        if (tget("-BW::bots::" + u) == null) {
            return;
        }
        String g = String.valueOf(tget("-BW::gem::" + u));
        Location l = b.getLocation();
        Entity tag = resolveEntity(tget("-BW::tag::" + u));
        if (tag != null) {
            tag.remove();
        }
        tdel("-BW::tag::" + u);
        tdel("-BW::bots::" + u);
        tdel("-BW::gem::" + u);
        for (String a : new String[]{"fireball", "meteor", "crisp", "beam", "kinetic",
                "ground", "vortex", "drain", "heartlock", "bash", "dash", "blur",
                "thunder", "nullify", "frailer", "chad", "lock", "unlucky", "void",
                "daggers"}) {
            tdel("-BW::cd::" + u + "::" + a);
        }
        tdel("-BW::gcd::" + u);
        tdel("-BW::target::" + u);
        tdel("-BW::swing::" + u);
        Location above = l.clone().add(0, 1, 0);
        drawData(Particle.DUST, above, 50, new Vector(0.4, 0.8, 0.4), 0,
                dust(bwRGB(g), 2));
        draw(Particle.SOUL, above, 25, new Vector(0.3, 0.6, 0.3), 0.05);
        draw(Particle.LARGE_SMOKE, above, 10, new Vector(0.3, 0.6, 0.3), 0.03);
        soundAt(l, "block.amethyst_cluster.break", 1.4f, 0.7f);
        soundAt(l, "block.glass.break", 1f, 0.6f);
        int left = botCount();
        for (Player f : bwFighters()) {
            if (killer instanceof Player kp) {
                actionbar(f, "<##F10103>☠ " + bwHex(g) + b.getName()
                        + " &7was shattered by &f" + kp.getName() + " &8• &c" + left
                        + " &7left");
            } else {
                actionbar(f, "<##F10103>☠ " + bwHex(g) + b.getName()
                        + " &7was shattered &8• &c" + left + " &7left");
            }
        }
        if (!"none".equals(tget("-BWcfg::cleanup-command"))) {
            String cmd = String.valueOf(tget("-BWcfg::cleanup-command"))
                    .replace("%{_bn}%", b.getName());
            later(1, () -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd));
        }
        bwCheckClear();
    }

    // ------------------------------------------------------------------
    // Timers
    // ------------------------------------------------------------------
    private void meleeTick() {
        if (!ttrue("-BW::active")) {
            return;
        }
        for (Object o : tempList("-BW::bots::*")) {
            if (!(o instanceof Player b) || b.isDead()) {
                continue;
            }
            Entity tag = resolveEntity(tget("-BW::tag::" + b.getUniqueId()));
            if (tag != null) {
                tag.teleport(b.getLocation().clone().add(0, 2.35, 0));
            }
            if (SKRIPT_PVP && "fighting".equals(phase())) {
                bwMelee(b);
            }
        }
    }

    private void thinkTick() {
        if (!ttrue("-BW::active") || !"fighting".equals(phase())) {
            return;
        }
        for (Object o : tempList("-BW::bots::*")) {
            if (!(o instanceof Player b)) {
                continue;
            }
            String u = b.getUniqueId().toString();
            String g = String.valueOf(tget("-BW::gem::" + u));
            Object tagObj = resolveEntity(tget("-BW::tag::" + u));
            if (tagObj instanceof TextDisplay td) {
                td.text(Text.parse(bwHex(g) + "&l" + bwName(g) + " ɢᴇᴍ\n&c❤ &f"
                        + Math.round(b.getHealth())));
            }
            if (!b.isDead()) {
                bwThink(b);
            }
        }
        int alive = botCount();
        Object totalObj = tget("-BW::total");
        int total = totalObj instanceof Number n ? n.intValue() : 0;
        if (total > 0) {
            barProgress((alive / (double) total) * 100);
        }
        int wave = (tget("-BW::wave") instanceof Number wn) ? wn.intValue() : 1;
        barTitle(TITLE + " &8» &fWave &d" + wave + "&7/&d" + MAX_WAVES + " &8• &c☠ &f"
                + alive + "&7/&f" + total + " &7bots left");
        Object centerObj = tget("-BW::center");
        if (centerObj instanceof Location center && center.getWorld() != null) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (p.getWorld().equals(center.getWorld())
                        && p.getLocation().distance(center) <= ARENA_RADIUS && !bwIsBot(p)) {
                    barShow(p);
                } else {
                    barHide(p);
                }
            }
            double spin = Math.floorMod(now() / 20, 360);
            for (int i = 1; i <= 3; i++) {
                double a = spin + (i * 120);
                Vector v = SpeedGemFeature.sphericalV(1.2, a, 0);
                draw(Particle.END_ROD, offset(center.clone().add(0, 0.3, 0), v),
                        1, ZERO, 0);
            }
        }
    }

    private void emptyTick() {
        if (!ttrue("-BW::active") || !"fighting".equals(phase())) {
            return;
        }
        int alive = 0;
        for (Player f : bwFighters()) {
            if (bwValid(f)) {
                alive++;
            }
        }
        if (alive == 0) {
            int empty = ((Number) tget("-BW::empty")).intValue() + 1;
            tset("-BW::empty", empty);
            if (empty >= 4) {
                bwEnd("failed");
            }
        } else {
            tset("-BW::empty", 0);
        }
    }

    // ------------------------------------------------------------------
    // Listeners
    // ------------------------------------------------------------------
    private class Handler implements Listener {

        @EventHandler(ignoreCancelled = true)
        public void onDeath(EntityDeathEvent e) {
            if (!(e.getEntity() instanceof Player victim) || !bwIsBot(victim)) {
                return;
            }
            if (CLEAR_BOT_DROPS) {
                e.getDrops().clear();
            }
            bwBotGone(victim, victim.getKiller());
        }

        @EventHandler
        public void onQuit(PlayerQuitEvent e) {
            Player p = e.getPlayer();
            if (bwIsBot(p)) {
                bwBotGone(p, null);
            }
        }

        @EventHandler(ignoreCancelled = true)
        public void onDamage(EntityDamageEvent e) {
            if (!ttrue("-BW::active")) {
                return;
            }
            Entity attacker = null;
            if (e instanceof EntityDamageByEntityEvent ee) {
                attacker = ee.getDamager();
            }
            if (attacker != null && bwIsBot(attacker)) {
                if (bwIsBot(e.getEntity())) {
                    e.setCancelled(true);
                    return;
                }
                if (!(e.getEntity() instanceof Player)) {
                    e.setCancelled(true);
                    return;
                }
            }
            if (e.getEntity() instanceof Player victim && bwIsBot(victim)) {
                String vg = String.valueOf(tget("-BW::gem::" + victim.getUniqueId()));
                if ("puff".equals(vg) && e.getCause() == EntityDamageEvent.DamageCause.FALL) {
                    e.setCancelled(true);
                    draw(Particle.CLOUD, victim.getLocation(), 12,
                            new Vector(0.4, 0.1, 0.4), 0.02);
                    return;
                }
                if ("astra".equals(vg) && attacker instanceof Player ap && chance(12)) {
                    e.setCancelled(true);
                    Location above = victim.getLocation().clone().add(0, 1, 0);
                    draw(Particle.REVERSE_PORTAL, above, 25,
                            new Vector(0.3, 0.6, 0.3), 0.3);
                    drawData(Particle.DUST, above, 10, new Vector(0.4, 0.6, 0.4), 0,
                            dust(Color.fromRGB(160, 31, 255), 1.4));
                    soundAt(victim.getLocation(), "entity.illusioner.mirror_move",
                            1f, 1.4f);
                    actionbar(ap, "<##A01FFF>&o✦ " + victim.getName()
                            + " phased through your hit");
                    return;
                }
            }
            if (attacker instanceof Player ap && bwIsBot(ap)) {
                String ag = String.valueOf(tget("-BW::gem::" + ap.getUniqueId()));
                if ("fire".equals(ag) && chance(15)) {
                    e.getEntity().setFireTicks(60);
                }
                Object unlucky = tget("-BW::unlucky::" + ap.getUniqueId());
                if (unlucky instanceof Long ul && ul > now() && chance(30)) {
                    e.setCancelled(true);
                    Location above = e.getEntity().getLocation().clone().add(0, 1, 0);
                    draw(Particle.HAPPY_VILLAGER, above, 8,
                            new Vector(0.3, 0.5, 0.3), 0);
                    actionbar(ap, "<##0EC912>&l🍀 ᴍɪss &7Unfortunate made your hit slip");
                    return;
                }
                Object lock = tget("-BW::lockuntil::" + ap.getUniqueId());
                if (lock instanceof Long lu && lu > now()) {
                    Object lt = tget("-BW::locktype::" + ap.getUniqueId());
                    if (lt instanceof Material m
                            && ap.getInventory().getItemInMainHand().getType() == m) {
                        e.setCancelled(true);
                        actionbar(ap, "<##0EC912>&l🔒 &7Your item is locked by &aItem Lock");
                    }
                }
            }
        }

        @EventHandler
        public void onRightClick(PlayerInteractEvent e) {
            if (e.getAction() != Action.RIGHT_CLICK_AIR
                    && e.getAction() != Action.RIGHT_CLICK_BLOCK) {
                return;
            }
            if (!(e.getPlayer() instanceof Player p)) {
                return;
            }
            Object lock = tget("-BW::lockuntil::" + p.getUniqueId());
            if (lock instanceof Long lu && lu > now()) {
                Object lt = tget("-BW::locktype::" + p.getUniqueId());
                if (lt instanceof Material m
                        && p.getInventory().getItemInMainHand().getType() == m) {
                    e.setCancelled(true);
                    actionbar(p, "<##0EC912>&l🔒 &7Your item is locked by &aItem Lock");
                }
            }
        }

        @EventHandler(ignoreCancelled = true)
        public void onConsume(PlayerItemConsumeEvent e) {
            Player p = e.getPlayer();
            Object lock = tget("-BW::lockuntil::" + p.getUniqueId());
            if (lock instanceof Long lu && lu > now()) {
                Object lt = tget("-BW::locktype::" + p.getUniqueId());
                if (lt instanceof Material m && e.getItem().getType() == m) {
                    e.setCancelled(true);
                    actionbar(p, "<##0EC912>&l🔒 &7Your item is locked by &aItem Lock");
                }
            }
        }

        @EventHandler(ignoreCancelled = true)
        public void onHeal(EntityRegainHealthEvent e) {
            Object hl = tget("-BW::heartlock::" + e.getEntity().getUniqueId());
            if (hl instanceof Long h && h > now()) {
                e.setCancelled(true);
                Location above = e.getEntity().getLocation().clone().add(0, 1, 0);
                drawData(Particle.DUST, above, 2, new Vector(0.3, 0.4, 0.3), 0,
                        dust(Color.fromRGB(254, 4, 180), 1));
            }
        }

        @EventHandler(ignoreCancelled = true)
        public void onProjectileHit(ProjectileHitEvent e) {
            String id = e.getEntity().getUniqueId().toString();
            Object kindObj = tget("-BW::proj::" + id);
            if (kindObj == null) {
                return;
            }
            String kind = kindObj.toString();
            Object ownerObj = tget("-BW::projowner::" + id);
            Player b = ownerObj instanceof Player pl ? pl : null;
            Location l = e.getEntity().getLocation();
            tdel("-BW::proj::" + id);
            tdel("-BW::projowner::" + id);
            if ("fireball".equals(kind)) {
                bwBoom(b, l, 3.5, 2.5, true);
            } else {
                bwBoom(b, l, 2, 1, false);
            }
        }
    }

    // ------------------------------------------------------------------
    // AI: targeting, passives, think
    // ------------------------------------------------------------------
    private static Player bwTarget(Player b) {
        double best = AGGRO_RANGE + 1;
        Player out = null;
        for (Player p : b.getLocation().getNearbyPlayers(AGGRO_RANGE)) {
            if (bwValid(p)) {
                double dd = b.getLocation().distance(p.getLocation());
                if (dd < best) {
                    best = dd;
                    out = p;
                }
            }
        }
        return out;
    }

    private static void bwPassive(Player b, String g) {
        switch (g) {
            case "speed" -> b.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 60, 1));
            case "life" -> b.addPotionEffect(
                    new PotionEffect(PotionEffectType.REGENERATION, 60, 0));
            case "fire" -> b.addPotionEffect(
                    new PotionEffect(PotionEffectType.FIRE_RESISTANCE, 60, 0));
            case "puff" -> b.addPotionEffect(
                    new PotionEffect(PotionEffectType.JUMP_BOOST, 60, 1));
            default -> { }
        }
    }

    private void bwThink(Player b) {
        String u = b.getUniqueId().toString();
        String g = String.valueOf(tget("-BW::gem::" + u));
        bwPassive(b, g);
        Player t = bwTarget(b);
        if (t == null) {
            tdel("-BW::target::" + u);
            return;
        }
        bwSetTarget(b, t);
        Object gcd = tget("-BW::gcd::" + u);
        if (gcd instanceof Long g2 && g2 > now()) {
            return;
        }
        if (chance(ABILITY_CHANCE)) {
            double d = b.getLocation().distance(t.getLocation());
            switch (g) {
                case "fire" -> bwFire(b, t, d);
                case "flux" -> bwFlux(b, t, d);
                case "life" -> bwLife(b, t, d);
                case "puff" -> bwPuff(b, t, d);
                case "speed" -> bwSpeed(b, t, d);
                case "strength" -> bwStrength(b, t, d);
                case "wealth" -> bwWealth(b, t, d);
                default -> bwAstra(b, t, d);
            }
        }
    }

    // ------------------------------------------------------------------
    // Fire kit
    // ------------------------------------------------------------------
    private void bwFire(Player b, Player t, double d) {
        if (d <= 4.5) {
            if (bwReady(b, "meteor")) {
                bwUse(b, "meteor", 40);
                bwMeteor(b, t);
                return;
            }
            if (bwReady(b, "crisp")) {
                bwUse(b, "crisp", 35);
                bwCrisp(b);
            }
            return;
        }
        if (d >= 5 && d <= 28 && bwReady(b, "fireball")) {
            bwUse(b, "fireball", 14);
            bwFireball(b, t);
        }
    }

    private void bwFireball(Player b, Player t) {
        bwPopup(b, "<##FE8120>&l🧨 ғɪʀᴇʙᴀʟʟ");
        bwTell(b, t, "fire", "Fireball", "is charging a");
        World w = b.getWorld();
        ItemDisplay disp = w.spawn(b.getLocation().clone().add(0, 3, 0),
                ItemDisplay.class);
        disp.setItemStack(new ItemStack(Material.FIRE_CHARGE));
        disp.setTransformation(new org.bukkit.util.Transformation(
                new org.joml.Vector3f(), new org.joml.Quaternionf(),
                new org.joml.Vector3f(1.4f, 1.4f, 1.4f), new org.joml.Quaternionf()));
        disp.setTeleportDuration(1);
        int[] i = {1};
        Runnable[] step = {null};
        step[0] = () -> {
            if (b.isDead()) {
                disp.remove();
                return;
            }
            disp.teleport(b.getLocation().clone().add(0, 3, 0));
            double a = i[0] * 45;
            Vector v = SpeedGemFeature.sphericalV(0.9, a, 0);
            drawData(Particle.DUST, offset(b.getLocation().clone().add(0, 1, 0), v),
                    2, ZERO, 0, dust(Color.fromRGB(254, 129, 32), 1.2));
            draw(Particle.FLAME, b.getLocation().clone().add(0, 3, 0), 1,
                    new Vector(0.3, 0.3, 0.3), 0.02);
            if (i[0] % 4 == 0) {
                soundAt(b.getLocation(), "block.fire.ambient", 1.5f, 1.4f);
            }
            i[0]++;
            if (i[0] <= 16) {
                later(1, step[0]);
            } else {
                disp.remove();
                launchFireball(b, t);
            }
        };
        step[0].run();
    }

    private void launchFireball(Player b, Player t) {
        if (b.isDead() || t.isDead()) {
            return;
        }
        Location from = b.getLocation().clone().add(0, 3, 0);
        Vector v = t.getLocation().clone().add(0, 1, 0).toVector()
                .subtract(from.toVector());
        setLen(v, 1.1);
        Fireball fb = from.getWorld().spawn(from, Fireball.class);
        fb.setShooter(b);
        fb.setYield(0);
        fb.setIsIncendiary(false);
        fb.setDirection(v);
        fb.setVelocity(v);
        String fid = fb.getUniqueId().toString();
        tset("-BW::proj::" + fid, "fireball");
        tset("-BW::projowner::" + fid, b);
        soundAt(from, "entity.blaze.shoot", 2f, 0.7f);
        soundAt(from, "item.firecharge.use", 2f, 0.6f);
        int[] i = {0};
        Runnable[] trail = {null};
        trail[0] = () -> {
            if (!fb.isValid()) {
                return;
            }
            Location fl = fb.getLocation();
            draw(Particle.FLAME, fl, 3, new Vector(0.2, 0.2, 0.2), 0.01);
            draw(Particle.LARGE_SMOKE, fl, 2, new Vector(0.15, 0.15, 0.15), 0);
            i[0]++;
            if (i[0] < 80) {
                later(1, trail[0]);
            } else if (fb.isValid()) {
                tdel("-BW::proj::" + fid);
                tdel("-BW::projowner::" + fid);
                fb.remove();
            }
        };
        trail[0].run();
    }

    /** {@code bwBoom(b, l, r, hearts, big)} — projectile impact. */
    private void bwBoom(Player b, Location l, double r, double hearts, boolean big) {
        draw(Particle.EXPLOSION, l, 1, ZERO, 0);
        draw(Particle.FLAME, l, 35, new Vector(0.8, 0.8, 0.8), 0.08);
        draw(Particle.LARGE_SMOKE, l, 15, new Vector(0.8, 0.6, 0.8), 0.04);
        drawData(Particle.DUST, l, 20, new Vector(1, 0.7, 1), 0,
                dust(Color.fromRGB(254, 129, 32), 2));
        if (big) {
            soundAt(l, "entity.generic.explode", 2f, 0.8f);
            bwRing(l.clone().add(0, 0.2, 0), r, Color.fromRGB(254, 129, 32), 1.8, 36);
        } else {
            soundAt(l, "entity.generic.explode", 1f, 1.5f);
        }
        for (Player p : l.getWorld().getNearbyPlayers(l, r)) {
            if (b != null && bwValid(p)) {
                bwHit(b, p, hearts);
                p.setFireTicks(60);
                Vector v = p.getLocation().toVector().subtract(l.toVector());
                if (v.length() > 0.1) {
                    setLen(v, 0.9);
                    v.setY(0.45);
                    p.setVelocity(v);
                }
            }
        }
    }

    private void bwMeteor(Player b, Player t) {
        bwPopup(b, "<##FE8120>&l☄ ᴍᴇᴛᴇᴏʀ sʜᴏᴡᴇʀ");
        send(t, "<##FE8120>🔮 " + b.getName()
                + " <##B8FFFB>is raining a <##FE8120>Meteor Shower <##B8FFFB>on you!");
        soundAt(t.getLocation(), "entity.blaze.ambient", 2f, 0.5f);
        long[] i = {0};
        Runnable[] step = {null};
        step[0] = () -> {
            if (t.isDead() || !bwValid(t)) {
                return;
            }
            Location l = t.getLocation().clone()
                    .add(randDouble(-1.5, 1.5), 0, randDouble(-1.5, 1.5));
            bwRing(l.clone().add(0, 0.15, 0), 1.2, Color.fromRGB(195, 75, 58), 1.2, 16);
            Location sky = l.clone().add(0, 12, 0);
            Fireball fb = sky.getWorld().spawn(sky, Fireball.class);
            fb.setShooter(b);
            fb.setYield(0);
            fb.setIsIncendiary(false);
            fb.setDirection(new Vector(0, -0.8, 0));
            fb.setVelocity(new Vector(0, -1.2, 0));
            String fid = fb.getUniqueId().toString();
            tset("-BW::proj::" + fid, "meteor");
            tset("-BW::projowner::" + fid, b);
            i[0]++;
            if (i[0] < 12) {
                later(7, step[0]);
            }
        };
        step[0].run();
    }

    private void bwCrisp(Player b) {
        bwPopup(b, "<##FE8120>&l🥾 ᴄʀɪsᴘ");
        Location l = b.getLocation().clone().add(0, 0.2, 0);
        soundAt(l, "item.firecharge.use", 2f, 0.6f);
        soundAt(l, "block.fire.ambient", 2f, 0.7f);
        int[] i = {1};
        Runnable[] step = {null};
        step[0] = () -> {
            if (!ttrue("-BW::active")) {
                return;
            }
            double r = Math.min(5, i[0] * 0.75);
            int n = (int) Math.floor(2 * Math.PI * r / 0.6);
            for (int k = 1; k <= n; k++) {
                double a = ((k - 2) * 360.0) / n;
                Vector v = SpeedGemFeature.sphericalV(r, a, 0);
                Location p = offset(l, v);
                drawData(Particle.DUST, p, 1, new Vector(0.3, 0.2, 0.3), 0,
                        dust(Color.fromRGB(30, 30, 35), 2.4));
                if (chance(35)) {
                    draw(Particle.FLAME, p.clone().add(0, 0.5, 0), 1,
                            new Vector(0.1, 0.05, 0.1), 0.01);
                }
                if (chance(15)) {
                    draw(Particle.LARGE_SMOKE, p, 1, ZERO, 0);
                }
            }
            if (i[0] % 5 == 0) {
                for (Player p : l.getWorld().getNearbyPlayers(l, 5)) {
                    if (b != null && bwValid(p)) {
                        p.setFireTicks(40);
                        bwHit(b, p, 0.5);
                        draw(Particle.FLAME, p.getLocation().clone().add(0, 1, 0), 4,
                                new Vector(0.2, 0.4, 0.2), 0.02);
                    }
                }
            }
            i[0]++;
            if (i[0] <= 30) {
                later(4, step[0]);
            }
        };
        step[0].run();
    }

    // ------------------------------------------------------------------
    // Flux kit
    // ------------------------------------------------------------------
    private void bwFlux(Player b, Player t, double d) {
        if (d <= 5 && bwReady(b, "kinetic")) {
            bwUse(b, "kinetic", 25);
            bwKinetic(b);
            return;
        }
        if (d <= 8 && bwReady(b, "ground")) {
            bwUse(b, "ground", 30);
            bwGrounded(b, t);
            return;
        }
        if (d <= 22 && bwReady(b, "beam")) {
            bwUse(b, "beam", 18);
            bwBeam(b, t);
        }
    }

    private void bwBeam(Player b, Player t) {
        bwPopup(b, "<##5ED7FF>&l⚡ ғʟᴜx ʙᴇᴀᴍ");
        bwTell(b, t, "flux", "Flux Beam", "is charging a");
        tset("-BW::gcd::" + b.getUniqueId(), now() + 3500);
        int[] i = {1};
        Runnable[] step = {null};
        step[0] = () -> {
            if (b.isDead()) {
                return;
            }
            Location c = b.getLocation().clone().add(0, 1.3, 0);
            for (int k = 1; k <= 3; k++) {
                Vector v = SpeedGemFeature.sphericalV(1.8, randInt(0, 360),
                        randInt(-60, 60));
                Location p = offset(c, v);
                bwLine(p, c, Color.fromRGB(94, 215, 255), 0.8, 0.45);
            }
            draw(Particle.ELECTRIC_SPARK, c, 2, new Vector(0.2, 0.2, 0.2), 0);
            if (i[0] % 6 == 0) {
                soundAt(b.getLocation(), "block.beacon.power_select", 1.2f,
                        (float) (0.8 + (i[0] * 0.04)));
            }
            i[0]++;
            if (i[0] <= 24) {
                later(1, step[0]);
            } else {
                fireBeam(b, t);
            }
        };
        step[0].run();
    }

    private void fireBeam(Player b, Player t) {
        if (b.isDead() || t.isDead()) {
            return;
        }
        Location from = b.getLocation().clone().add(0, 1.4, 0);
        Location to = t.getLocation().clone().add(0, 1, 0);
        soundAt(from, "entity.warden.sonic_boom", 1.2f, 1.6f);
        soundAt(to, "block.beacon.deactivate", 1.5f, 1.8f);
        bwHit(b, t, 3);
        t.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 40, 1));
        int[] i = {0};
        Runnable[] step = {null};
        step[0] = () -> {
            bwLine(from, to, Color.fromRGB(94, 215, 255), 1.6, 0.3);
            bwLine(from, to, Color.fromRGB(255, 255, 255), 0.6, 0.6);
            draw(Particle.ELECTRIC_SPARK, to, 6, new Vector(0.3, 0.4, 0.3), 0.1);
            draw(Particle.END_ROD, to, 2, new Vector(0.2, 0.3, 0.2), 0.05);
            i[0]++;
            if (i[0] < 6) {
                later(1, step[0]);
            }
        };
        step[0].run();
    }

    private void bwKinetic(Player b) {
        bwPopup(b, "<##5ED7FF>&l💥 ᴋɪɴᴇᴛɪᴄ ʙᴜʀsᴛ");
        Location l = b.getLocation().clone().add(0, 0.2, 0);
        soundAt(l, "entity.generic.explode", 1.5f, 1.6f);
        soundAt(l, "entity.breeze.wind_burst", 1.5f, 0.8f);
        for (Player p : l.getWorld().getNearbyPlayers(l, 6)) {
            if (b != null && bwValid(p)) {
                bwHit(b, p, 1.5);
                Vector v = p.getLocation().toVector().subtract(l.toVector());
                if (v.length() > 0.1) {
                    setLen(v, 1.5);
                    v.setY(0.6);
                    p.setVelocity(v);
                }
                send(p, "<##5ED7FF>🔮 " + b.getName()
                        + " <##B8FFFB>blasted you with <##5ED7FF>Kinetic Burst");
            }
        }
        int[] i = {1};
        Runnable[] step = {null};
        step[0] = () -> {
            double r = i[0] * 0.6;
            bwRing(l, r, Color.fromRGB(94, 215, 255), 1.5, 40);
            bwRing(l.clone().add(0, 0.4, 0), r * 0.9, Color.fromRGB(255, 255, 255),
                    0.8, 24);
            i[0]++;
            if (i[0] <= 10) {
                later(1, step[0]);
            }
        };
        step[0].run();
    }

    private void bwGrounded(Player b, Player t) {
        bwPopup(b, "<##5ED7FF>&l⛓ ɢʀᴏᴜɴᴅ");
        send(t, "<##5ED7FF>🔮 <##B8FFFB>You have been <##5ED7FF>Grounded "
                + "<##B8FFFB>by <##5ED7FF>" + b.getName());
        t.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 60, 4));
        t.setVelocity(new Vector(0, -1.5, 0));
        soundAt(t.getLocation(), "block.chain.place", 1.5f, 0.6f);
        soundAt(t.getLocation(), "block.beacon.activate", 1f, 1.8f);
        int[] i = {1};
        Runnable[] step = {null};
        step[0] = () -> {
            if (t.isDead()) {
                return;
            }
            Location l = t.getLocation();
            double spin = i[0] * 12;
            bwRing(l.clone().add(0, 0.1, 0), 0.9, Color.fromRGB(94, 215, 255), 1, 14);
            bwRing(l.clone().add(0, 2.1, 0), 0.9, Color.fromRGB(94, 215, 255), 1, 14);
            for (int k = 1; k <= 4; k++) {
                double a = spin + ((k - 2) * 90);
                Vector v = SpeedGemFeature.sphericalV(0.9, a, 0);
                bwLine(offset(l.clone().add(0, 0.1, 0), v),
                        offset(l.clone().add(0, 2.1, 0), v),
                        Color.fromRGB(94, 215, 255), 0.7, 0.35);
            }
            i[0]++;
            if (i[0] <= 30) {
                later(2, step[0]);
            }
        };
        step[0].run();
    }

    // ------------------------------------------------------------------
    // Life kit
    // ------------------------------------------------------------------
    private void bwLife(Player b, Player t, double d) {
        if (b.getHealth() < 12.0 && bwReady(b, "vortex")) { // Skript < 6 hearts = < 12 HP
            bwUse(b, "vortex", 45);
            bwVortex(b);
            return;
        }
        if (d <= 6) {
            if (bwReady(b, "drain")) {
                bwUse(b, "drain", 25);
                bwDrain(b, t);
                return;
            }
            if (bwReady(b, "heartlock")) {
                bwUse(b, "heartlock", 50);
                bwHeartLock(b, t);
            }
        }
    }

    private void bwDrain(Player b, Player t) {
        bwPopup(b, "<##FE04B4>&l💘 ʜᴇᴀʀᴛ ᴅʀᴀɪɴᴇʀ");
        send(t, "<##FE04B4>🔮 " + b.getName()
                + " <##B8FFFB>is draining your hearts with <##FE04B4>Heart Drainer");
        bwHit(b, t, 2);
        soundAt(t.getLocation(), "entity.zombie_villager.cure", 0.7f, 1.8f);
        int[] i = {1};
        Runnable[] step = {null};
        step[0] = () -> {
            if (b.isDead()) {
                return;
            }
            Location a = t.getLocation().clone().add(0, 1, 0);
            Location z = b.getLocation().clone().add(0, 1, 0);
            Vector v = z.toVector().subtract(a.toVector());
            double len = v.length();
            if (len > 0.1) {
                setLen(v, len * (i[0] / 10.0));
                Location p = offset(a, v);
                draw(Particle.HEART, p, 2, new Vector(0.15, 0.15, 0.15), 0);
                drawData(Particle.DUST, p, 4, new Vector(0.2, 0.2, 0.2), 0,
                        dust(Color.fromRGB(254, 4, 180), 1.3));
            }
            i[0]++;
            if (i[0] <= 10) {
                later(1, step[0]);
            } else if (!b.isDead()) {
                var maxAttr = b.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
                double max = maxAttr != null ? maxAttr.getValue() : 20.0;
                b.setHealth(Math.min(max, b.getHealth() + 6));
                draw(Particle.HEART, b.getLocation().clone().add(0, 2, 0), 8,
                        new Vector(0.4, 0.3, 0.4), 0);
                soundAt(b.getLocation(), "entity.player.levelup", 0.6f, 1.8f);
            }
        };
        step[0].run();
    }

    private void bwVortex(Player b) {
        bwPopup(b, "<##FE04B4>&l💖 ᴠɪᴛᴀʟɪᴛʏ ᴠᴏʀᴛᴇx");
        soundAt(b.getLocation(), "block.beacon.activate", 1f, 1.5f);
        b.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 100, 2));
        for (Player p : b.getLocation().getNearbyPlayers(6)) {
            if (bwIsBot(p)) {
                p.addPotionEffect(
                        new PotionEffect(PotionEffectType.REGENERATION, 100, 1));
            }
        }
        int[] i = {1};
        Runnable[] step = {null};
        step[0] = () -> {
            if (b.isDead()) {
                return;
            }
            Location l = b.getLocation();
            double h = Math.floorMod(i[0], 20) * 0.11;
            for (int k = 1; k <= 2; k++) {
                // Skript: (loop-value-1 * 24) + (loop-value-2 * 180), inner loop
                double a = ((k - 1) * 24) + ((k - 2) * 180);
                Vector v = SpeedGemFeature.sphericalV(1.1, a, 0);
                drawData(Particle.DUST, offset(l.clone().add(0, h, 0), v), 2,
                        ZERO, 0, dust(Color.fromRGB(254, 4, 180), 1.4));
            }
            if (i[0] % 5 == 0) {
                draw(Particle.HEART, l.clone().add(0, 2.2, 0), 1,
                        new Vector(0.5, 0.2, 0.5), 0);
                draw(Particle.HAPPY_VILLAGER, l.clone().add(0, 1, 0), 3,
                        new Vector(0.6, 0.6, 0.6), 0);
            }
            i[0]++;
            if (i[0] <= 40) {
                later(1, step[0]);
            }
        };
        step[0].run();
    }

    private void bwHeartLock(Player b, Player t) {
        bwPopup(b, "<##FE04B4>&l🔒 ʜᴇᴀʀᴛ ʟᴏᴄᴋ");
        send(t, "<##FE04B4>🔮 <##B8FFFB>Your hearts have been locked by <##FE04B4>"
                + b.getName() + " <##B8FFFB>for <##FE04B4>8 seconds");
        tset("-BW::heartlock::" + t.getUniqueId(), now() + 8000);
        soundAt(t.getLocation(), "block.chain.place", 1.5f, 0.8f);
        soundAt(t.getLocation(), "block.respawn_anchor.deplete", 1f, 1.4f);
        int[] i = {1};
        Runnable[] step = {null};
        step[0] = () -> {
            if (t.isDead()) {
                return;
            }
            double a = i[0] * 22.5;
            Vector v = SpeedGemFeature.sphericalV(0.8, a, 0);
            Location base = t.getLocation().clone().add(0, 1.1, 0);
            drawData(Particle.DUST, offset(base, v), 3, ZERO, 0,
                    dust(Color.fromRGB(254, 4, 180), 1.2));
            drawData(Particle.DUST, offset(base, v), 1,
                    new Vector(0.05, 0.05, 0.05), 0, dust(Color.fromRGB(60, 60, 60), 1));
            i[0]++;
            if (i[0] <= 16) {
                later(2, step[0]);
            }
        };
        step[0].run();
    }

    // ------------------------------------------------------------------
    // Puff kit
    // ------------------------------------------------------------------
    private void bwPuff(Player b, Player t, double d) {
        if (d <= 4 && bwReady(b, "bash")) {
            bwUse(b, "bash", 30);
            bwBash(b, t);
            return;
        }
        if (d >= 6 && d <= 18 && bwReady(b, "dash")) {
            bwUse(b, "dash", 10);
            bwDash(b, t);
        }
    }

    private void bwDash(Player b, Player t) {
        bwPopup(b, "<##EFEFEF>&l⏫ ᴅᴀsʜ");
        Vector v = t.getLocation().toVector().subtract(b.getLocation().toVector());
        v.setY(0);
        if (v.length() < 0.1) {
            return;
        }
        setLen(v, 1.7);
        v.setY(0.38);
        b.setVelocity(v);
        soundAt(b.getLocation(), "entity.breeze.wind_burst", 1.2f, 1.2f);
        soundAt(b.getLocation(), "entity.ender_dragon.flap", 1f, 1.6f);
        int[] i = {0};
        Runnable[] step = {null};
        step[0] = () -> {
            if (b.isDead()) {
                return;
            }
            draw(Particle.CLOUD, b.getLocation().clone().add(0, 0.8, 0), 4,
                    new Vector(0.3, 0.3, 0.3), 0.01);
            drawData(Particle.DUST, b.getLocation().clone().add(0, 1, 0), 3,
                    new Vector(0.3, 0.4, 0.3), 0, dust(Color.fromRGB(239, 239, 239), 1.4));
            i[0]++;
            if (i[0] < 10) {
                later(1, step[0]);
            }
        };
        step[0].run();
    }

    private void bwBash(Player b, Player t) {
        bwPopup(b, "<##EFEFEF>&l\u2601 \u0299\u0297\u1d07\u0299y \u0299\u0283\u1d07\u0283\u1d07");
        send(t, "<##EFEFEF>\ud83d\udd2e " + b.getName()
                + " <##B8FFFB>hit you with <##EFEFEF>Breezy Bash");
        t.setVelocity(new Vector(0, 1.6, 0));
        soundAt(t.getLocation(), "entity.breeze.shoot", 1.5f, 0.8f);
        draw(Particle.CLOUD, t.getLocation(), 25, new Vector(0.5, 0.2, 0.5), 0.08);
        final Runnable[] land = {null};
        land[0] = () -> {
            if (t.isDead()) {
                return;
            }
            Location l = t.getLocation().clone().add(0, 0.15, 0);
            bwHit(b, t, 1.5);
            soundAt(l, "entity.generic.explode", 1f, 1.8f);
            final int[] k = {1};
            Runnable[] ring = {null};
            ring[0] = () -> {
                bwRing(l, k[0] * 0.6, Color.fromRGB(239, 239, 239), 1.6, 30);
                draw(Particle.CLOUD, l, 8,
                        new Vector(k[0] * 0.4, 0.05, k[0] * 0.4), 0);
                k[0]++;
                if (k[0] <= 6) {
                    later(1, ring[0]);
                }
            };
            ring[0].run();
        };
        final Runnable[] second = {null};
        second[0] = () -> {
            if (t.isDead()) {
                return;
            }
            t.setVelocity(new Vector(0, -2.6, 0));
            soundAt(t.getLocation(), "entity.ender_dragon.flap", 1.5f, 0.6f);
            final int[] j = {0};
            Runnable[] fall = {null};
            fall[0] = () -> {
                if (t.isDead()) {
                    return;
                }
                if (Bliss.isOnGround(t)) {
                    land[0].run();
                    return;
                }
                drawData(Particle.DUST, t.getLocation().clone().add(0, 1, 0), 3,
                        new Vector(0.2, 0.3, 0.2), 0,
                        dust(Color.fromRGB(239, 239, 239), 1.6));
                j[0]++;
                if (j[0] < 20) {
                    later(1, fall[0]);
                } else {
                    land[0].run();
                }
            };
            fall[0].run();
        };
        final int[] i = {0};
        Runnable[] up = {null};
        up[0] = () -> {
            if (t.isDead()) {
                return;
            }
            draw(Particle.CLOUD, t.getLocation(), 3, new Vector(0.2, 0.2, 0.2), 0);
            i[0]++;
            if (i[0] < 14) {
                later(1, up[0]);
            } else {
                second[0].run();
            }
        };
        up[0].run();
    }

    // ------------------------------------------------------------------
    // Speed kit
    // ------------------------------------------------------------------
    private void bwSpeed(Player b, Player t, double d) {
        if (d <= 4 && bwReady(b, "blur")) {
            bwUse(b, "blur", 28);
            bwBlur(b, t);
            return;
        }
        if (d >= 5 && d <= 20 && bwReady(b, "thunder")) {
            bwUse(b, "thunder", 20);
            bwThunder(b, t);
        }
    }

    private void bwThunder(Player b, Player t) {
        Vector dir = t.getLocation().getDirection();
        dir.setY(0);
        if (dir.length() < 0.1) {
            return;
        }
        setLen(dir, 1.8);
        Location dest = t.getLocation().subtract(dir);
        if (dest.getBlock().getType().isSolid()) {
            return;
        }
        if (dest.clone().add(0, 1, 0).getBlock().getType().isSolid()) {
            return;
        }
        Location from = b.getLocation();
        bwPopup(b, "<##FEFD17>&l⚡ ᴛʜᴜɴᴅᴇʀ sᴛᴇᴘ");
        from.getWorld().strikeLightningEffect(from);
        b.teleport(dest);
        soundAt(dest, "entity.lightning_bolt.thunder", 0.6f, 1.6f);
        soundAt(dest, "entity.enderman.teleport", 1f, 1.4f);
        bwLine(from.clone().add(0, 1, 0), dest.clone().add(0, 1, 0),
                Color.fromRGB(254, 253, 23), 1.5, 0.3);
        draw(Particle.ELECTRIC_SPARK, dest.clone().add(0, 1, 0), 20,
                new Vector(0.4, 0.6, 0.4), 0.1);
        send(t, "<##FEFD17>🔮 " + b.getName()
                + " <##B8FFFB>used <##FEFD17>Thunder Step <##B8FFFB>behind you!");
        bwHit(b, t, 1);
    }

    private void bwBlur(Player b, Player t) {
        bwPopup(b, "<##FEFD17>&l💨 ʙʟᴜʀ");
        send(t, "<##FEFD17>🔮 <##B8FFFB>You have been affected by <##FEFD17>Blur "
                + "<##B8FFFB>by <##FEFD17>" + b.getName());
        int[] i = {1};
        Runnable[] step = {null};
        step[0] = () -> {
            if (t.isDead() || b.isDead()) {
                return;
            }
            double a = (i[0] * 90) + randInt(-20, 20);
            Vector v = SpeedGemFeature.sphericalV(1.3, a, 0);
            Location base = t.getLocation().clone().add(0, 1, 0);
            Location p = offset(base, v);
            bwLine(p, base, Color.fromRGB(254, 253, 23), 1.2, 0.25);
            draw(Particle.SWEEP_ATTACK, base, 1, ZERO, 0);
            draw(Particle.CRIT, base, 6, new Vector(0.3, 0.4, 0.3), 0.2);
            soundAt(t.getLocation(), "entity.player.attack.sweep", 1f,
                    (float) (1.2 + (i[0] * 0.15)));
            bwHit(b, t, 0.75);
            i[0]++;
            if (i[0] <= 4) {
                later(4, step[0]);
            }
        };
        step[0].run();
    }

    // ------------------------------------------------------------------
    // Strength kit
    // ------------------------------------------------------------------
    private void bwStrength(Player b, Player t, double d) {
        if (d <= 5) {
            if (bwReady(b, "nullify")) {
                boolean buffed = false;
                for (Player p : b.getLocation().getNearbyPlayers(5)) {
                    if (bwValid(p) && (p.hasPotionEffect(PotionEffectType.STRENGTH)
                            || p.hasPotionEffect(PotionEffectType.SPEED)
                            || p.hasPotionEffect(PotionEffectType.REGENERATION)
                            || p.hasPotionEffect(PotionEffectType.RESISTANCE)
                            || p.hasPotionEffect(PotionEffectType.ABSORPTION))) {
                        buffed = true;
                        break;
                    }
                }
                if (buffed) {
                    bwUse(b, "nullify", 45);
                    bwNullify(b);
                    return;
                }
            }
            if (bwReady(b, "frailer")) {
                bwUse(b, "frailer", 30);
                bwFrailer(b, t);
                return;
            }
        }
        if (d <= 8 && bwReady(b, "chad")) {
            bwUse(b, "chad", 40);
            bwChad(b);
        }
    }

    private static void bwStrip(Player t) {
        t.removePotionEffect(PotionEffectType.STRENGTH);
        t.removePotionEffect(PotionEffectType.SPEED);
        t.removePotionEffect(PotionEffectType.REGENERATION);
        t.removePotionEffect(PotionEffectType.RESISTANCE);
        t.removePotionEffect(PotionEffectType.ABSORPTION);
        t.removePotionEffect(PotionEffectType.FIRE_RESISTANCE);
        t.removePotionEffect(PotionEffectType.HASTE);
        t.removePotionEffect(PotionEffectType.JUMP_BOOST);
    }

    private void bwFrailer(Player b, Player t) {
        bwPopup(b, "<##F10103>&l🤺 ғʀᴀɪʟᴇʀ");
        send(t, "<##F10303>🔮 <##B8FFFB>You have been affected with &f🤺<##F10303>Frailer "
                + "<##B8FFFB>by <##F10303>" + b.getName());
        bwStrip(t);
        t.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, 160, 0));
        soundAt(t.getLocation(), "block.anvil.land", 0.8f, 0.6f);
        soundAt(t.getLocation(), "entity.elder_guardian.curse", 0.4f, 1.6f);
        Location c = t.getLocation().clone().add(0, 1.1, 0);
        int[] i = {1};
        Runnable[] step = {null};
        step[0] = () -> {
            bwLine(offset(c, new Vector(-0.6, 0.6, 0)),
                    offset(c, new Vector(0.6, -0.6, 0)),
                    Color.fromRGB(241, 1, 3), 1.3, 0.15);
            bwLine(offset(c, new Vector(0.6, 0.6, 0)),
                    offset(c, new Vector(-0.6, -0.6, 0)),
                    Color.fromRGB(241, 1, 3), 1.3, 0.15);
            i[0]++;
            if (i[0] <= 8) {
                later(2, step[0]);
            }
        };
        step[0].run();
    }

    private void bwNullify(Player b) {
        bwPopup(b, "<##F10103>&l🤺 ɴᴜʟʟɪғʏ");
        Location l = b.getLocation().clone().add(0, 0.2, 0);
        soundAt(l, "block.beacon.deactivate", 1.5f, 0.6f);
        soundAt(l, "entity.wither.shoot", 0.6f, 0.5f);
        for (Player p : l.getWorld().getNearbyPlayers(l, 5)) {
            if (bwValid(p)) {
                bwStrip(p);
                send(p, "<##F10303>🔮 " + b.getName()
                        + " <##B8FFFB>stripped your effects with <##F10303>Nullify");
                drawData(Particle.DUST, p.getLocation().clone().add(0, 1, 0), 15,
                        new Vector(0.3, 0.6, 0.3), 0,
                        dust(Color.fromRGB(241, 1, 3), 1.2));
            }
        }
        int[] i = {1};
        Runnable[] step = {null};
        step[0] = () -> {
            bwRing(l, i[0] * 0.5, Color.fromRGB(241, 1, 3), 1.6, 40);
            bwRing(l.clone().add(0, 0.3, 0), i[0] * 0.45,
                    Color.fromRGB(40, 0, 0), 1.2, 30);
            i[0]++;
            if (i[0] <= 10) {
                later(1, step[0]);
            }
        };
        step[0].run();
    }

    private void bwChad(Player b) {
        bwPopup(b, "<##F10103>&l⚔ ᴄʜᴀᴅ sᴛʀᴇɴɢᴛʜ");
        b.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, 160, 1));
        soundAt(b.getLocation(), "entity.ravager.roar", 1f, 1.3f);
        int[] i = {1};
        Runnable[] step = {null};
        step[0] = () -> {
            if (b.isDead()) {
                return;
            }
            if (i[0] % 10 == 1) {
                for (int k = 1; k <= 6; k++) {
                    bwRing(b.getLocation().clone().add(0, 0.15, 0),
                            (k - 2) * 0.35, Color.fromRGB(241, 1, 3), 1.4, 28);
                }
            }
            drawData(Particle.DUST, b.getLocation().clone().add(0, 1, 0), 2,
                    new Vector(0.35, 0.6, 0.35), 0,
                    dust(Color.fromRGB(241, 1, 3), 1.2));
            if (i[0] % 4 == 0) {
                draw(Particle.CRIT, b.getLocation().clone().add(0, 1.2, 0), 2,
                        new Vector(0.3, 0.4, 0.4), 0.1);
            }
            i[0]++;
            if (i[0] <= 40) {
                later(2, step[0]);
            }
        };
        step[0].run();
    }

    // ------------------------------------------------------------------
    // Wealth kit
    // ------------------------------------------------------------------
    private void bwWealth(Player b, Player t, double d) {
        if (d <= 6) {
            if (bwReady(b, "lock")) {
                ItemStack tool = t.getInventory().getItemInMainHand();
                if (tool != null && tool.getType() != Material.AIR) {
                    bwUse(b, "lock", 40);
                    bwItemLock(b, t);
                    return;
                }
            }
            if (bwReady(b, "unlucky")) {
                bwUse(b, "unlucky", 35);
                bwUnlucky(b, t);
            }
        }
    }

    private void bwUnlucky(Player b, Player t) {
        bwPopup(b, "<##0EC912>&l🍀 ᴜɴғᴏʀᴛᴜɴᴀᴛᴇ");
        send(t, "<##0EC912>🔮 <##B8FFFB>You have been affected with &f🍀<##0EC912>Unfortunate "
                + "<##B8FFFB>by &e" + b.getName());
        tset("-BW::unlucky::" + t.getUniqueId(), now() + 10000);
        soundAt(t.getLocation(), "entity.villager.no", 1f, 0.8f);
        soundAt(t.getLocation(), "block.amethyst_block.chime", 1f, 0.5f);
        bwLine(b.getLocation().clone().add(0, 1.2, 0),
                t.getLocation().clone().add(0, 1.2, 0),
                Color.fromRGB(14, 201, 18), 1.2, 0.3);
        int[] i = {1};
        Runnable[] step = {null};
        step[0] = () -> {
            if (t.isDead()) {
                return;
            }
            double a = i[0] * 36;
            Vector v = SpeedGemFeature.sphericalV(0.7, a, 0);
            drawData(Particle.DUST, offset(t.getLocation().clone().add(0, 2.2, 0), v),
                    2, ZERO, 0, dust(Color.fromRGB(14, 201, 18), 1.1));
            draw(Particle.HAPPY_VILLAGER, t.getLocation().clone().add(0, 1, 0), 1,
                    new Vector(0.4, 0.5, 0.4), 0);
            i[0]++;
            if (i[0] <= 20) {
                later(2, step[0]);
            }
        };
        step[0].run();
    }

    private void bwItemLock(Player b, Player t) {
        Material type = t.getInventory().getItemInMainHand().getType();
        bwPopup(b, "<##0EC912>&l🔒 ɪᴛᴇᴍ ʟᴏᴄᴋ");
        send(t, "<##0EC912>🔮 " + b.getName() + " <##B8FFFB>locked your <##0EC912>"
                + type.name() + " <##B8FFFB>with <##0EC912>Item Lock <##B8FFFB>for "
                + "<##0EC912>8 seconds");
        tset("-BW::locktype::" + t.getUniqueId(), type);
        tset("-BW::lockuntil::" + t.getUniqueId(), now() + 8000);
        soundAt(t.getLocation(), "block.chain.place", 1.5f, 1.2f);
        soundAt(t.getLocation(), "block.iron_door.close", 1f, 1.4f);
        int[] i = {1};
        Runnable[] step = {null};
        step[0] = () -> {
            if (t.isDead()) {
                return;
            }
            bwRing(t.getLocation().clone().add(0, 1, 0), 0.6,
                    Color.fromRGB(14, 201, 18), 1, 12);
            draw(Particle.WAX_OFF, t.getLocation().clone().add(0, 1, 0), 2,
                    new Vector(0.3, 0.3, 0.3), 0);
            i[0]++;
            if (i[0] <= 8) {
                later(2, step[0]);
            }
        };
        step[0].run();
    }

    // ------------------------------------------------------------------
    // Astra kit
    // ------------------------------------------------------------------
    private void bwAstra(Player b, Player t, double d) {
        if (d <= 6 && bwReady(b, "void")) {
            bwUse(b, "void", 40);
            bwVoid(b);
            return;
        }
        if (d <= 16 && bwReady(b, "daggers")) {
            bwUse(b, "daggers", 20);
            bwDaggers(b, t);
        }
    }

    private void bwDaggers(Player b, Player t) {
        bwPopup(b, "<##A01FFF>&l🗡 ᴘʜᴀɴᴛᴏᴍ ᴅᴀɢɢᴇʀs");
        bwTell(b, t, "astra", "Phantom Daggers", "is throwing");
        soundAt(b.getLocation(), "entity.illusioner.cast_spell", 1.2f, 1.3f);
        double yaw = b.getLocation().getYaw();
        List<ItemDisplay> dgs = new ArrayList<>();
        for (int i = 1; i <= 5; i++) {
            double a = yaw + 90 + ((i - 3) * 30);
            Vector v = SpeedGemFeature.sphericalV(1.2, a, 0);
            Location p = offset(b.getLocation().clone().add(0, 2.2, 0), v);
            ItemDisplay dg = b.getWorld().spawn(p, ItemDisplay.class);
            dg.setPersistent(false);
            ItemStack shell = new ItemStack(Material.NAUTILUS_SHELL);
            ItemMeta meta = shell.getItemMeta();
            Bliss.setCustomModelData(meta, 230);
            shell.setItemMeta(meta);
            dg.setItemStack(shell);
            dg.setTransformation(new org.bukkit.util.Transformation(
                    new org.joml.Vector3f(), new org.joml.Quaternionf(),
                    new org.joml.Vector3f(0.9f, 0.9f, 0.9f), new org.joml.Quaternionf()));
            dg.setTeleportDuration(1);
            draw(Particle.REVERSE_PORTAL, p, 6, new Vector(0.1, 0.1, 0.1), 0.05);
            dgs.add(dg);
        }
        // 10 ticks of hovering dust
        int[] i = {0};
        Runnable[] hover = {null};
        hover[0] = () -> {
            for (ItemDisplay dg : dgs) {
                if (dg.isValid()) {
                    drawData(Particle.DUST, dg.getLocation(), 1,
                            new Vector(0.1, 0.1, 0.1), 0,
                            dust(Color.fromRGB(160, 31, 255), 1));
                }
            }
            i[0]++;
            if (i[0] < 10) {
                later(1, hover[0]);
            } else {
                launchDaggers(b, t, dgs, 0);
            }
        };
        hover[0].run();
    }

    private void launchDaggers(Player b, Player t, List<ItemDisplay> dgs, int idx) {
        if (idx >= dgs.size() || t.isDead()) {
            for (ItemDisplay dg : dgs) {
                if (dg.isValid()) {
                    dg.remove();
                }
            }
            return;
        }
        ItemDisplay dg = dgs.get(idx);
        soundAt(b.getLocation(), "item.trident.throw", 1f, 1.5f);
        // Skript: bwDaggerFly runs (waiting) then `wait 2` before the next
        daggerFly(b, t, dg, () -> later(2, () -> launchDaggers(b, t, dgs, idx + 1)));
    }

    private void daggerFly(Player b, Player t, ItemDisplay dg, Runnable then) {
        int[] i = {0};
        Runnable[] step = {null };
        step[0] = () -> {
            if (t.isDead()) {
                dg.remove();
                if (then != null) {
                    then.run();
                }
                return;
            }
            Location pos = t.getLocation().clone().add(0, 1.1, 0);
            Vector v = pos.toVector().subtract(dg.getLocation().toVector());
            if (v.length() < 1) {
                bwHit(b, t, 0.6);
                draw(Particle.WITCH, pos, 12, new Vector(0.2, 0.3, 0.2), 0.1);
                drawData(Particle.DUST, pos, 8, new Vector(0.2, 0.3, 0.2), 0,
                        dust(Color.fromRGB(160, 31, 255), 1.4));
                soundAt(pos, "entity.player.hurt_sweet_berry_bush", 1f, 1.5f);
                dg.remove();
                if (then != null) {
                    then.run();
                }
                return;
            }
            setLen(v, 0.9);
            dg.teleport(dg.getLocation().add(v));
            drawData(Particle.DUST, dg.getLocation(), 2, ZERO, 0,
                    dust(Color.fromRGB(160, 31, 255), 1));
            i[0]++;
            if (i[0] < 30) {
                later(1, step[0]);
            } else {
                dg.remove();
                if (then != null) {
                    then.run();
                }
            }
        };
        step[0].run();
    }

    private void bwVoid(Player b) {
        bwPopup(b, "<##A01FFF>&l🌌 ᴀsᴛʀᴀʟ ᴠᴏɪᴅ");
        Location l = b.getLocation().clone().add(0, 1, 0);
        soundAt(l, "block.end_portal.spawn", 0.6f, 1.6f);
        soundAt(l, "entity.warden.heartbeat", 1.5f, 0.8f);
        for (Player p : l.getWorld().getNearbyPlayers(l, 6)) {
            if (bwValid(p)) {
                p.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 40, 0));
                p.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, 80, 0));
                send(p, "<##A01FFF>🔮 " + b.getName()
                        + " <##B8FFFB>dragged you into the <##A01FFF>Astral Void");
            }
        }
        int[] i = {1};
        Runnable[] step = {null};
        step[0] = () -> {
            double r = 6 - (i[0] * 0.45);
            for (int k = 0; k < 24; k++) {
                Vector v = SpeedGemFeature.sphericalV(r, randInt(0, 360),
                        randInt(-50, 50));
                drawData(Particle.DUST, offset(l, v), 1, ZERO, 0,
                        dust(Color.fromRGB(160, 31, 255), 1.5));
                if (chance(30)) {
                    drawData(Particle.DUST, offset(l, v), 1, ZERO, 0,
                            dust(Color.fromRGB(25, 10, 40), 2));
                }
            }
            draw(Particle.REVERSE_PORTAL, l, 8, new Vector(0.6, 0.6, 0.6), 0.4);
            i[0]++;
            if (i[0] <= 12) {
                later(1, step[0]);
            }
        };
        step[0].run();
    }
}
