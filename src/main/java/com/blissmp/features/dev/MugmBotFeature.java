package com.blissmp.features.dev;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Text;
import io.papermc.paper.event.player.PlayerItemCooldownEvent;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.sound.Sound;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.command.CommandSender;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Fireball;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.ShulkerBullet;
import org.bukkit.entity.TextDisplay;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.entity.Wither;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;

public class MugmBotFeature implements Feature {
    private static final String PREFIX = "<##FFD773>&lᴍᴜɢᴍ &8» &7";
    private static final String BOT_NAME = "muggy_";
    private static final String DISPLAY_NAME = "mugm_";
    private static final double HIT_RANGE = 3.2;
    private static final long HIT_DELAY = 550; // ms
    private static final double CHASE_SPEED = 0.3;
    private static final double AGGRO_RANGE = 30;
    private static final int ABILITY_CHANCE = 50;
    private static final long GLOBAL_COOLDOWN = 2500; // ms
    private static final double POWER = 1;
    private static final int CD_SCALE = 1;

    private static LivingEntity bot;
    private static UUID botUuid;
    private static boolean spawning;
    private static Player target;
    private static TextDisplay tag;
    private static boolean swing;
    private static long gcd;
    private static Location ladder;

    private static final Set<UUID> PROJ = new HashSet<>();
    private static final java.util.Map<String, Long> CD = new java.util.HashMap<>();
    private static final java.util.Map<String, Location> MARK = new java.util.HashMap<>();
    private static final Set<String> UNLUCKY = new java.util.HashSet<>();
    private static final java.util.Map<String, Long> LOCK_UNTIL = new java.util.HashMap<>();
    private static final java.util.Map<String, String> LOCK_TYPE = new java.util.HashMap<>();
    private static final java.util.Map<String, Integer> HEARTLOCK = new java.util.HashMap<>();

    private static long mugmNow() { return System.currentTimeMillis(); }

    // ------------------------------------------------------------------
    // Spawn
    // ------------------------------------------------------------------
    public static void mugmSpawn() {
        if (spawning || (bot != null && bot.isValid())) return;
        spawning = true;
        int x = 30 + ThreadLocalRandom.current().nextInt(21);
        int y = 120 + ThreadLocalRandom.current().nextInt(21);
        int z = 17 + ThreadLocalRandom.current().nextInt(21);
        String ix = x + "";
        String iy = y + "";
        String iz = z + "";
        final Location loc = new Location(Bukkit.getWorld("world"), x + 0.5, y + 0.5, z + 0.5);

        // display orbit
        final long[] frame = {0};
        final BukkitTask orbit = new BukkitRunnable() {
            @Override public void run() {
                frame[0]++;
                double ang = Math.toRadians(frame[0] * 10.0); // (frame * 2) * 5
                double r = 1.5;
                Location p = loc.clone().add(
                        Math.sin(ang) * r,
                        1 + Math.sin(ang * 2) * 0.5,
                        Math.cos(ang) * r);
                p.setDirection(new Vector(0, -1, 0));
                spawnParticleBurst(p);
                if (frame[0] >= 14) {
                    cancel();
                }
            }
        }.runTaskTimer(plugin(), 1L, 1L);

        // wait 20 ticks, then finish
        final int[] tries = {0};
        new BukkitRunnable() {
            @Override public void run() {
                tries[0]++;
                Block b = loc.getBlock();
                if (!b.getType().isAir()) {
                    cancel();
                    spawning = false;
                    return;
                }
                if (tries[0] >= 20) {
                    cancel();
                    finishSpawn(x, y, z, ix, iy, iz);
                }
            }
        }.runTaskTimer(plugin(), 1L, 2L);
    }

    private static void spawnParticleBurst(Location p) {
        p.getWorld().spawnParticle(Particle.FIREWORK, p, 1, 0, 0, 0, 0);
        p.getWorld().spawnParticle(Particle.CLOUD, p, 3, 0.2, 0.2, 0.2, 0.01);
    }

    private static void finishSpawn(int x, int y, int z, String ix, String iy, String iz) {
        Vars.set("spawnx", ix);
        Vars.set("spawny", iy);
        Vars.set("spawnz", iz);
        // vexbot spawn
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "vexbot spawn " + ix + " " + iy + " " + iz);
        // playerkits give newyay <loc>
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(),
                "playerkits give newyay " + x + " 121.5 " + z);
        spawning = false;
    }

    // ------------------------------------------------------------------
    // Bot lifecycle
    // ------------------------------------------------------------------
    private static void ensureBot() {
        if (bot != null && bot.isValid()) return;
        bot = mugmFind();
        if (bot == null) return;
        botUuid = bot.getUniqueId();
        tag = spawnTag(bot);
    }

    public static void onBotDamaged(EntityDamageByEntityEvent e) {
        if (e.getEntity() != bot || bot == null) return;
        ensureBot();
        if (UNLUCKY.remove(BOT_NAME + "-unlucky")) {
            if (target != null) {
                Player tt = target;
                tt.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, 100, 0));
            }
        }
        if (ThreadLocalRandom.current().nextInt(100) < 30) {
            Entity src = e.getDamager();
            Location l = src instanceof LivingEntity le ? le.getLocation() : bot.getLocation();
            bot.teleport(l.add(0, 5, 0));
        }
    }

    public static void onFall(EntityDamageEvent e) {
        if (e.getEntity() != bot || bot == null) return;
        ensureBot();
        if (HEARTLOCK.get(BOT_NAME + "-heartlock") == null) {
            HEARTLOCK.put(BOT_NAME + "-heartlock", 5);
        } else {
            HEARTLOCK.put(BOT_NAME + "-heartlock", HEARTLOCK.get(BOT_NAME + "-heartlock") + 1);
        }
    }

    public static void onItemCooldown(PlayerItemCooldownEvent e) {
        if (!e.getType().name().contains("TOTEM")) return;
        Vars.set("mgcooldown", 200);
    }

    public static void onInteract(PlayerInteractEvent e) {
        if (!Vars.isSet("mgcooldown")) return;
        if (e.getHand() != EquipmentSlot.HAND) return;
        if (e.getAction() != org.bukkit.event.block.Action.RIGHT_CLICK_AIR
                && e.getAction() != org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK) return;
        e.setCancelled(true);
        Vars.delete("mgcooldown");
    }

    public static void onConsume(PlayerItemConsumeEvent e) {
        if (!Vars.isSet("mgcooldown")) return;
        e.setCancelled(true);
        Vars.delete("mgcooldown");
    }

    public static void onPlayerDamage(EntityDamageByEntityEvent e) {
        if (Vars.isSet("mgactive")) return;
        ensureBot();
        if (bot == null) return;
        if (e.getEntity() instanceof Player p && e.getDamager() == bot) {
            mugmGem(p);
        }
    }

    // ------------------------------------------------------------------
    // Core helpers
    // ------------------------------------------------------------------
    private static LivingEntity mugmFind() {
        LivingEntity b = null;
        for (World w : Bukkit.getWorlds()) {
            for (LivingEntity le : w.getLivingEntities()) {
                String name = le.customName() != null
                        ? Text.plain(le.customName()) : "";
                if (name.contains(BOT_NAME)) {
                    b = le;
                    break;
                }
            }
            if (b != null) break;
        }
        return b;
    }

    private static boolean mugmAlive() {
        if (bot == null) return false;
        if (!bot.isValid()) {
            bot = mugmFind();
        }
        if (bot == null) {
            for (World w : Bukkit.getWorlds()) {
                for (Player p : w.getPlayers()) {
                    if (p.isOp()) {
                        p.sendActionBar(Text.parse(PREFIX + "&cI Died. &fRevive me."));
                        return false;
                    }
                }
            }
            return false;
        }
        return true;
    }

    /** mugm_gem — give a player the muggy gem with the un-luck lore line. */
    private static void mugmGem(Player p) {
        ItemStack gem = new ItemStack(Material.NETHERITE_SCRAP);
        ItemMeta im = gem.getItemMeta();
        if (im != null) {
            im.displayName(Text.parse(PREFIX + "The UnLucky Gem"));
            im.lore(List.of(Text.parse("&7Unlucky")));
            gem.setItemMeta(im);
        }
        p.getInventory().addItem(gem);
    }

    private static void mugmGive(Player p, ItemStack it) {
        if (it == null || it.getType() == Material.AIR) return;
        p.getInventory().addItem(it);
    }

    private static void mugmClear(Player p) {
        if (target == null) return;
        target.getInventory().clear();
    }

    private static void mugmRemove(Player p) {
        if (target == null) return;
        for (ItemStack it : p.getInventory().getContents().clone()) {
            if (it != null && it.getType() != Material.AIR) {
                String nm = it.getType().name();
                if (nm.contains("TOTEM") || nm.contains("SHIELD")) {
                    mugmTell("You cannot have a shield/totem equipped in this game!");
                    p.getInventory().remove(it);
                }
            }
        }
    }

    private static boolean mugmValid(Player p) {
        return p != null && p.isValid();
    }

    private static Player mugmTarget() {
        if (bot == null) return null;
        java.util.Collection<Player> near = bot.getWorld().getNearbyPlayers(bot.getLocation(), AGGRO_RANGE);
        double best = Double.MAX_VALUE;
        Player pick = null;
        for (Player p : near) {
            double d = p.getLocation().distance(bot.getLocation());
            if (d < best) {
                best = d;
                pick = p;
            }
        }
        return pick;
    }

    private static void mugmFace(Entity b, Entity e) {
        b.setRotation(mugmYaw(b, e), 0);
    }

    private static float mugmYaw(Entity b, Entity e) {
        Vector d = e.getLocation().toVector().subtract(b.getLocation().toVector());
        return (float) Math.toDegrees(Math.atan2(-d.getX(), d.getZ()));
    }

    private static void mugmMelee() {
        if (bot == null || target == null) return;
        if (!com.blissmp.utils.Bliss.sameWorld(target.getLocation(), bot.getLocation())) return;
        if (target.getLocation().distance(bot.getLocation()) > HIT_RANGE) return;
        target.damage(POWER * CD_SCALE, bot);
    }

    private static TextDisplay spawnTag(LivingEntity b) {
        TextDisplay t = (TextDisplay) b.getWorld().spawnEntity(
                b.getLocation().add(0, 0.5, 0), EntityType.TEXT_DISPLAY);
        t.text(Text.parse(DISPLAY_NAME + "Mugm"));
        t.setBillboard(Display.Billboard.CENTER);
        t.setShadowed(true);
        t.setSeeThrough(false);
        t.setBackgroundColor(Color.fromARGB(120, 0, 0, 0));
        t.setTeleportDuration(2);
        return t;
    }

    // ------------------------------------------------------------------
    // Timers (mugm.sk: on load: melee 2 ticks, thinking 10 ticks)
    // ------------------------------------------------------------------
    private static org.bukkit.scheduler.BukkitTask meleeTimer;
    private static org.bukkit.scheduler.BukkitTask thinkTimer;

    public static void startTimers() {
        stopTimers();
        ensureBot();
        meleeTimer = new BukkitRunnable() {
            @Override public void run() {
                if (mugmTarget() == null) {
                    target = null;
                    mugmMelee();
                } else {
                    target = mugmTarget();
                    swing = true;
                    mugmMelee();
                    mugmMelee();
                    mugmFace(bot, target);
                }
            }
        }.runTaskTimer(plugin(), 2L, 2L);

        thinkTimer = new BukkitRunnable() {
            @Override public void run() {
                if (!mugmAlive()) { mugmStop(); return; }
                if (tag == null || !tag.isValid()) {
                    tag = spawnTag(bot);
                }
                if (tag != null && tag.isValid()) {
                    tag.teleport(bot.getLocation().add(0, 0.5, 0));
                    swing = false;
                }
                if (bot.customName() != null
                        && !Text.plain(bot.customName())
                                .equals(DISPLAY_NAME + "Mugm")) {
                    bot.customName(Text.mm(DISPLAY_NAME + "Mugm"));
                }
                Player t = target;
                if (t == null || !mugmValid(t)) {
                    target = null;
                    target = mugmTarget();
                }
                if (target != null && mugmValid(target)) {
                    mgThink();
                }
            }
        }.runTaskTimer(plugin(), 10L, 10L);
    }

    private static void stopTimers() {
        if (meleeTimer != null && !meleeTimer.isCancelled()) {
            meleeTimer.cancel();
        }
        meleeTimer = null;
        if (thinkTimer != null && !thinkTimer.isCancelled()) {
            thinkTimer.cancel();
        }
        thinkTimer = null;
    }

    private static void mugmStop() {
        // nothing persistent to clear; Skript's stop script = just return
    }

    // ------------------------------------------------------------------
    // /mugmspawn — /mugmspawn [kill|setgem|help]
    // ------------------------------------------------------------------
    public static class SpawnCommand implements com.blissmp.commands.CommandManager.CommandHandler {
        @Override public boolean execute(CommandSender s, String label, String[] args) {
            if (args.length == 0) {
                mugmSpawn();
                return true;
            }
            String a = args[0].toLowerCase(java.util.Locale.ROOT);
            switch (a) {
                case "kill" -> {
                    if (bot != null) bot.remove();
                    bot = null;
                    target = null;
                }
                case "setgem" -> {
                    if (s instanceof Player p) {
                        ItemStack gem = new ItemStack(Material.NETHERITE_SCRAP);
                        ItemMeta im = gem.getItemMeta();
                        if (im != null) {
                            im.displayName(Text.parse(PREFIX + "The UnLucky Gem"));
                            im.lore(List.of(Text.parse("&7Unlucky")));
                            gem.setItemMeta(im);
                        }
                        p.getInventory().addItem(gem);
                    }
                }
                case "help" -> s.sendMessage(Text.mm(
                        PREFIX + "/mugmspawn (spawn)" + "\n"
                                + PREFIX + "/mugmspawn kill (kill mugm)" + "\n"
                                + PREFIX + "/mugmspawn setgem (get gem)"));
                default -> {}
            }
            return true;
        }
    }

    // ------------------------------------------------------------------
    // Thinking (mg_think — mugm.sk:119)
    // ------------------------------------------------------------------
    private static void mgThink() {
        if (target == null || !mugmValid(target)) { target = mugmTarget(); }
        Player t = target;
        if (t == null || !mugmValid(t)) return;
        mugmFace(bot, t);
        Location b = bot.getLocation();
        double d = t.getLocation().distance(b);
        if (ThreadLocalRandom.current().nextInt(100) < ABILITY_CHANCE) {
            double r = ThreadLocalRandom.current().nextDouble(1, 4);
            if (d <= 10 && r <= 1.25) mgDaggers(b, t);
            else if (d <= 5 && r <= 1.5) mgSword(b, t);
            else if (d <= 2 && r <= 1.75) mgSlash(b, t);
            else if (d <= 10 && r <= 2.0) mgWarden(b, t);
            else if (d <= 20 && r <= 2.25) mgFireball(b, t);
            else if (d <= 25 && r <= 2.5) mgDash(b, t);
            else if (d <= 15 && r <= 2.75) mgBash(b, t);
            else if (d <= 15 && r <= 3.0) mgMeteor(b, t);
            else if (d <= 10 && r <= 3.25) mgBlitz(b, t);
            else if (d <= 20 && r <= 3.5) mgBarrage(b, t);
            else if (d <= 15 && r <= 3.75) mgHail(b, t);
            else if (d <= 15 && r <= 4.0) mgDrill(b, t);
            else if (d <= 10 && r <= 4.25) mgRage(b, t);
            else if (d <= 15 && r <= 4.5) mgWarp(b, t);
            else if (d <= 10 && r <= 4.75) mgBurst(b, t);
            else if (d <= 15 && r <= 5.0) mgPillar(b, t);
            else mgLadder(b, t);
        }
        if (mugmNow() - gcd >= GLOBAL_COOLDOWN) {
            gcd = mugmNow();
            mgMeleeSwing(b, t);
        }
        if (ThreadLocalRandom.current().nextInt(100) < 15) mgBlink(b, t);
        if (d >= 15) mgShadow();
    }

    private static boolean onCooldown(String key, long ms) {
        Long last = CD.get(key);
        return last != null && mugmNow() - last < ms;
    }

    private static void mgCast(Consumer<Location> fx, long ms, String key) {
        if (onCooldown(key, ms)) return;
        CD.put(key, mugmNow());
        fx.accept(bot != null ? bot.getLocation() : null);
    }

    // ------------------------------------------------------------------
    // Effects
    // ------------------------------------------------------------------
    private static void mgHit(Player p, double amt) {
        if (target == null) return;
        Location loc = target.getLocation().clone();
        for (Player pl : Bukkit.getOnlinePlayers()) {
            pl.getWorld().playSound(Sound.sound(
                    net.kyori.adventure.key.Key.key("minecraft:entity.allay.hurt"),
                    Sound.Source.MASTER, 1, 1), loc.getX(), loc.getY(), loc.getZ());
        }
        // HURT_DISPLAY entity type is unavailable in this API — flash a text marker instead
        TextDisplay hd = (TextDisplay) target.getWorld().spawnEntity(
                target.getLocation().add(0, 1, 0), EntityType.TEXT_DISPLAY);
        hd.text(Text.parse("✖"));
        hd.setBillboard(Display.Billboard.CENTER);
        hd.setShadowed(true);
        hd.setTeleportDuration(1);
        hd.setBackgroundColor(Color.fromARGB(180, 255, 40, 40));
        later(1L, hd::remove);
        target.damage(amt, bot);
    }

    private static void mgRing(Location b, String type, double speed, int size) {
        int count = type.equals("smoke") ? 1 : type.equals("red") ? 5 : 30;
        Particle p = switch (type) {
            case "smoke" -> Particle.CAMPFIRE_COSY_SMOKE;
            case "red" -> Particle.DUST;
            default -> Particle.SOUL_FIRE_FLAME;
        };
        Particle.DustOptions dust = new Particle.DustOptions(Color.fromRGB(255, 50, 50), 1f);
        for (int i = 1; i <= size; i++) {
            final int ring = i;
            repeat(size, 1, idx -> {
                double ang = idx * 360.0 / size;
                Location at = b.clone().add(
                        Math.sin(Math.toRadians(ang)) * ring * speed,
                        0.15,
                        Math.cos(Math.toRadians(ang)) * ring * speed);
                if (type.equals("red")) {
                    at.getWorld().spawnParticle(Particle.DUST, at, count, 0, 0, 0, 0, dust);
                } else {
                    at.getWorld().spawnParticle(p, at, count, 0, 0, 0, 0);
                }
            });
        }
    }

    private static void mgLine(Location b, Location t, String type) {
        double dist = b.distance(t);
        for (int i = 0; i < dist; i++) {
            Location at = b.clone().add(t.toVector().subtract(b.toVector())
                    .normalize().multiply(i));
            at.getWorld().spawnParticle(Particle.SNOWFLAKE, at, 3, 0.05, 0.05, 0.05, 0);
        }
    }

    private static void mgPush(Location b, Location t) {
        Vector dir = t.toVector().subtract(b.toVector()).normalize();
        Vector v = dir.multiply(1.5).add(new Vector(0, 0.25, 0));
        if (target != null) {
            target.setVelocity(v);
        }
    }

    private static void mgPopup(String s) {
        if (target == null) return;
        target.sendActionBar(Text.mm(PREFIX + s));
    }

    private static void mugmTell(String s) {
        if (target == null) return;
        target.sendMessage(Text.mm(PREFIX + s));
    }

    private static void mgStrip(String s) {
        if (target != null) {
            target.getInventory().clear();
        }
    }

    // ------------------------------------------------------------------
    // Abilities
    // ------------------------------------------------------------------
    /** mg_daggers — mugm.sk:234 */
    private static void mgDaggers(Location b, Player t) {
        List<ItemDisplay> dgs = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            ItemDisplay dg = (ItemDisplay) b.getWorld().spawnEntity(
                    b.clone().add(0, 1, 0), EntityType.ITEM_DISPLAY);
            dg.setItemStack(new ItemStack(Material.TRIDENT));
            dgs.add(dg);
        }
        for (int i = 0; i < dgs.size(); i++) {
            ItemDisplay dg = dgs.get(i);
            final int idx = i;
            later(10L + 2L * idx, () -> {
                mgDaggerFly(b, t, dg);
                sound(b.getWorld(), b, "item.trident.throw", 1f, 1.5f);
            });
        }
        mgCast(loc -> mgRing(loc, "smoke", 1, 5), 5000, "mgdaggers");
        mgPopup("Daggers!");
    }

    private static void mgDaggerFly(Location b, Player t, ItemDisplay dg) {
        if (t == null || dg == null || !dg.isValid()) return;
        dg.setVelocity(t.getLocation().toVector().subtract(dg.getLocation().toVector())
                .normalize().multiply(2).add(new Vector(0, 0.15, 0)));
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.getWorld().playSound(Sound.sound(
                    net.kyori.adventure.key.Key.key("minecraft:item.trident.riptide_2"),
                    Sound.Source.MASTER, 1, 1.5f), dg.getLocation().getX(), dg.getLocation().getY(), dg.getLocation().getZ());
        }
        new BukkitRunnable() {
            @Override public void run() {
                if (dg.isValid()) dg.remove();
            }
        }.runTaskLater(plugin(), 15L);
    }

    /** mg_bash — mugm.sk:299 */
    private static void mgBash(Location b, Player t) {
        Entity f = b.getWorld().spawnEntity(b.clone().add(0, 2.4, 0), EntityType.FIREWORK_ROCKET);
        if (f instanceof org.bukkit.entity.Firework fw) {
            FireworkMeta meta = fw.getFireworkMeta();
            meta.setPower(1);
            fw.setFireworkMeta(meta);
        }
        f.setVelocity(new Vector(0, 0.5, 0));
        f.addScoreboardTag("mgbash");
        new BukkitRunnable() {
            @Override public void run() {
                if (f.isValid()) f.remove();
            }
        }.runTaskLater(plugin(), 20L);
        mgCast(loc -> mgRing(loc, "smoke", 1, 5), 5000, "mgbash");
        mgPopup("Bash!");
        later(2L, () -> {
            repeat(20, 1, i -> {
                if (f.isValid() && t != null) {
                    f.teleport(t.getLocation().add(0, 0.5, 0));
                    if (f.isOnGround()) {
                        for (Player p : Bukkit.getOnlinePlayers()) {
                            p.getWorld().playSound(Sound.sound(
                                    net.kyori.adventure.key.Key.key("minecraft:block.stone.step"),
                                    Sound.Source.MASTER, 1, 1), f.getLocation().getX(), f.getLocation().getY(), f.getLocation().getZ());
                        }
                        f.remove();
                    }
                }
            });
        });
    }

    /** mg_blitz — mugm.sk:357 */
    private static void mgBlitz(Location b, Player t) {
        mgCast(loc -> mgRing(loc, "smoke", 1, 10), 5000, "mgblitz");
        mgPopup("Blitz!");
        for (int i = 0; i < 3; i++) {
            final int step = i;
            later(step * 5L, () -> {
                if (target == null) return;
                bot.teleport(target.getLocation().add(
                        ThreadLocalRandom.current().nextDouble(-4, 4), 2,
                        ThreadLocalRandom.current().nextDouble(-4, 4)));
            });
        }
    }

    /** mg_barrage — mugm.sk:383 */
    private static void mgBarrage(Location b, Player t) {
        List<Arrow> arrs = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            Arrow a = (Arrow) b.getWorld().spawnEntity(
                    b.clone().add(0, 1, 0), EntityType.ARROW);
            arrs.add(a);
        }
        for (Arrow a : arrs) {
            new BukkitRunnable() {
                @Override public void run() {
                    if (a.isValid() && t != null) {
                        a.teleport(t.getLocation().add(
                                ThreadLocalRandom.current().nextDouble(-4, 4), 1,
                                ThreadLocalRandom.current().nextDouble(-4, 4)));
                    }
                }
            }.runTaskTimer(plugin(), 20L, 10L);
        }
        mgCast(loc -> mgRing(loc, "smoke", 1, 10), 5000, "mgbarrage");
        mgPopup("Barrage!");
        for (Arrow a : arrs) {
            PROJ.add(a.getUniqueId());
        }
    }

    /** mg_blitz_burst (burst) — mugm.sk:414 */
    private static void mgBurst(Location b, Player t) {
        repeat(5, 1, i -> {
            later(5L * i, () -> {
                if (target == null) return;
                Location bL = bot.getLocation();
                bL.add(ThreadLocalRandom.current().nextDouble(-3, 3), 0,
                        ThreadLocalRandom.current().nextDouble(-3, 3));
                sound(bL.getWorld(), bL, "entity.wither.shoot", 1, 1);
                if (target != null) {
                    Vector v = target.getLocation().toVector()
                            .subtract(bL.toVector()).normalize().multiply(2);
                    target.setVelocity(v);
                    for (Player p : Bukkit.getOnlinePlayers()) {
                        p.getWorld().playSound(Sound.sound(
                                net.kyori.adventure.key.Key.key("minecraft:entity.evoker.cast_spell"),
                                Sound.Source.MASTER, 1, 1), target.getLocation().getX(), target.getLocation().getY(), target.getLocation().getZ());
                    }
                }
            });
        });
        mgCast(loc -> mgRing(loc, "smoke", 1, 10), 5000, "mgburst");
        mgPopup("Burst!");
    }

    /** mg_warp — mugm.sk:428 */
    private static void mgWarp(Location b, Player t) {
        repeat(5, 1, i -> {
            later(5L * i, () -> {
                if (target == null) return;
                bot.teleport(target.getLocation().add(
                        ThreadLocalRandom.current().nextDouble(-5, 5), 2,
                        ThreadLocalRandom.current().nextDouble(-5, 5)));
            });
        });
        mgCast(loc -> mgRing(loc, "smoke", 1, 10), 5000, "mgwarp");
        mgPopup("Warp!");
    }

    /** mg_firball (fireball) — mugm.sk:470 */
    private static void mgFireball(Location b, Player t) {
        TextDisplay disp = (TextDisplay) b.getWorld().spawnEntity(
                b.clone().add(0, 2, 0), EntityType.TEXT_DISPLAY);
        disp.text(Text.parse("Fire Ball"));
        disp.setBillboard(Display.Billboard.CENTER);
        disp.setShadowed(true);
        disp.setBackgroundColor(Color.fromARGB(150, 255, 204, 0));
        disp.setTeleportDuration(1);
        repeat(16, 1, i -> {
            if (disp.isValid() && target != null) {
                disp.teleport(target.getLocation().add(0, 0.7, 0));
                Location at = disp.getLocation();
                at.getWorld().spawnParticle(Particle.FIREWORK, at, 1, 0.1, 0.1, 0.1, 0);
            } else if (!disp.isValid()) {
                disp.remove();
            }
        });
        later(17L, () -> {
            if (disp.isValid()) disp.remove();
            mgBoom(b, t, 3.0);
        });
        mgCast(loc -> mgRing(loc, "red", 1, 5), 5000, "mgfireball");
        mgPopup("Fireball!");
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.getWorld().playSound(Sound.sound(
                    net.kyori.adventure.key.Key.key("minecraft:entity.blaze.shoot"),
                    Sound.Source.MASTER, 1, 1), b.getX(), b.getY(), b.getZ());
        }
    }

    /** mg_dash — mugm.sk:510 */
    private static void mgDash(Location b, Player t) {
        Entity f = b.getWorld().spawnEntity(b, EntityType.FIREWORK_ROCKET);
        if (f instanceof org.bukkit.entity.Firework fw) {
            FireworkMeta meta = fw.getFireworkMeta();
            meta.setPower(1);
            fw.setFireworkMeta(meta);
        }
        f.setVelocity(new Vector(0, 0.5, 0));
        f.addScoreboardTag("mgdash");
        repeat(10, 1, i -> {
            if (f.isValid() && t != null) {
                f.teleport(t.getLocation().add(0, 1.5, 0));
                Vector v = f.getLocation().toVector()
                        .subtract(f.getLocation().toVector()).normalize();
                if (v.length() < 0.1) return;
                f.setVelocity(v);
                Location at = f.getLocation();
                at.getWorld().spawnParticle(Particle.FLAME, at, 1, 0.1, 0.1, 0.1, 0);
            }
        });
        mgCast(loc -> mgRing(loc, "smoke", 1, 5), 5000, "mgdash");
        mgPopup("Dash!");
        new BukkitRunnable() {
            @Override public void run() {
                if (f.isValid()) f.remove();
            }
        }.runTaskLater(plugin(), 11L);
    }

    /** mg_hail — mugm.sk:539 */
    private static void mgHail(Location b, Player t) {
        repeat(5, 1, i -> {
            later(5L * i, () -> {
                if (target == null) return;
                Location tl = target.getLocation().clone();
                tl.getWorld().spawnParticle(Particle.SNOWFLAKE, tl, 1, 0.2, 0.2, 0.2, 0);
                target.damage(1, bot);
            });
        });
        mgCast(loc -> mgRing(loc, "smoke", 1, 10), 5000, "mghail");
        mgPopup("Hail!");
        sound(b.getWorld(), b, "entity.player.hurt_freeze", 1, 1);
    }

    /** mg_drill — mugm.sk:554 */
    private static void mgDrill(Location b, Player t) {
        mgCast(loc -> mgRing(loc, "smoke", 1, 10), 5000, "mgdrill");
        mgPopup("Drill!");
        Vector dir = t.getLocation().toVector().subtract(b.toVector()).normalize();
        Vector p = b.toVector().add(dir.clone().multiply(1.5));
        repeat(16, 1, i -> {
            Block block = p.toLocation(b.getWorld()).getBlock();
            if (!block.getType().isAir() && block.getType().isSolid()) {
                sound(b.getWorld(), block.getLocation(), "block.stone.break", 1, 1);
            }
            p.toLocation(b.getWorld()).getWorld().spawnParticle(
                    Particle.FLAME, p.toLocation(b.getWorld()), 3, 0.1, 0.1, 0.1, 0.01);
            p.add(dir);
        });
    }

    /** mg_ladder — mugm.sk:577 */
    private static void mgLadder(Location b, Player t) {
        Location ladderLoc = bot.getLocation().add(0, 1, 0).getBlock().getLocation();
        ladder = ladderLoc;
        if (ladder == null) return;
        ladder.getBlock().setType(Material.LADDER);
        ladder.getBlock().getRelative(BlockFace.UP).setType(Material.LADDER);
        Location pl = ladder.clone().add(0, 1, 0);
        sound(pl.getWorld(), pl, "block.ladder.place", 1, 1);
        mgPopup("Ladder!");
        mgCast(loc -> mgRing(loc, "smoke", 1, 5), 5000, "mgladder");
        repeat(14, 1, i -> {
            if (ladder == null) return;
            ladder.getBlock().setType(Material.LADDER);
            ladder.getBlock().getRelative(BlockFace.UP).setType(Material.LADDER);
            if (!ladder.getBlock().getType().name().contains("LADDER")) {
                ladder = null;
            }
        });
        later(15L, () -> {
            bot.setVelocity(new Vector(0, 0.5, 0));
            repeat(40, 1, i -> {
                if (ladder != null) ladder.getBlock().setType(Material.AIR);
                if (ladder != null) ladder.getBlock().getRelative(BlockFace.UP).setType(Material.AIR);
            });
            later(42L, () -> {
                if (ladder != null) ladder.getBlock().setType(Material.AIR);
                if (ladder != null) ladder.getBlock().getRelative(BlockFace.UP).setType(Material.AIR);
            });
        });
    }

    /** mg_warden — mugm.sk:611 */
    private static void mgWarden(Location b, Player t) {
        Entity w = b.getWorld().spawnEntity(b.clone().add(0, 2, 0), EntityType.WITHER);
        if (w instanceof Wither wi) {
            wi.setAI(false);
            wi.setInvulnerable(true);
        }
        w.setVelocity(new Vector(0, 0.5, 0));
        w.addScoreboardTag("mgwarden");
        w.teleport(w.getLocation().setDirection(
                t.getLocation().toVector().subtract(w.getLocation().toVector())));
        mgCast(loc -> mgRing(loc, "smoke", 1, 10), 5000, "mgwarden");
        mgPopup("Warden!");
        new BukkitRunnable() {
            @Override public void run() {
                if (w.isValid()) w.remove();
            }
        }.runTaskLater(plugin(), 30L);
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.getWorld().playSound(Sound.sound(
                    net.kyori.adventure.key.Key.key("minecraft:entity.wither.spawn"),
                    Sound.Source.MASTER, 1, 1), w.getLocation().getX(), w.getLocation().getY(), w.getLocation().getZ());
        }
    }

    /** mg_meteor — mugm.sk:643 */
    private static void mgMeteor(Location b, Player t) {
        World w = b.getWorld();
        TNTPrimed tnt = (TNTPrimed) w.spawnEntity(
                b.clone().add(0, 15, 0), EntityType.TNT);
        Location loc = tnt.getLocation().add(
                ThreadLocalRandom.current().nextDouble(-5, 5), 0,
                ThreadLocalRandom.current().nextDouble(-5, 5));
        tnt.setVelocity(loc.toVector().subtract(tnt.getLocation().toVector())
                .normalize().multiply(0.6));
        tnt.setFuseTicks(50);
        tnt.addScoreboardTag("mgmeteor");
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.getWorld().playSound(Sound.sound(
                    net.kyori.adventure.key.Key.key("minecraft:entity.tnt.primed"),
                    Sound.Source.MASTER, 1, 1), b.getX(), b.getY(), b.getZ());
        }
        new BukkitRunnable() {
            @Override public void run() {
                if (tnt.isValid()) tnt.remove();
            }
        }.runTaskLater(plugin(), 52L);
        mgCast(l -> mgRing(l, "smoke", 1, 5), 5000, "mgmeteor");
        mgPopup("Meteor!");
    }

    /** mg_melee_swing — mugm.sk:676 */
    private static void mgMeleeSwing(Location b, Player t) {
        mgCast(l -> mgRing(l, "smoke", 1, 5), 500, "mgswing");
    }

    /** mg_rage — mugm.sk:680 */
    private static void mgRage(Location b, Player t) {
        mgPopup("Rage!");
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.getWorld().playSound(Sound.sound(
                    net.kyori.adventure.key.Key.key("minecraft:entity.ravager.roar"),
                    Sound.Source.MASTER, 1, 1), b.getX(), b.getY(), b.getZ());
        }
        mgCast(loc -> mgRing(loc, "smoke", 1, 10), 5000, "mgrage");
        repeat(5, 1, i -> {
            later(i * 5L, () -> {
                if (target == null) return;
                Location tl = target.getLocation();
                tl.getWorld().spawnParticle(Particle.DUST, tl, 10, 0.2, 0.2, 0.2, 0,
                        new Particle.DustOptions(Color.fromRGB(255, 50, 50), 1f));
                target.damage(1, bot);
            });
        });
    }

    /** mg_shadow — mugm.sk:698 */
    private static void mgShadow() {
        mgPopup("Shadow!");
        // only visible to the marked player
        if (target != null) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (!p.equals(target)) {
                    p.hidePlayer(plugin(), target);
                }
            }
        }
        later(200L, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) {
                p.showPlayer(plugin(), target);
            }
        });
    }

    /** mg_sword — mugm.sk:711 */
    private static void mgSword(Location b, Player t) {
        mgCast(l -> mgRing(l, "smoke", 1, 5), 5000, "mgsword");
        mgPopup("Sword!");
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.getWorld().playSound(Sound.sound(
                    net.kyori.adventure.key.Key.key("minecraft:entity.player.attack.sweep"),
                    Sound.Source.MASTER, 1, 1), b.getX(), b.getY(), b.getZ());
        }
        Location tl = t.getLocation();
        tl.getWorld().spawnParticle(Particle.SWEEP_ATTACK, tl, 1, 0.2, 0.2, 0.2, 0);
        repeat(5, 1, i -> {
            later(5L * i, () -> {
                if (target == null) return;
                bot.teleport(target.getLocation().add(
                        ThreadLocalRandom.current().nextDouble(-3, 3), 1,
                        ThreadLocalRandom.current().nextDouble(-3, 3)));
            });
        });
        later(25L, () -> {
            if (target == null) return;
            double d = target.getLocation().distance(bot.getLocation());
            if (d <= HIT_RANGE) {
                target.damage(10 * CD_SCALE, bot);
            }
        });
    }

    /** mg_slash — mugm.sk:746 */
    private static void mgSlash(Location b, Player t) {
        mgCast(l -> mgRing(l, "smoke", 1, 5), 5000, "mgslash");
        mgPopup("Slash!");
        if (target == null) return;
        Vector v = target.getLocation().toVector().subtract(b.toVector()).normalize();
        Vector vel = v.multiply(0.5).add(new Vector(0, 0.35, 0));
        target.setVelocity(vel);
        for (int i = 0; i < 4; i++) {
            Location at = b.clone().add(0, 1 + i, 0);
            at.getWorld().spawnParticle(Particle.SWEEP_ATTACK, at, 1, 0.1, 0.1, 0.1, 0);
        }
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.getWorld().playSound(Sound.sound(
                    net.kyori.adventure.key.Key.key("minecraft:entity.player.attack.sweep"),
                    Sound.Source.MASTER, 1, 1), b.getX(), b.getY(), b.getZ());
        }
    }

    /** mg_pillar — mugm.sk:775 */
    private static void mgPillar(Location b, Player t) {
        Entity sh = b.getWorld().spawnEntity(
                b.clone().add(0, 1, 0), EntityType.SHULKER_BULLET);
        sh.setVelocity(new Vector(0, 1, 0));
        sh.addScoreboardTag("mgpillar");
        mgCast(l -> mgRing(l, "smoke", 1, 5), 5000, "mgpillar");
        mgPopup("Pillar!");
        repeat(4, 1, i -> {
            Location at = b.clone().add(
                    ThreadLocalRandom.current().nextDouble(-4, 4), 1,
                    ThreadLocalRandom.current().nextDouble(-4, 4));
            at.getWorld().spawnParticle(Particle.CLOUD, at, 3, 0.1, 0.1, 0.1, 0);
        });
    }

    /** mg_blink — mugm.sk:799 */
    private static void mgBlink(Location b, Player t) {
        mgCast(l -> mgRing(l, "smoke", 1, 10), 5000, "mgblink");
        mgPopup("Blink!");
        if (target == null) return;
        bot.teleport(target.getLocation().add(
                ThreadLocalRandom.current().nextDouble(-3, 3), 0,
                ThreadLocalRandom.current().nextDouble(-3, 3)));
    }

    /** mg_boom — shared fireball/meteor explosion */
    private static void mgBoom(Location b, Player t, double radius) {
        Entity boom = b.getWorld().spawnEntity(b, EntityType.FIREBALL);
        if (boom instanceof Fireball fb) {
            fb.setDirection(new Vector(0, -1, 0));
        }
        boom.addScoreboardTag("mgboom");
        new BukkitRunnable() {
            @Override public void run() {
                if (boom.isValid()) boom.remove();
            }
        }.runTaskLater(plugin(), 3L);
    }

    // ------------------------------------------------------------------
    // Events
    // ------------------------------------------------------------------
    public static void onMove(PlayerMoveEvent e) {
        if (!Vars.isSet("mgactive")) return;
        ensureBot();
        if (bot == null) return;
        Player p = e.getPlayer();
        if (p == target && bot != null) {
            if (target != null && bot.getWorld() != target.getWorld()) return;
            if (target != null && target.getLocation().distance(bot.getLocation()) > 50) {
                target.teleport(bot.getLocation());
            }
        }
    }

    public static void onDeath(EntityDeathEvent e) {
        ensureBot();
        if (e.getEntity() == bot) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                p.sendActionBar(Text.parse(PREFIX + "&cI Died. &fRevive me."));
            }
            mugmClear(target);
        }
    }

    public static void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        if (p == target) {
            mugmTell("Player has quit");
            target = null;
        }
    }

    public static void onExplode(EntityExplodeEvent e) {
        Iterator<Block> it = e.blockList().iterator();
        while (it.hasNext()) {
            Block b = it.next();
            if (b.getType().name().contains("ORE")) {
                it.remove();
            }
        }
    }

    public static void onProjectileHit(ProjectileHitEvent e) {
        Entity proj = e.getEntity();
        if (!PROJ.remove(proj.getUniqueId())) return;
        if (proj instanceof Arrow a) {
            Entity hit = e.getHitEntity();
            if (hit == null) return;
            a.setPickupStatus(org.bukkit.entity.AbstractArrow.PickupStatus.DISALLOWED);
            for (int i = 0; i < 5; i++) {
                a.getWorld().spawnParticle(Particle.CRIT, a.getLocation(), 5, 0.1, 0.1, 0.1, 0);
            }
            a.remove();
            if (hit instanceof Player p) {
                if (p.getHealth() > 10) {
                    p.setHealth(10);
                }
                sound(p.getWorld(), p.getLocation(), "entity.arrow.hit_player", 1, 1);
            }
        }
    }

    public static void onProjectileLaunch(ProjectileLaunchEvent e) {
        Entity proj = e.getEntity();
        if (proj instanceof ShulkerBullet) {
            if (bot != null && target != null) {
                for (Player p : Bukkit.getOnlinePlayers()) {
                    p.getWorld().playSound(Sound.sound(
                            net.kyori.adventure.key.Key.key("minecraft:entity.shulker.shoot"),
                            Sound.Source.MASTER, 1, 1), proj.getX(), proj.getY(), proj.getZ());
                }
                proj.setVelocity(target.getLocation().toVector()
                        .subtract(proj.getLocation().toVector()).normalize().multiply(1.25));
                later(5L, () -> {
                    if (proj.isValid()) proj.remove();
                });
            } else if (bot != null) {
                if (target != null) {
                    proj.setVelocity(target.getLocation().toVector()
                            .subtract(proj.getLocation().toVector()).normalize().multiply(1.25));
                }
                later(5L, () -> {
                    if (proj.isValid()) proj.remove();
                });
            }
        }
    }

    // ------------------------------------------------------------------
    // Skript runtime helpers
    // ------------------------------------------------------------------
    private static Plugin plugin() {
        return BlissMP.getPlugin(BlissMP.class);
    }

    /** Skript wait(ms) as scheduler */
    private static void later(long ticks, Runnable r) {
        if (ticks <= 0) { r.run(); return; }
        new BukkitRunnable() {
            @Override public void run() { r.run(); }
        }.runTaskLater(plugin(), ticks);
    }

    /** Skript repeat n times with period ticks */
    private static void repeat(int total, long period, java.util.function.IntConsumer step) {
        if (total <= 0) return;
        new BukkitRunnable() {
            int i = 0;
            @Override public void run() {
                i++;
                step.accept(i);
                if (i >= total) cancel();
            }
        }.runTaskTimer(plugin(), period, period);
    }

    private static void sound(World w, Location l, String key, float vol, float pitch) {
        if (w == null || l == null) return;
        w.playSound(Sound.sound(
                com.blissmp.utils.Bliss.soundKey(key),
                Sound.Source.MASTER, vol, pitch), l.getX(), l.getY(), l.getZ());
    }

    @Override
    public String name() { return "mugmbot"; }

    @Override
    public void enable(BlissMP plugin) {
        plugin.getCommands().register(new SpawnCommand(), "mugmspawn");
        // start the bot timers (mugm.sk load triggers)
        Bukkit.getScheduler().runTask(plugin, MugmBotFeature::startTimers);
    }

    @Override
    public void disable() {
        stopTimers();
        if (tag != null && tag.isValid()) {
            tag.remove();
        }
        tag = null;
    }
}
