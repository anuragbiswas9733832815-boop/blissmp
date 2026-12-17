package com.blissmp.features.dev;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.commands.CommandManager.CommandHandler;
import com.blissmp.features.gems.speed.SpeedGemFeature;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Fireball;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Conversion of {@code Dev/boss.sk} — the five VexBot boss bots
 * (Pika, Pinity, Puppy, Wyll, Nemvevo): spawning ceremony &amp; PlayerKits 2
 * integration, floating health tags, melee chase AI, passive buffs, 36
 * abilities spanning Heretic, Auratus, all Bliss gems, and Awakened Gold,
 * combat/lock/parry/prophecy listeners, and {@code /bossbot} + individual
 * spawn commands.
 */
public final class BossFeature implements Feature {

    private static final String PREFIX = "<##FFD773>&lʙᴏss &8» &7";
    private static final boolean SKRIPT_PVP = true;
    private static final double HIT_RANGE = 3.2;
    private static final long HIT_DELAY_MS = 550L;
    private static final double CHASE_SPEED = 0.3;
    private static final double AGGRO_RANGE = 30.0;
    private static final double ABILITY_CHANCE = 55.0;
    private static final double GLOBAL_COOLDOWN_SEC = 2.2;
    private static final double POWER = 1.0;
    private static final double CD_SCALE = 1.0;

    private static final List<String> BOSS_NAMES =
            List.of("pika", "pinity", "puppy", "wyll", "nemvevo");

    private BlissMP plugin;
    private final List<BukkitTask> tasks = new ArrayList<>();

    @Override
    public String name() {
        return "Dev/boss.sk";
    }

    private Listener listener;

    @Override
    public void enable(BlissMP plugin) {
        this.plugin = plugin;
        onLoadSetup();

        this.listener = new BossListener();
        plugin.getServer().getPluginManager().registerEvents(
                this.listener, plugin);

        plugin.getCommands().register(new BossBotCommand(), "bossbot");
        plugin.getCommands().register(
                (s, l, a) -> quickSpawn(s, "pika"), "pikaspawn");
        plugin.getCommands().register(
                (s, l, a) -> quickSpawn(s, "pinity"), "pinityspawn");
        plugin.getCommands().register(
                (s, l, a) -> quickSpawn(s, "puppy"), "puppyspawn");
        plugin.getCommands().register(
                (s, l, a) -> quickSpawn(s, "wyll"), "wyllspawn");
        plugin.getCommands().register(
                (s, l, a) -> quickSpawn(s, "nemvevo"), "nemvevospawn");

        // every 2 ticks — tag position + melee AI
        tasks.add(Bukkit.getScheduler().runTaskTimer(plugin,
                this::everyTwoTicks, 2L, 2L));
        // every 10 ticks — tag HP text, retarget, passives, ability think
        tasks.add(Bukkit.getScheduler().runTaskTimer(plugin,
                this::everyTenTicks, 10L, 10L));
    }

    @Override
    public void disable() {
        if (listener != null) {
            HandlerList.unregisterAll(listener);
            listener = null;
        }
        for (BukkitTask task : tasks) {
            task.cancel();
        }
        tasks.clear();
    }

    // ------------------------------------------------------------------
    // on load & definitions
    // ------------------------------------------------------------------

    private void onLoadSetup() {
        Vars.deleteTemp("-bb::ids::*");
        bbDef("pika", "pika_", "<##C3001A>&lPika", "newyay", "gems,heretic");
        bbDef("pinity", "pinity_", "<##FFD773>&lPinity", "newyay", "auratus");
        bbDef("puppy", "puppy_", "<##A01FFF>&lPuppy", "newyay",
                "gems,gold,heretic,auratus");
        bbDef("wyll", "wyll_", "<##3FA9FF>&lWyll", "newyay", "");
        bbDef("nemvevo", "nemvevo_", "<##F6A8FF>&lNemvevo", "newyay", "astra");

        for (World w : Bukkit.getWorlds()) {
            for (Entity e : w.getEntities()) {
                if (e.getScoreboardTags().contains("bbfx")) {
                    e.remove();
                }
            }
        }
    }

    public static void bbDef(String id, String botname, String display,
                             String kit, String groups) {
        Vars.setTemp("-bb::cfg::" + id + "::botname", botname);
        Vars.setTemp("-bb::cfg::" + id + "::display", display);
        Vars.setTemp("-bb::cfg::" + id + "::kit", kit);
        Vars.setTemp("-bb::cfg::" + id + "::groups", groups);
        List<Object> ids = Vars.getTempList("-bb::ids::*");
        List<Object> copy = ids != null ? new ArrayList<>(ids) : new ArrayList<>();
        copy.add(id);
        Vars.setTemp("-bb::ids::*", copy);
    }

    public static boolean bbHas(String id, String group) {
        String groups = Vars.getTempString("-bb::cfg::" + id + "::groups", "");
        return groups.contains(group);
    }

    private static List<String> bossIds() {
        List<Object> raw = Vars.getTempList("-bb::ids::*");
        if (raw == null || raw.isEmpty()) {
            return BOSS_NAMES;
        }
        List<String> out = new ArrayList<>(raw.size());
        for (Object o : raw) {
            if (o != null) {
                out.add(String.valueOf(o));
            }
        }
        return out;
    }

    private static String cfgDisplay(String id) {
        return Vars.getTempString("-bb::cfg::" + id + "::display", "&fBoss");
    }

    private static boolean isKnownBoss(String id) {
        return id != null && !id.isEmpty()
                && Vars.isTempSet("-bb::cfg::" + id + "::display");
    }

    // ------------------------------------------------------------------
    // Commands
    // ------------------------------------------------------------------

    private boolean quickSpawn(CommandSender sender, String id) {
        if (!Bliss.isOpOrAdmin(sender)) {
            Text.send(sender, PREFIX + "&cYou can't use this.");
            return true;
        }
        if (sender instanceof Player player) {
            bbSpawnCmd(player, id);
        } else {
            Text.send(sender, PREFIX + "&cRun this command in game.");
        }
        return true;
    }

    private final class BossBotCommand implements CommandHandler {

        @Override
        public boolean execute(CommandSender sender, String label,
                               String[] args) {
            if (!Bliss.isOpOrAdmin(sender)) {
                Text.send(sender, PREFIX + "&cYou can't use this.");
                return true;
            }
            if (!(sender instanceof Player player)) {
                Text.send(sender, PREFIX + "&cRun /bossbot in game.");
                return true;
            }
            String sub = args.length >= 1
                    ? args[0].toLowerCase(Locale.ROOT) : "";
            String id = args.length >= 2
                    ? args[1].toLowerCase(Locale.ROOT) : "";

            if ("spawn".equals(sub)) {
                bbSpawnCmd(player, id);
            } else if ("kill".equals(sub) || "remove".equals(sub)) {
                if ("all".equals(id)) {
                    for (String bid : bossIds()) {
                        if (bbAlive(bid)) {
                            bbRemove(bid);
                        }
                    }
                    Text.send(player, PREFIX + "&fAll boss bots removed.");
                    return true;
                }
                if (!isKnownBoss(id)) {
                    Text.send(player, PREFIX + "&cUnknown boss. Use pika, "
                            + "pinity, puppy, wyll or nemvevo.");
                    return true;
                }
                if (!bbAlive(id)) {
                    Text.send(player, PREFIX + cfgDisplay(id)
                            + " &cisn't spawned.");
                    return true;
                }
                bbRemove(id);
                Text.send(player, PREFIX + cfgDisplay(id)
                        + " &fhas been &cremoved&f.");
            } else if ("setitem".equals(sub)) {
                if (!isKnownBoss(id)) {
                    Text.send(player, PREFIX + "&cUnknown boss. Use pika, "
                            + "pinity, puppy, wyll or nemvevo.");
                    return true;
                }
                ItemStack tool = player.getInventory().getItemInMainHand();
                if (tool == null || tool.getType().isAir()) {
                    Text.send(player, PREFIX + "&cHold the item first.");
                    return true;
                }
                ItemStack one = tool.clone();
                one.setAmount(1);
                Vars.set("bb::item::" + id, one);
                String itemName = Text.serialize(Bliss.itemName(tool));
                if (itemName.isEmpty()) {
                    itemName = tool.getType().name();
                }
                Text.send(player, PREFIX + "&fSaved &r" + itemName
                        + " &ffor " + cfgDisplay(id) + "&f.");
            } else if ("list".equals(sub)) {
                for (String bid : bossIds()) {
                    if (bbAlive(bid)) {
                        Player bot = getBot(bid);
                        long hp = bot != null ? Math.round(bot.getHealth()) : 0;
                        Text.send(player, PREFIX + cfgDisplay(bid)
                                + " &aalive &7(" + hp + " hp)");
                    } else {
                        Text.send(player, PREFIX + cfgDisplay(bid)
                                + " &8not spawned");
                    }
                }
            } else {
                Text.send(player, PREFIX
                        + "&f/bossbot spawn <pika|pinity|puppy|wyll|nemvevo>");
                Text.send(player, PREFIX
                        + "&f/bossbot kill <pika|pinity|puppy|wyll|nemvevo|all>");
                Text.send(player, PREFIX
                        + "&f/bossbot setitem <pika|pinity|puppy|wyll|nemvevo>"
                        + " &7(hold the item)");
                Text.send(player, PREFIX + "&f/bossbot list");
            }
            return true;
        }

        @Override
        public List<String> tabComplete(CommandSender sender, String label,
                                        String[] args) {
            if (args.length == 1) {
                return filterPrefix(List.of("spawn", "kill", "setitem", "list"),
                        args[0]);
            }
            if (args.length == 2) {
                if ("kill".equalsIgnoreCase(args[0])) {
                    return filterPrefix(
                            List.of("pika", "pinity", "puppy", "wyll",
                                    "nemvevo", "all"),
                            args[1]);
                }
                return filterPrefix(BOSS_NAMES, args[1]);
            }
            return List.of();
        }
    }

    private static List<String> filterPrefix(List<String> options,
                                             String typed) {
        String low = typed == null ? "" : typed.toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (String o : options) {
            if (o.startsWith(low)) {
                out.add(o);
            }
        }
        return out;
    }

    private void bbSpawnCmd(Player p, String id) {
        if (!isKnownBoss(id)) {
            Text.send(p, PREFIX + "&cUnknown boss. Use pika, pinity, puppy, "
                    + "wyll or nemvevo.");
            return;
        }
        if (bbAlive(id)) {
            Text.send(p, PREFIX + "&cOnly one " + cfgDisplay(id)
                    + " &ccan be out at a time. &7Use &f/bossbot kill " + id
                    + " &7first.");
            return;
        }
        if (Boolean.TRUE.equals(Vars.getTemp("-bb::spawning"))) {
            Text.send(p, PREFIX + "&cA boss is already being summoned...");
            return;
        }
        bbSpawn(id, p.getLocation().clone(), p);
    }

    // ------------------------------------------------------------------
    // Core helpers
    // ------------------------------------------------------------------

    public static long bbNow() {
        return System.currentTimeMillis();
    }

    public static String bbId(Entity e) {
        if (e == null) {
            return "";
        }
        return Vars.getTempString("-bb::of::" + e.getUniqueId(), "");
    }

    public static boolean bbIsBoss(Entity e) {
        if (e == null) {
            return false;
        }
        UUID uuid = e.getUniqueId();
        if (Vars.isTempSet("-bb::of::" + uuid)) {
            return true;
        }
        Object mugm = Vars.getTemp("-mugm::uuid");
        return mugm != null && uuid.toString().equals(String.valueOf(mugm));
    }

    private static Player bbFind(String id) {
        String expected = Vars.getTempString(
                "-bb::cfg::" + id + "::botname", "");
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getName().equals(expected) && !bbIsBoss(p)) {
                return p;
            }
        }
        return null;
    }

    private static Player getBot(String id) {
        Object o = Vars.getTemp("-bb::bot::" + id);
        return o instanceof Player p ? p : null;
    }

    public static boolean bbAlive(String id) {
        Player bot = getBot(id);
        if (bot == null) {
            return false;
        }
        if (!bot.isOnline()) {
            bbClear(id);
            return false;
        }
        return true;
    }

    public static void bbClear(String id) {
        Object tagObj = Vars.getTemp("-bb::tag::" + id);
        if (tagObj instanceof Entity tag) {
            tag.remove();
        }
        Player bot = getBot(id);
        if (bot != null) {
            Vars.deleteTemp("-bb::of::" + bot.getUniqueId());
        }
        Vars.deleteTemp("-bb::bot::" + id);
        Vars.deleteTemp("-bb::tag::" + id);
        Vars.deleteTemp("-bb::target::" + id);
        Vars.deleteTemp("-bb::gcd::" + id);
        Vars.deleteTemp("-bb::cd::" + id + "::*");
        Vars.deleteTemp("-bb::swing::" + id);
        Vars.deleteTemp("-bb::ladder::" + id);
        Vars.deleteTemp("-bb::parry::" + id);
    }

    public static void bbRemove(String id) {
        Player bot = getBot(id);
        bbClear(id);
        if (isAlive(bot)) {
            bot.setHealth(0);
        }
    }

    private static void bbGive(Player b, ItemStack item) {
        if (item == null) {
            return;
        }
        if (Bliss.canHold(b, item)) {
            b.getInventory().addItem(item.clone());
            return;
        }
        for (int i = 0; i < 36; i++) {
            ItemStack cur = b.getInventory().getItem(i);
            if (cur == null || cur.getType().isAir()) {
                b.getInventory().setItem(i, item.clone());
                return;
            }
        }
        b.getInventory().setItem(8, item.clone());
    }

    private static ItemStack bbFallbackItem(String id) {
        if ("pika".equals(id)) {
            return namedItem(Material.COMMAND_BLOCK, 20,
                    "<##C3001A>&lʜᴇʀᴇᴛɪᴄ",
                    List.of("&7Wielded by <##C3001A>Pika"));
        }
        if ("pinity".equals(id)) {
            return namedItem(Material.COMMAND_BLOCK, 1,
                    "<##FFD773>&lᴀᴜʀᴀᴛᴜѕ ɢᴇᴍ",
                    List.of("&7Wielded by <##FFD773>Pinity"));
        }
        if ("wyll".equals(id)) {
            return namedItem(Material.MACE, null,
                    "<##3FA9FF>&lᴍᴇɢᴀ ᴍᴀᴄᴇ", List.of());
        }
        if ("nemvevo".equals(id)) {
            return namedItem(Material.DIAMOND_SWORD, null,
                    "<##F6A8FF>&lᴘʀɪsᴍᴀᴛɪᴄ ᴇᴅɢᴇ", List.of());
        }
        return namedItem(Material.PRISMARINE_SHARD, null,
                "<##FFD700>&lGOLD &fGEM",
                List.of("&f&lTHE PINNACLE OF BLISS", "&f(Awakened)"));
    }

    private static ItemStack namedItem(Material mat, Integer cmd,
                                       String name, List<String> loreLines) {
        ItemStack stack = new ItemStack(mat);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            if (cmd != null) {
                Bliss.setCustomModelData(meta, cmd);
            }
            meta.displayName(Text.mm(name));
            if (!loreLines.isEmpty()) {
                List<Component> lore = new ArrayList<>(loreLines.size());
                for (String line : loreLines) {
                    lore.add(Text.mm(line));
                }
                meta.lore(lore);
            }
            stack.setItemMeta(meta);
        }
        return stack;
    }

    public static boolean bbValid(Player p) {
        if (!isAlive(p) || !p.isOnline()) {
            return false;
        }
        if (bbIsBoss(p)) {
            return false;
        }
        GameMode gm = p.getGameMode();
        return gm != GameMode.CREATIVE && gm != GameMode.SPECTATOR;
    }

    private static void bbFace(Player b, Player t) {
        Location lc = b.getLocation().clone();
        Vector dir = vecBetween(b.getLocation(), t.getLocation());
        if (dir.lengthSquared() > 1e-6) {
            lc.setDirection(dir);
            b.setRotation(lc.getYaw(), lc.getPitch());
        }
    }

    private static boolean bbReady(Player b, String ability) {
        Object k = Vars.getTemp("-bb::cd::" + bbId(b) + "::" + ability);
        if (!(k instanceof Number n)) {
            return true;
        }
        return n.longValue() <= bbNow();
    }

    private static void bbUse(Player b, String ability, double seconds) {
        String id = bbId(b);
        Vars.setTemp("-bb::cd::" + id + "::" + ability,
                bbNow() + (long) (seconds * 1000.0 * CD_SCALE));
        Vars.setTemp("-bb::gcd::" + id,
                bbNow() + (long) (GLOBAL_COOLDOWN_SEC * 1000.0));
    }

    private static void bbHit(Player b, LivingEntity t, double hearts) {
        if (!isAlive(t)) {
            return;
        }
        double amt = hearts * 2.0 * POWER;
        Object mark = Vars.getTemp("-bb::mark::" + t.getUniqueId());
        if (mark instanceof Number n && n.longValue() > bbNow()) {
            amt *= 1.5;
        }
        t.setNoDamageTicks(0);
        if (isAlive(b)) {
            t.damage(amt, b);
        } else {
            t.damage(amt);
        }
    }

    private static List<Player> bbEnemies(Location l, double r) {
        List<Player> out = new ArrayList<>();
        if (l == null || l.getWorld() == null) {
            return out;
        }
        double r2 = r * r;
        for (Player p : l.getWorld().getPlayers()) {
            if (bbValid(p) && p.getLocation().distanceSquared(l) <= r2) {
                out.add(p);
            }
        }
        return out;
    }

    private static void bbTell(Player b, Player t, String hex, String txt) {
        String name = cfgDisplay(bbId(b));
        Text.send(t, hex + "🔮 " + name + " <##B8FFFB>" + txt);
    }

    private static ItemDisplay bbDisp(Location l, int cmd, double scale) {
        ItemStack stack = new ItemStack(Material.COMMAND_BLOCK);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            Bliss.setCustomModelData(meta, cmd);
            stack.setItemMeta(meta);
        }
        float s = (float) scale;
        return l.getWorld().spawn(l, ItemDisplay.class, e -> {
            e.setPersistent(false);
            e.setItemStack(stack);
            e.setBillboard(Display.Billboard.FIXED);
            e.setTransformation(scaleTransform(s, s, s));
            e.setTeleportDuration(1);
            e.setBrightness(new Display.Brightness(15, 15));
            e.addScoreboardTag("bbfx");
        });
    }

    private static Transformation scaleTransform(float sx, float sy, float sz) {
        return new Transformation(
                new Vector3f(0f, 0f, 0f),
                new Quaternionf(),
                new Vector3f(sx, sy, sz),
                new Quaternionf());
    }

    private static void bbKill(Entity e) {
        if (e != null && !e.isDead()) {
            e.remove();
        }
    }

    // ------------------------------------------------------------------
    // Spawning
    // ------------------------------------------------------------------

    public void bbSpawn(String id, Location spot, Player p) {
        Vars.setTemp("-bb::spawning", true);
        double x = spot.getX();
        double y = spot.getY();
        double z = spot.getZ();
        String disp = cfgDisplay(id);

        playSound(spot, "block.respawn_anchor.charge", 1f, 0.8f);
        runLoop(14, 1L, (step, done) -> {
            double r = 1.6 - (step * 0.1);
            Location base = spot.clone().add(0, 0.1, 0);
            for (int i = 1; i <= 20; i++) {
                Vector v = SpeedGemFeature.sphericalV(r, i * 18.0, 0);
                drawDust(base.clone().add(v), Color.fromRGB(255, 215, 115),
                        1.4f, 1, 0, 0, 0);
            }
        }, () -> {
            Set<UUID> before = new HashSet<>();
            for (Player pl : Bukkit.getOnlinePlayers()) {
                before.add(pl.getUniqueId());
            }
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(),
                    "vexbot spawn " + x + " " + y + " " + z);
            pollForBot(id, spot, p, disp, before, 1);
        });
    }

    private void pollForBot(String id, Location spot, Player summoner,
                            String disp, Set<UUID> before, int attempt) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            Player bot = bbFind(id);
            if (bot == null) {
                for (Player pl : Bukkit.getOnlinePlayers()) {
                    if (!before.contains(pl.getUniqueId()) && !bbIsBoss(pl)) {
                        bot = pl;
                        break;
                    }
                }
            }
            if (bot != null) {
                Vars.deleteTemp("-bb::spawning");
                finishSpawn(id, spot, disp, bot);
            } else if (attempt < 20) {
                pollForBot(id, spot, summoner, disp, before, attempt + 1);
            } else {
                Vars.deleteTemp("-bb::spawning");
                Text.send(summoner, PREFIX + "&c" + disp
                        + " &cdidn't show up. Check &fspawn-command "
                        + "&cin bossbots.sk.");
            }
        }, 2L);
    }

    private void finishSpawn(String id, Location spot, String disp,
                             Player bot) {
        String bn = bot.getName();
        String kit = Vars.getTempString("-bb::cfg::" + id + "::kit", "newyay");
        Vars.setTemp("-bb::bot::" + id, bot);
        Vars.setTemp("-bb::of::" + bot.getUniqueId(), id);
        bot.teleport(spot);
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(),
                "playerkits give " + kit + " " + bn);
        Component dispComp = Text.mm(disp);
        bot.displayName(dispComp);
        bot.playerListName(dispComp);

        if (spot.getWorld() != null) {
            spot.getWorld().strikeLightningEffect(spot);
            playSound(spot, "entity.wither.spawn", 0.6f, 1.4f);
            spot.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING,
                    spot.clone().add(0, 1, 0), 25, 0.4, 0.8, 0.4, 0.3,
                    null, true);
        }

        TextDisplay td = bot.getWorld().spawn(
                bot.getLocation().clone().add(0, 2.35, 0),
                TextDisplay.class, e -> {
                    e.setBillboard(Display.Billboard.CENTER);
                    e.setShadowed(true);
                    e.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
                    e.setTeleportDuration(2);
                    e.text(dispComp);
                    e.addScoreboardTag("bbfx");
                });
        Vars.setTemp("-bb::tag::" + id, td);

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!isAlive(bot)) {
                return;
            }
            ItemStack chest = bot.getInventory().getChestplate();
            if (chest == null || chest.getType().isAir()) {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(),
                        "playerkits give " + kit + " " + bn);
                Bukkit.getScheduler().runTaskLater(plugin,
                        () -> equipAndAnnounce(id, spot, disp, bot), 10L);
            } else {
                equipAndAnnounce(id, spot, disp, bot);
            }
        }, 10L);
    }

    private void equipAndAnnounce(String id, Location spot, String disp,
                                  Player bot) {
        if (!isAlive(bot)) {
            return;
        }
        ItemStack saved = Vars.getItem("bb::item::" + id);
        bbGive(bot, saved != null ? saved : bbFallbackItem(id));
        if ("puppy".equals(id)) {
            ItemStack item2 = Vars.getItem("bb::item::puppy2");
            if (item2 != null) {
                bbGive(bot, item2);
            }
        }
        bot.addPotionEffect(new PotionEffect(
                PotionEffectType.RESISTANCE, 60, 0));
        Component msg = Text.mm(PREFIX + disp + " &fhas awakened at &e"
                + Math.round(spot.getX()) + ", " + Math.round(spot.getY())
                + ", " + Math.round(spot.getZ()) + "&f!");
        Bukkit.broadcast(msg);
    }

    // ------------------------------------------------------------------
    // AI loops
    // ------------------------------------------------------------------

    private void everyTwoTicks() {
        for (String id : bossIds()) {
            Player b = getBot(id);
            if (b != null && isAlive(b) && b.isOnline()) {
                Object tagObj = Vars.getTemp("-bb::tag::" + id);
                if (tagObj instanceof Entity tag && !tag.isDead()) {
                    tag.teleport(b.getLocation().clone().add(0, 2.35, 0));
                }
                if (SKRIPT_PVP) {
                    bbMelee(id, b);
                }
            }
        }
    }

    private void everyTenTicks() {
        for (String id : bossIds()) {
            Player b = getBot(id);
            if (b != null && isAlive(b) && b.isOnline()) {
                Object tagObj = Vars.getTemp("-bb::tag::" + id);
                if (tagObj instanceof TextDisplay td && !td.isDead()) {
                    td.text(Text.mm(cfgDisplay(id) + "\n&c❤ &f"
                            + Math.round(b.getHealth())));
                }
                Vars.setTemp("-bb::target::" + id, bbTarget(b));
                bbPassives(id, b);
                bbThink(id, b);
            }
        }
    }

    private static Player bbTarget(Player b) {
        double best = AGGRO_RANGE + 1.0;
        Player target = null;
        for (Player p : b.getWorld().getPlayers()) {
            if (!bbValid(p)) {
                continue;
            }
            double dd = b.getLocation().distance(p.getLocation());
            if (dd <= AGGRO_RANGE && dd < best) {
                best = dd;
                target = p;
            }
        }
        return target;
    }

    private static void bbMelee(String id, Player b) {
        Object tObj = Vars.getTemp("-bb::target::" + id);
        if (!(tObj instanceof Player t) || !bbValid(t)) {
            return;
        }
        if (!t.getWorld().equals(b.getWorld())) {
            return;
        }
        double d = b.getLocation().distance(t.getLocation());
        if (d > AGGRO_RANGE) {
            return;
        }
        bbFace(b, t);
        if (d <= HIT_RANGE) {
            Object swObj = Vars.getTemp("-bb::swing::" + id);
            long sw = swObj instanceof Number n ? n.longValue() : 0L;
            if (sw <= bbNow()) {
                Vars.setTemp("-bb::swing::" + id, bbNow() + HIT_DELAY_MS);
                b.swingMainHand();
                b.attack(t);
            }
        } else {
            Vector v = vecBetween(b.getLocation(), t.getLocation());
            v.setY(0);
            if (v.length() > 0.1) {
                v.normalize().multiply(CHASE_SPEED);
                Vector old = b.getVelocity();
                if (Bliss.isOnGround(b)) {
                    Location ahead = b.getLocation().clone()
                            .add(0, 0.5, 0).add(v);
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

    private static void bbPassives(String id, Player b) {
        if (bbHas(id, "gems")) {
            b.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 40, 0));
            b.addPotionEffect(new PotionEffect(
                    PotionEffectType.FIRE_RESISTANCE, 40, 0));
            b.addPotionEffect(new PotionEffect(
                    PotionEffectType.JUMP_BOOST, 40, 0));
        }
        if (bbHas(id, "heretic")) {
            b.addPotionEffect(new PotionEffect(
                    PotionEffectType.STRENGTH, 40, 0));
        }
        if (bbHas(id, "auratus")) {
            b.addPotionEffect(new PotionEffect(PotionEffectType.HASTE, 40, 1));
            b.removePotionEffect(PotionEffectType.WITHER);
            b.removePotionEffect(PotionEffectType.WEAKNESS);
        }
        if (bbHas(id, "gold") && b.getHealth() < 10.0) { // < 5 hearts
            b.addPotionEffect(new PotionEffect(
                    PotionEffectType.REGENERATION, 40, 1));
        }
        if (bbHas(id, "astra")) {
            b.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 40, 0));
            b.addPotionEffect(new PotionEffect(
                    PotionEffectType.JUMP_BOOST, 40, 0));
        }
    }

    private void bbThink(String id, Player b) {
        Object tObj = Vars.getTemp("-bb::target::" + id);
        if (!(tObj instanceof Player t) || !bbValid(t)
                || !t.getWorld().equals(b.getWorld())) {
            return;
        }
        Object gcdObj = Vars.getTemp("-bb::gcd::" + id);
        if (gcdObj instanceof Number n && n.longValue() > bbNow()) {
            return;
        }
        if (ThreadLocalRandom.current().nextDouble(0.0, 100.0) > ABILITY_CHANCE) {
            return;
        }
        double d = b.getLocation().distance(t.getLocation());
        List<String> c = new ArrayList<>();

        if (bbHas(id, "gems")) {
            if (d <= 4) {
                c.add("bash");
                c.add("blur");
            }
            if (d <= 5) {
                c.addAll(Arrays.asList("kinetic", "crisp", "frailer", "nullify"));
            }
            if (d <= 6) {
                c.addAll(Arrays.asList(
                        "drain", "heartlock", "lock", "unlucky", "void"));
            }
            if (d <= 8) {
                c.addAll(Arrays.asList("meteor", "ground", "chad"));
            }
            if (d <= 16) {
                c.add("daggers");
            }
            if (d <= 22) {
                c.add("beam");
            }
            if (d >= 5) {
                if (d <= 20) {
                    c.add("thunder");
                }
                if (d <= 28) {
                    c.add("fireball");
                }
            }
            if (d >= 6 && d <= 18) {
                c.add("dash");
            }
            if (b.getHealth() < 12.0) { // < 6 hearts
                c.add("vortex");
            }
        }
        if (bbHas(id, "gold")) {
            if (d <= 8) {
                c.add("wrath");
            }
            if (d <= 10) {
                c.add("snap");
                c.add("viola");
            }
            if (d <= 12) {
                c.add("drill");
            }
            if (d <= 15) {
                c.add("mark");
            }
            if (d <= 20) {
                c.add("ladder");
            }
            if (d <= 25) {
                c.add("rayler");
            }
            if (d >= 5 && d <= 20) {
                c.add("blitz");
            }
        }
        if (bbHas(id, "heretic")) {
            if (d <= 5) {
                c.add("bloodslash");
            }
            if (d <= 12) {
                c.add("bloodlink");
            }
            if (d <= 18) {
                c.add("needles");
            }
            if (d <= 20) {
                c.add("buzzsaw");
            }
            if (d >= 4 && d <= 22) {
                c.add("bloodbomb");
            }
            if (b.getHealth() < 14.0) { // < 7 hearts
                c.add("fountain");
            }
        }
        if (bbHas(id, "auratus")) {
            if (d >= 5 && d <= 22) {
                c.add("chainpull");
            }
            if (d >= 2 && d <= 18) {
                c.add("chainslam");
            }
            if (d <= 5) {
                c.add("parry");
            }
        }
        if (bbHas(id, "astra")) {
            if (d <= 6) {
                c.add("void");
            }
            if (d <= 16) {
                c.add("daggers");
            }
        }

        List<String> ready = new ArrayList<>();
        for (String a : c) {
            if (bbReady(b, a)) {
                ready.add(a);
            }
        }
        if (ready.isEmpty()) {
            return;
        }
        String pick = ready.get(ThreadLocalRandom.current().nextInt(ready.size()));
        bbCast(b, t, pick);
    }

    private void bbCast(Player b, Player t, String a) {
        switch (a) {
            case "fireball" -> { bbUse(b, "fireball", 14); bbFireball(b, t); }
            case "meteor" -> { bbUse(b, "meteor", 40); bbMeteor(b, t); }
            case "crisp" -> { bbUse(b, "crisp", 35); bbCrisp(b); }
            case "beam" -> { bbUse(b, "beam", 18); bbBeam(b, t); }
            case "kinetic" -> { bbUse(b, "kinetic", 25); bbKinetic(b); }
            case "ground" -> { bbUse(b, "ground", 30); bbGrounded(b, t); }
            case "drain" -> { bbUse(b, "drain", 25); bbDrain(b, t); }
            case "vortex" -> { bbUse(b, "vortex", 45); bbVortex(b); }
            case "heartlock" -> { bbUse(b, "heartlock", 50); bbHeartLock(b, t); }
            case "dash" -> { bbUse(b, "dash", 10); bbDash(b, t); }
            case "bash" -> { bbUse(b, "bash", 30); bbBash(b, t); }
            case "thunder" -> { bbUse(b, "thunder", 20); bbThunder(b, t); }
            case "blur" -> { bbUse(b, "blur", 28); bbBlur(b, t); }
            case "frailer" -> { bbUse(b, "frailer", 30); bbFrailer(b, t); }
            case "nullify" -> { bbUse(b, "nullify", 45); bbNullify(b); }
            case "chad" -> { bbUse(b, "chad", 40); bbChad(b); }
            case "lock" -> {
                ItemStack tool = t.getInventory().getItemInMainHand();
                if (tool == null || tool.getType().isAir()) {
                    return;
                }
                bbUse(b, "lock", 40);
                bbItemLock(b, t);
            }
            case "unlucky" -> { bbUse(b, "unlucky", 35); bbUnlucky(b, t); }
            case "daggers" -> { bbUse(b, "daggers", 20); bbDaggers(b, t); }
            case "void" -> { bbUse(b, "void", 40); bbVoid(b); }
            case "wrath" -> { bbUse(b, "wrath", 60); bbWrath(b); }
            case "snap" -> { bbUse(b, "snap", 22); bbSnap(b, t); }
            case "drill" -> { bbUse(b, "drill", 25); bbDrill(b, t); }
            case "ladder" -> { bbUse(b, "ladder", 30); bbLadder(b, t); }
            case "blitz" -> { bbUse(b, "blitz", 30); bbBlitz(b, t); }
            case "rayler" -> { bbUse(b, "rayler", 24); bbRayler(b, t); }
            case "viola" -> { bbUse(b, "viola", 28); bbViola(b, t); }
            case "mark" -> { bbUse(b, "mark", 45); bbMark(b, t); }
            case "buzzsaw" -> { bbUse(b, "buzzsaw", 12); bbBuzzsaw(b, t); }
            case "needles" -> { bbUse(b, "needles", 15); bbNeedles(b, t); }
            case "bloodbomb" -> { bbUse(b, "bloodbomb", 20); bbBloodBomb(b, t); }
            case "bloodslash" -> { bbUse(b, "bloodslash", 8); bbBloodSlash(b, t); }
            case "bloodlink" -> { bbUse(b, "bloodlink", 30); bbBloodLink(b, t); }
            case "fountain" -> { bbUse(b, "fountain", 40); bbFountain(b); }
            case "chainpull" -> { bbUse(b, "chainpull", 8); bbChainPull(b, t); }
            case "chainslam" -> { bbUse(b, "chainslam", 14); bbChainSlam(b, t); }
            case "parry" -> { bbUse(b, "parry", 18); bbParry(b, t); }
            default -> { }
        }
    }

    // ------------------------------------------------------------------
    // Event listener
    // ------------------------------------------------------------------

    private final class BossListener implements Listener {

        @EventHandler
        public void onDeath(PlayerDeathEvent event) {
            Player victim = event.getEntity();
            String id = bbId(victim);
            if (id.isEmpty()) {
                return;
            }
            Location l = victim.getLocation();
            l.getWorld().strikeLightningEffect(l);
            playSound(l, "entity.wither.death", 0.6f, 1.3f);
            Player killer = victim.getKiller();
            if (killer != null) {
                Bukkit.broadcast(Text.mm(PREFIX + cfgDisplay(id)
                        + " &fwas slain by &e" + killer.getName() + "&f!"));
            } else {
                Bukkit.broadcast(Text.mm(PREFIX + cfgDisplay(id)
                        + " &fhas fallen!"));
            }
            bbClear(id);
        }

        @EventHandler
        public void onQuit(PlayerQuitEvent event) {
            String id = bbId(event.getPlayer());
            if (!id.isEmpty()) {
                bbClear(id);
            }
        }

        @EventHandler
        public void onDamage(EntityDamageEvent event) {
            Entity victim = event.getEntity();
            Entity attacker = event instanceof EntityDamageByEntityEvent ebe
                    ? ebe.getDamager() : null;
            String vid = bbId(victim);
            String aid = bbId(attacker);

            if (!vid.isEmpty()) {
                if (!aid.isEmpty()) {
                    event.setCancelled(true);
                    return;
                }
                Object parryObj = Vars.getTemp("-bb::parry::" + vid);
                if (parryObj instanceof Number n && n.longValue() > bbNow()
                        && attacker instanceof LivingEntity livingAttacker) {
                    event.setCancelled(true);
                    Vars.deleteTemp("-bb::parry::" + vid);
                    double amt = event.getDamage() / 2.5;
                    livingAttacker.damage(amt);
                    Location vl = victim.getLocation();
                    playSound(vl, "item.shield.block", 1.2f, 0.8f);
                    playSound(vl, "block.anvil.land", 0.7f, 1.6f);
                    playSound(vl, "bliss.lowpitch", 1f, 1f);
                    vl.getWorld().spawnParticle(Particle.FLASH,
                            vl.clone().add(0, 1, 0), 1, 0, 0, 0, 0,
                            Color.fromRGB(255, 255, 255), true);
                    if (attacker instanceof Player ap) {
                        ap.sendActionBar(Text.mm("<##FFD773>&l🛡 ᴘᴀʀʀɪᴇᴅ"));
                    }
                    return;
                }
                if (event.getCause() == EntityDamageEvent.DamageCause.FALL) {
                    if (Vars.isTempSet("-bb::ladder::" + vid)) {
                        event.setCancelled(true);
                        return;
                    }
                    if (bbHas(vid, "auratus")) {
                        event.setDamage(event.getDamage() / 6.0);
                    }
                }
                if (bbHas(vid, "gold") && attacker instanceof Player ap) {
                    if (ThreadLocalRandom.current().nextInt(100) < 12) {
                        event.setCancelled(true);
                        victim.getWorld().spawnParticle(Particle.END_ROD,
                                victim.getLocation().clone().add(0, 1, 0),
                                20, 0.3, 0.6, 0.3, 0.05, null, true);
                        ap.sendActionBar(Text.mm("<##FFD700>&o✦ "
                                + cfgDisplay(vid)
                                + " <##FFD700>&oforesaw your hit"));
                        return;
                    }
                }
            }

            if (!aid.isEmpty() && attacker instanceof LivingEntity bossAttacker) {
                if (bbHas(aid, "heretic")) {
                    healEntity(bossAttacker, 1.0); // 0.5 hearts
                    if (ThreadLocalRandom.current().nextInt(100) < 20
                            && victim instanceof LivingEntity lv) {
                        lv.addPotionEffect(new PotionEffect(
                                PotionEffectType.WITHER, 60, 0));
                        drawDust(lv.getLocation().clone().add(0, 1, 0),
                                Color.fromRGB(160, 0, 20), 1.4f,
                                15, 0.3, 0.5, 0.3);
                    }
                }
                if (bbHas(aid, "gold")) {
                    healEntity(bossAttacker, 1.0); // 0.5 hearts
                    if (ThreadLocalRandom.current().nextInt(100) < 20
                            && victim instanceof LivingEntity lv) {
                        lv.addPotionEffect(new PotionEffect(
                                PotionEffectType.SLOWNESS, 40, 1));
                        drawDust(lv.getLocation().clone().add(0, 1, 0),
                                Color.fromRGB(255, 215, 0), 1.5f,
                                20, 0.3, 0.6, 0.3);
                    }
                }
                if (bbHas(aid, "gems")
                        && ThreadLocalRandom.current().nextInt(100) < 15) {
                    victim.setFireTicks(Math.max(victim.getFireTicks(), 60));
                }
                Object mark = Vars.getTemp("-bb::mark::" + victim.getUniqueId());
                if (mark instanceof Number n && n.longValue() > bbNow()) {
                    event.setDamage(event.getDamage() * 1.5);
                }
            }

            if (attacker instanceof Player ap) {
                UUID aUuid = ap.getUniqueId();
                Object unl = Vars.getTemp("-bb::unlucky::" + aUuid);
                if (unl instanceof Number n && n.longValue() > bbNow()
                        && ThreadLocalRandom.current().nextInt(100) < 30) {
                    event.setCancelled(true);
                    ap.sendActionBar(Text.mm("<##0EC912>&l🍀 ᴍɪss &7"
                            + "Unfortunate made your hit slip"));
                    return;
                }
                if (isToolLocked(ap)) {
                    event.setCancelled(true);
                    ap.sendActionBar(Text.mm("<##0EC912>&l🔒 &7Your item "
                            + "is locked by &aItem Lock"));
                }
            }
        }

        @EventHandler
        public void onRightClick(PlayerInteractEvent event) {
            if (event.getHand() != EquipmentSlot.HAND) {
                return;
            }
            Action a = event.getAction();
            if (a != Action.RIGHT_CLICK_AIR && a != Action.RIGHT_CLICK_BLOCK) {
                return;
            }
            Player player = event.getPlayer();
            if (isToolLocked(player)) {
                event.setCancelled(true);
                player.sendActionBar(Text.mm("<##0EC912>&l🔒 &7Your item "
                        + "is locked by &aItem Lock"));
            }
        }

        @EventHandler
        public void onConsume(PlayerItemConsumeEvent event) {
            Player player = event.getPlayer();
            if (isToolLocked(player)) {
                event.setCancelled(true);
                player.sendActionBar(Text.mm("<##0EC912>&l🔒 &7Your item "
                        + "is locked by &aItem Lock"));
            }
        }

        @EventHandler
        public void onHeal(EntityRegainHealthEvent event) {
            Object lock = Vars.getTemp(
                    "-bb::heartlock::" + event.getEntity().getUniqueId());
            if (lock instanceof Number n && n.longValue() > bbNow()) {
                event.setCancelled(true);
            }
        }

        @EventHandler
        public void onProjectileHit(ProjectileHitEvent event) {
            Projectile proj = event.getEntity();
            String id = proj.getUniqueId().toString();
            Object kindObj = Vars.getTemp("-bb::proj::" + id);
            if (!(kindObj instanceof String kind)) {
                return;
            }
            Object ownerObj = Vars.getTemp("-bb::projowner::" + id);
            Player b = ownerObj instanceof Player p ? p : null;
            Location l = proj.getLocation().clone();
            Vars.deleteTemp("-bb::proj::" + id);
            Vars.deleteTemp("-bb::projowner::" + id);
            if ("fireball".equals(kind)) {
                bbBoom(b, l, 3.5, 2.5, true);
            } else {
                bbBoom(b, l, 2.0, 1.0, false);
            }
        }

        private boolean isToolLocked(Player p) {
            UUID uuid = p.getUniqueId();
            Object until = Vars.getTemp("-bb::lockuntil::" + uuid);
            if (!(until instanceof Number n) || n.longValue() <= bbNow()) {
                return false;
            }
            Object locked = Vars.getTemp("-bb::locktype::" + uuid);
            Material held = p.getInventory().getItemInMainHand().getType();
            return locked != null && locked.equals(held);
        }
    }

    // ==================================================================
    // HERETIC ABILITIES
    // ==================================================================

    private void bbBuzzsaw(Player b, Player t) {
        bbPopup(b, "<##C3001A>&l⚙ ʙᴜᴢᴢsᴀᴡ");
        bbTell(b, t, "<##C3001A>", "sent a <##C3001A>Buzzsaw <##B8FFFB>after you");
        Location start = b.getLocation().clone().add(0, 1.2, 0);
        start.setYaw(0f);
        start.setPitch(0f);
        ItemDisplay saw = bbDisp(start, 22, 1.6);
        playSound(start, "bliss:heretic.buzzsaw", 1.4f, 1f);

        final Location[] p = {start};
        final float[] spin = {0f};
        final boolean[] back = {false};
        runLoop(50, 1L, (step, done) -> {
            if (!isAlive(b)) {
                done.run();
                return;
            }
            Location goal;
            if (!back[0]) {
                if (!bbValid(t)) {
                    back[0] = true;
                    goal = b.getLocation().clone().add(0, 1.2, 0);
                } else {
                    goal = t.getLocation().clone().add(0, 1, 0);
                }
            } else {
                goal = b.getLocation().clone().add(0, 1.2, 0);
            }
            if (!p[0].getWorld().equals(goal.getWorld())) {
                done.run();
                return;
            }
            Vector v = vecBetween(p[0], goal);
            double len = v.length();
            if (back[0] && len < 1.0) {
                done.run();
                return;
            }
            if (len > 0.05) {
                v.normalize().multiply(Math.min(0.9, len));
                p[0] = p[0].clone().add(v);
            }
            if (p[0].getBlock().getType().isSolid()) {
                back[0] = true;
            }
            spin[0] += 40f;
            p[0].setYaw(spin[0]);
            saw.teleport(p[0]);
            drawDust(p[0], Color.fromRGB(160, 0, 20), 1.2f, 3, 0.3, 0.1, 0.3);
            p[0].getWorld().spawnParticle(Particle.CRIT, p[0], 1,
                    0.3, 0.1, 0.3, 0.1, null, true);
            if (step % 3 == 0) {
                for (Player enemy : bbEnemies(p[0], 1.6)) {
                    bbHit(b, enemy, 1.0);
                    enemy.addPotionEffect(new PotionEffect(
                            PotionEffectType.WITHER, 40, 0));
                    back[0] = true;
                }
            }
            if (step % 8 == 0) {
                playSound(p[0], "bliss:heretic.buzzsaw", 0.8f, 1.2f);
            }
        }, () -> bbKill(saw));
    }

    private void bbNeedles(Player b, Player t) {
        bbPopup(b, "<##C3001A>&l🩸 ʙʟᴏᴏᴅ ɴᴇᴇᴅʟᴇs");
        bbTell(b, t, "<##C3001A>", "is firing <##C3001A>Blood Needles");
        playSound(b.getLocation(), "blood_needle_manifest", 1.2f, 1f);
        float yaw = b.getLocation().getYaw();
        List<ItemDisplay> needles = new ArrayList<>(5);
        for (int i = 1; i <= 5; i++) {
            Vector v = SpeedGemFeature.sphericalV(
                    1.3, yaw + 90.0 + ((i - 3) * 28.0), 0);
            Location np = b.getLocation().clone().add(0, 2.3, 0).add(v);
            needles.add(bbDisp(np, 7 + i, 1.0));
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            runLoop(5, 3L, (step, done) -> {
                ItemDisplay e = needles.get(step - 1);
                if (isAlive(b)) {
                    bbNeedleFly(b, t, e);
                    playSound(b.getLocation(), "entity.arrow.shoot", 1f, 1.6f);
                } else {
                    bbKill(e);
                }
            }, null);
        }, 10L);
    }

    private void bbNeedleFly(Player b, Player t, Entity e) {
        runLoop(30, 1L, (step, done) -> {
            if (!bbValid(t) || e.isDead()) {
                done.run();
                return;
            }
            Location pos = t.getLocation().clone().add(0, 1.1, 0);
            Location cur = e.getLocation().clone();
            if (!cur.getWorld().equals(pos.getWorld())) {
                done.run();
                return;
            }
            Vector v = vecBetween(cur, pos);
            if (v.length() < 1.0) {
                bbHit(b, t, 1.0);
                t.addPotionEffect(new PotionEffect(
                        PotionEffectType.WITHER, 60, 0));
                drawDust(pos, Color.fromRGB(160, 0, 20), 1.4f,
                        12, 0.2, 0.3, 0.2);
                playSound(pos, "blood_bomb_impact", 0.6f, 1.6f);
                done.run();
                return;
            }
            v.normalize().multiply(1.1);
            Location next = cur.add(v);
            next.setDirection(v);
            e.teleport(next);
            drawDust(next, Color.fromRGB(120, 0, 15), 1.0f, 1, 0, 0, 0);
        }, () -> bbKill(e));
    }

    private void bbBloodBomb(Player b, Player t) {
        bbPopup(b, "<##C3001A>&l💣 ʙʟᴏᴏᴅ ʙᴏᴍʙ");
        bbTell(b, t, "<##C3001A>", "threw a <##C3001A>Blood Bomb");
        playSound(b.getLocation(), "blood_bomb", 1.2f, 1f);
        Location from = b.getLocation().clone().add(0, 2, 0);
        Location to = t.getLocation().clone();
        ItemDisplay bomb = bbDisp(from, 13, 1.4);
        Vector delta = vecBetween(from, to);

        runLoop(16, 1L, (step, done) -> {
            double f = step / 16.0;
            Location p = from.clone().add(delta.clone().multiply(f));
            p.add(0, Math.sin(Math.toRadians(f * 180.0)) * 4.0, 0);
            bomb.teleport(p);
            drawDust(p, Color.fromRGB(160, 0, 20), 1.2f, 2, 0, 0, 0);
        }, () -> {
            bbKill(bomb);
            ItemDisplay flash = bbDisp(to.clone().add(0, 0.5, 0), 14, 2.0);
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                bbKill(flash);
                playSound(to, "blood_bomb_impact", 1.6f, 0.9f);
                playSound(to, "entity.generic.explode", 1f, 1.4f);
                drawDust(to.clone().add(0, 0.5, 0), Color.fromRGB(160, 0, 20),
                        2.0f, 60, 1.5, 0.8, 1.5);
                bbRing(to.clone().add(0, 0.2, 0), 4.0,
                        Color.fromRGB(160, 0, 20), 1.8f, 40);
                for (Player enemy : bbEnemies(to, 4.0)) {
                    bbHit(b, enemy, 3.0);
                    enemy.addPotionEffect(new PotionEffect(
                            PotionEffectType.WITHER, 80, 0));
                    bbPush(to, enemy, 0.8, 0.5);
                }
            }, 4L);
        });
    }

    private void bbBloodSlash(Player b, Player t) {
        bbPopup(b, "<##C3001A>&l🗡 ʙʟᴏᴏᴅ sʟᴀsʜ");
        bbFace(b, t);
        Vector dir = vecBetween(b.getLocation(), t.getLocation());
        dir.setY(0);
        if (dir.length() < 0.1) {
            dir = new Vector(1, 0, 0);
        }
        dir.normalize();
        Location at = b.getLocation().clone().add(0, 1.2, 0)
                .add(dir.clone().multiply(1.6));
        at.setDirection(dir);
        playSound(at, "blood_slash", 1.4f, 1f);
        ItemDisplay s = bbDisp(at, 15, 3.0);
        b.swingMainHand();
        final Vector slashDir = dir;

        runLoop(5, 2L, (step, done) -> {
            ItemStack frame = new ItemStack(Material.COMMAND_BLOCK);
            ItemMeta meta = frame.getItemMeta();
            if (meta != null) {
                Bliss.setCustomModelData(meta, 14 + step);
                frame.setItemMeta(meta);
            }
            s.setItemStack(frame);
            if (step == 2) {
                for (Player enemy : bbEnemies(b.getLocation(), 4.5)) {
                    Vector to = vecBetween(b.getLocation(), enemy.getLocation());
                    to.setY(0);
                    if (to.length() > 0.1) {
                        to.normalize();
                        if (to.dot(slashDir) > 0.2) {
                            bbHit(b, enemy, 2.5);
                            drawDust(enemy.getLocation().clone().add(0, 1, 0),
                                    Color.fromRGB(160, 0, 20), 1.4f,
                                    15, 0.3, 0.5, 0.3);
                        }
                    }
                }
            }
        }, () -> bbKill(s));
    }

    private void bbBloodLink(Player b, Player t) {
        bbPopup(b, "<##C3001A>&l⛓ ʙʟᴏᴏᴅ ʟɪɴᴋ");
        bbTell(b, t, "<##C3001A>", "<##C3001A>Blood Linked <##B8FFFB>you");
        playSound(b.getLocation(), "blood_manipulation", 1.2f, 1f);
        runLoop(30, 4L, (step, done) -> {
            if (!isAlive(b) || !bbValid(t)
                    || !b.getWorld().equals(t.getWorld())
                    || b.getLocation().distance(t.getLocation()) > 20.0) {
                done.run();
                return;
            }
            bbLine(b.getLocation().clone().add(0, 1.2, 0),
                    t.getLocation().clone().add(0, 1.2, 0),
                    Color.fromRGB(160, 0, 20), 1.1f, 0.4);
            if (step % 5 == 0) {
                bbHit(b, t, 0.75);
                healEntity(b, 1.5); // 0.75 hearts
                playSound(t.getLocation(),
                        "entity.player.hurt_sweet_berry_bush", 0.6f, 0.6f);
            }
        }, null);
    }

    private void bbFountain(Player b) {
        bbPopup(b, "<##C3001A>&l⛲ ʙʟᴏᴏᴅ ғᴏᴜɴᴛᴀɪɴ");
        playSound(b.getLocation(), "blood_manipulation", 1.4f, 0.7f);
        Location l = b.getLocation().clone();
        runLoop(25, 4L, (step, done) -> {
            if (!isAlive(b)) {
                done.run();
                return;
            }
            ThreadLocalRandom rng = ThreadLocalRandom.current();
            for (int i = 0; i < 6; i++) {
                Vector v = SpeedGemFeature.sphericalV(
                        rng.nextDouble(0.0, 1.2), rng.nextDouble(0.0, 360.0), 0);
                Location pt = l.clone().add(v)
                        .add(0, rng.nextDouble(0.0, 3.0), 0);
                drawDust(pt, Color.fromRGB(160, 0, 20), 1.6f, 1, 0, 0, 0);
            }
            if (step % 5 == 0) {
                healEntity(b, 3.0); // 1.5 hearts
                for (Player enemy : bbEnemies(l, 4.0)) {
                    bbHit(b, enemy, 1.0);
                }
            }
        }, null);
    }

    // ==================================================================
    // AURATUS ABILITIES
    // ==================================================================

    private static void bbRope(Location a, Location z) {
        bbLine(a, z, Color.fromRGB(255, 214, 80), 1.0f, 0.35);
    }

    private void bbChainPull(Player b, Player t) {
        bbPopup(b, "<##FFD773>&l⛓ ᴄʜᴀɪɴ");
        playSound(b.getLocation(), "bliss.auratuschain", 1f, 1f);
        Location start = b.getLocation().clone().add(0, 1.4, 0);
        ItemDisplay hook = bbDisp(start, 2, 1.28);
        final Location[] p = {start};
        final boolean[] hit = {false};

        runLoop(20, 1L, (step, done) -> {
            if (!isAlive(b) || !bbValid(t)
                    || !b.getWorld().equals(t.getWorld())) {
                done.run();
                return;
            }
            Location from = b.getLocation().clone().add(0, 1.4, 0);
            Location goal = t.getLocation().clone().add(0, 1, 0);
            Vector v = vecBetween(p[0], goal);
            if (v.length() < 1.6) {
                hit[0] = true;
                done.run();
                return;
            }
            v.normalize().multiply(1.8);
            p[0] = p[0].clone().add(v);
            if (p[0].getBlock().getType().isSolid()) {
                done.run();
                return;
            }
            p[0].setDirection(v);
            hook.teleport(p[0]);
            bbRope(from, p[0]);
        }, () -> {
            if (hit[0]) {
                playSound(t.getLocation(), "block.chain.hit", 1f, 1f);
                bbHit(b, t, 2.0);
                bbTell(b, t, "<##FFD773>", "chained you in!");
                runLoop(16, 1L, (step, done) -> {
                    if (!isAlive(b) || !bbValid(t)
                            || !b.getWorld().equals(t.getWorld())) {
                        done.run();
                        return;
                    }
                    double gap = b.getLocation().distance(t.getLocation());
                    if (gap <= 2.5) {
                        t.setVelocity(new Vector(0, 0, 0));
                        done.run();
                        return;
                    }
                    Vector pull = vecBetween(t.getLocation(), b.getLocation());
                    if (pull.lengthSquared() > 1e-6) {
                        pull.normalize().multiply(
                                Math.max(0.4, Math.min(1.8, gap - 2.0)));
                    }
                    if (Bliss.isOnGround(t)) {
                        pull.setY(0.45);
                    }
                    t.setVelocity(pull);
                    t.setFallDistance(0f);
                    Location tp = t.getLocation().clone().add(0, 1, 0);
                    hook.teleport(tp);
                    bbRope(b.getLocation().clone().add(0, 1.4, 0), tp);
                }, () -> bbKill(hook));
            } else {
                playSound(b.getLocation(), "block.chain.break", 0.8f, 1.2f);
                bbKill(hook);
            }
        });
    }

    private void bbChainSlam(Player b, Player t) {
        String id = bbId(b);
        bbPopup(b, "<##FFD773>&l💥 ᴀᴜʀᴀᴛᴜs sʟᴀᴍ");
        bbTell(b, t, "<##FFD773>",
                "is about to <##FFD773>Slam <##B8FFFB>down on you!");
        playSound(b.getLocation(), "bliss.auratuschain", 1f, 0.9f);
        Location anchor = t.getLocation().clone().add(0, 9, 0);
        ItemDisplay hook = bbDisp(
                b.getLocation().clone().add(0, 1.4, 0), 2, 1.28);
        Vars.setTemp("-bb::ladder::" + id, true);

        runLoop(14, 1L, (step, done) -> {
            if (!isAlive(b) || !b.getWorld().equals(anchor.getWorld())) {
                done.run();
                return;
            }
            Vector v = vecBetween(b.getLocation(), anchor);
            double len = v.length();
            if (len < 1.5) {
                done.run();
                return;
            }
            v.normalize().multiply(Math.min(2.2, len));
            b.setVelocity(v);
            hook.teleport(anchor);
            bbRope(b.getLocation().clone().add(0, 1.4, 0), anchor);
        }, () -> {
            bbKill(hook);
            if (!isAlive(b)) {
                Vars.deleteTemp("-bb::ladder::" + id);
                return;
            }
            double peak = b.getLocation().getY();
            b.setVelocity(new Vector(0, -2.6, 0));
            runLoop(40, 1L, (step, done) -> {
                if (!isAlive(b) || Bliss.isOnGround(b)) {
                    done.run();
                    return;
                }
                drawDust(b.getLocation(), Color.fromRGB(255, 210, 70),
                        1.6f, 3, 0.2, 0.3, 0.2);
                b.setVelocity(new Vector(0, -2.6, 0));
            }, () -> Bukkit.getScheduler().runTaskLater(plugin, () -> {
                Vars.deleteTemp("-bb::ladder::" + id);
                if (!isAlive(b)) {
                    return;
                }
                Location loc = b.getLocation().clone();
                double fall = Math.max(0.0, peak - loc.getY());
                double dmg = Math.min(5.0, 2.5 + fall / 6.0);
                playSound(loc, "entity.generic.explode", 1.2f, 0.65f);
                playSound(loc, "bliss.auratusslam", 1.4f, 1f);
                loc.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, loc,
                        80, 1.4, 1.2, 1.4, 0.35, null, true);
                loc.getWorld().spawnParticle(Particle.CRIT, loc,
                        60, 1.4, 1.0, 1.4, 0.55, null, true);
                for (Player enemy : bbEnemies(loc, 7.0)) {
                    bbHit(b, enemy, dmg);
                    bbPush(loc, enemy, 1.6, 0.6);
                    enemy.setCooldown(Material.WIND_CHARGE, 200);
                    bbTell(b, enemy, "<##FFD773>",
                            "<##FFD773>Slammed <##B8FFFB>you");
                }
                ItemDisplay ring = bbDisp(loc.clone().add(0, 0.05, 0), 4, 1.0);
                ring.setTransformation(scaleTransform(1.5f, 0.08f, 1.5f));
                runLoop(10, 1L, (sStep, sDone) -> {
                    float s = (float) (1.5 + (8.0 * (sStep / 10.0)));
                    ring.setTransformation(scaleTransform(s, 0.08f, s));
                }, () -> Bukkit.getScheduler().runTaskLater(plugin,
                        () -> bbKill(ring), 8L));
            }, 1L));
        });
    }

    private void bbParry(Player b, Player t) {
        String id = bbId(b);
        bbPopup(b, "<##FFD773>&l🛡 ᴘᴀʀʀʏ");
        Vars.setTemp("-bb::parry::" + id, bbNow() + 1200L);
        playSound(b.getLocation(), "bliss.lowpitch", 1f, 1f);
        playSound(b.getLocation(), "item.armor.equip_gold", 1f, 0.8f);
        bbFace(b, t);
        Vector dir = vecBetween(b.getLocation(), t.getLocation());
        if (dir.lengthSquared() < 1e-6) {
            dir = new Vector(1, 0, 0);
        }
        dir.normalize();
        Location initAt = b.getLocation().clone().add(0, 0.2, 0)
                .add(dir.clone().multiply(1.2));
        initAt.setDirection(dir);
        ItemDisplay big = bbDisp(initAt, 6, 3.5);
        ItemDisplay small = bbDisp(initAt, 5, 3.2);
        final Vector parryDir = dir;

        runLoop(24, 1L, (step, done) -> {
            if (!isAlive(b)) {
                done.run();
                return;
            }
            if (!Vars.isTempSet("-bb::parry::" + id)) {
                b.getWorld().spawnParticle(Particle.FLASH,
                        b.getLocation().clone().add(0, 1, 0), 1,
                        0, 0, 0, 0, Color.fromRGB(255, 255, 255), true);
                done.run();
                return;
            }
            Location at = b.getLocation().clone().add(0, 0.2, 0)
                    .add(parryDir.clone().multiply(1.2));
            at.setDirection(parryDir);
            big.teleport(at);
            small.teleport(at);
        }, () -> {
            bbKill(big);
            bbKill(small);
            Vars.deleteTemp("-bb::parry::" + id);
        });
    }

    // ==================================================================
    // GEM + AWAKENED GOLD ABILITIES
    // ==================================================================

    private static void bbRing(Location l, double r, Color c,
                               float size, int count) {
        if (count <= 0 || l == null || l.getWorld() == null) {
            return;
        }
        for (int i = 1; i <= count; i++) {
            double a = i * 360.0 / count;
            Vector v = SpeedGemFeature.sphericalV(r, a, 0);
            drawDust(l.clone().add(v), c, size, 1, 0, 0, 0);
        }
    }

    private static void bbLine(Location a, Location b, Color c,
                               float size, double step) {
        if (a == null || b == null || a.getWorld() == null
                || !a.getWorld().equals(b.getWorld())) {
            return;
        }
        Vector v = vecBetween(a, b);
        double len = v.length();
        if (len <= 0.1 || step <= 0) {
            return;
        }
        v.normalize().multiply(step);
        Location p = a.clone();
        int steps = (int) Math.floor(len / step);
        for (int i = 0; i < steps; i++) {
            drawDust(p, c, size, 1, 0, 0, 0);
            p.add(v);
        }
    }

    private static void bbPush(Location l, Entity t, double strength,
                               double up) {
        Vector v = vecBetween(l, t.getLocation());
        v.setY(0);
        if (v.length() < 0.1) {
            v = new Vector(0.01, 0, 0);
        }
        v.normalize().multiply(strength);
        v.setY(up);
        t.setVelocity(v);
    }

    private void bbPopup(Player b, String txt) {
        TextDisplay td = b.getWorld().spawn(
                b.getLocation().clone().add(0, 2.9, 0),
                TextDisplay.class, e -> {
                    e.text(Text.mm(txt));
                    e.setBillboard(Display.Billboard.CENTER);
                    e.setShadowed(true);
                    e.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
                    e.setTeleportDuration(1);
                    e.addScoreboardTag("bbfx");
                });
        runLoop(26, 1L, (step, done) -> {
            if (isAlive(b)) {
                td.teleport(b.getLocation().clone()
                        .add(0, 2.9 + (step * 0.03), 0));
            }
        }, () -> bbKill(td));
    }

    private static void bbStrip(Player t) {
        t.removePotionEffect(PotionEffectType.STRENGTH);
        t.removePotionEffect(PotionEffectType.SPEED);
        t.removePotionEffect(PotionEffectType.REGENERATION);
        t.removePotionEffect(PotionEffectType.RESISTANCE);
        t.removePotionEffect(PotionEffectType.ABSORPTION);
        t.removePotionEffect(PotionEffectType.FIRE_RESISTANCE);
        t.removePotionEffect(PotionEffectType.HASTE);
        t.removePotionEffect(PotionEffectType.JUMP_BOOST);
    }

    private void bbFireball(Player b, Player t) {
        bbPopup(b, "<##FE8120>&l🧨 ғɪʀᴇʙᴀʟʟ");
        bbTell(b, t, "<##FE8120>", "is charging a <##FE8120>Fireball");
        ItemDisplay disp = b.getWorld().spawn(
                b.getLocation().clone().add(0, 3, 0),
                ItemDisplay.class, e -> {
                    e.setItemStack(new ItemStack(Material.FIRE_CHARGE));
                    e.setTransformation(scaleTransform(1.4f, 1.4f, 1.4f));
                    e.setTeleportDuration(1);
                    e.addScoreboardTag("bbfx");
                });
        runLoop(16, 1L, (step, done) -> {
            if (!isAlive(b)) {
                bbKill(disp);
                done.run();
                return;
            }
            Location top = b.getLocation().clone().add(0, 3, 0);
            disp.teleport(top);
            top.getWorld().spawnParticle(Particle.FLAME, top, 1,
                    0.3, 0.3, 0.3, 0.02, null, true);
        }, () -> {
            bbKill(disp);
            if (!isAlive(b) || !isAlive(t)
                    || !b.getWorld().equals(t.getWorld())) {
                return;
            }
            Location from = b.getLocation().clone().add(0, 3, 0);
            Vector v = vecBetween(from, t.getLocation().clone().add(0, 1, 0));
            if (v.lengthSquared() < 1e-6) {
                v = new Vector(0, 0, 1);
            }
            v.normalize().multiply(1.1);
            Fireball fb = from.getWorld().spawn(from, Fireball.class);
            fb.setShooter(b);
            fb.setYield(0f);
            fb.setIsIncendiary(false);
            fb.setDirection(v);
            fb.setVelocity(v);
            String fbId = fb.getUniqueId().toString();
            Vars.setTemp("-bb::proj::" + fbId, "fireball");
            Vars.setTemp("-bb::projowner::" + fbId, b);
            playSound(from, "entity.blaze.shoot", 2f, 0.7f);
            runLoop(80, 1L, (step, done) -> {
                if (!isAlive(fb)) {
                    done.run();
                    return;
                }
                fb.getWorld().spawnParticle(Particle.FLAME, fb.getLocation(),
                        3, 0.2, 0.2, 0.2, 0.01, null, true);
            }, () -> {
                if (isAlive(fb)) {
                    Vars.deleteTemp("-bb::proj::" + fbId);
                    Vars.deleteTemp("-bb::projowner::" + fbId);
                    fb.remove();
                }
            });
        });
    }

    private static void bbBoom(Player b, Location l, double r, double hearts,
                               boolean big) {
        if (l == null || l.getWorld() == null) {
            return;
        }
        l.getWorld().spawnParticle(Particle.EXPLOSION, l, 1,
                0, 0, 0, 0, null, true);
        l.getWorld().spawnParticle(Particle.FLAME, l, 35,
                0.8, 0.8, 0.8, 0.08, null, true);
        if (big) {
            playSound(l, "entity.generic.explode", 2f, 0.8f);
            bbRing(l.clone().add(0, 0.2, 0), r,
                    Color.fromRGB(254, 129, 32), 1.8f, 36);
        } else {
            playSound(l, "entity.generic.explode", 1f, 1.5f);
        }
        for (Player enemy : bbEnemies(l, r)) {
            bbHit(b, enemy, hearts);
            enemy.setFireTicks(Math.max(enemy.getFireTicks(), 60));
            bbPush(l, enemy, 0.9, 0.45);
        }
    }

    private void bbMeteor(Player b, Player t) {
        bbPopup(b, "<##FE8120>&l☄ ᴍᴇᴛᴇᴏʀ sʜᴏᴡᴇʀ");
        bbTell(b, t, "<##FE8120>",
                "is raining a <##FE8120>Meteor Shower <##B8FFFB>on you!");
        runLoop(12, 7L, (step, done) -> {
            if (!bbValid(t)) {
                done.run();
                return;
            }
            ThreadLocalRandom rng = ThreadLocalRandom.current();
            Location l = t.getLocation().clone().add(
                    rng.nextDouble(-1.5, 1.5), 0, rng.nextDouble(-1.5, 1.5));
            bbRing(l.clone().add(0, 0.15, 0), 1.2,
                    Color.fromRGB(195, 75, 58), 1.2f, 16);
            Location sky = l.clone().add(0, 12, 0);
            Fireball fb = sky.getWorld().spawn(sky, Fireball.class);
            fb.setShooter(b);
            fb.setYield(0f);
            fb.setIsIncendiary(false);
            fb.setDirection(new Vector(0, -0.8, 0));
            fb.setVelocity(new Vector(0, -1.2, 0));
            String fbId = fb.getUniqueId().toString();
            Vars.setTemp("-bb::proj::" + fbId, "meteor");
            Vars.setTemp("-bb::projowner::" + fbId, b);
        }, null);
    }

    private void bbCrisp(Player b) {
        bbPopup(b, "<##FE8120>&l🥾 ᴄʀɪsᴘ");
        Location l = b.getLocation().clone().add(0, 0.2, 0);
        playSound(l, "item.firecharge.use", 2f, 0.6f);
        runLoop(30, 4L, (step, done) -> {
            double r = Math.min(5.0, step * 0.75);
            int cnt = Math.max(1, (int) Math.floor(2.0 * Math.PI * r / 0.7));
            bbRing(l, r, Color.fromRGB(30, 30, 35), 2.2f, cnt);
            l.getWorld().spawnParticle(Particle.FLAME, l, 6,
                    r / 2.0, 0.1, r / 2.0, 0.01, null, true);
            if (step % 5 == 0) {
                for (Player enemy : bbEnemies(l, 5.0)) {
                    enemy.setFireTicks(Math.max(enemy.getFireTicks(), 40));
                    bbHit(b, enemy, 0.5);
                }
            }
        }, null);
    }

    private void bbBeam(Player b, Player t) {
        bbPopup(b, "<##5ED7FF>&l⚡ ғʟᴜx ʙᴇᴀᴍ");
        bbTell(b, t, "<##5ED7FF>", "is charging a <##5ED7FF>Flux Beam");
        Vars.setTemp("-bb::gcd::" + bbId(b), bbNow() + 3500L);
        runLoop(24, 1L, (step, done) -> {
            if (!isAlive(b)) {
                done.run();
                return;
            }
            Location c = b.getLocation().clone().add(0, 1.3, 0);
            ThreadLocalRandom rng = ThreadLocalRandom.current();
            Vector v = SpeedGemFeature.sphericalV(
                    1.8, rng.nextDouble(0, 360), rng.nextDouble(-60, 60));
            bbLine(c.clone().add(v), c, Color.fromRGB(94, 215, 255),
                    0.8f, 0.45);
            c.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, c, 2,
                    0.2, 0.2, 0.2, 0, null, true);
        }, () -> {
            if (!isAlive(b) || !bbValid(t)
                    || !b.getWorld().equals(t.getWorld())) {
                return;
            }
            Location from = b.getLocation().clone().add(0, 1.4, 0);
            Location to = t.getLocation().clone().add(0, 1, 0);
            playSound(from, "entity.warden.sonic_boom", 1.2f, 1.6f);
            bbHit(b, t, 3.0);
            t.addPotionEffect(new PotionEffect(
                    PotionEffectType.SLOWNESS, 40, 1));
            runLoop(6, 1L, (step, done) -> {
                bbLine(from, to, Color.fromRGB(94, 215, 255), 1.6f, 0.3);
                bbLine(from, to, Color.fromRGB(255, 255, 255), 0.6f, 0.6);
            }, null);
        });
    }

    private void bbKinetic(Player b) {
        bbPopup(b, "<##5ED7FF>&l💥 ᴋɪɴᴇᴛɪᴄ ʙᴜʀsᴛ");
        Location l = b.getLocation().clone().add(0, 0.2, 0);
        playSound(l, "entity.breeze.wind_burst", 1.5f, 0.8f);
        for (Player enemy : bbEnemies(l, 6.0)) {
            bbHit(b, enemy, 1.5);
            bbPush(l, enemy, 1.5, 0.6);
            bbTell(b, enemy, "<##5ED7FF>",
                    "blasted you with <##5ED7FF>Kinetic Burst");
        }
        runLoop(10, 1L, (step, done) ->
                bbRing(l, step * 0.6, Color.fromRGB(94, 215, 255), 1.5f, 40),
                null);
    }

    private void bbGrounded(Player b, Player t) {
        bbPopup(b, "<##5ED7FF>&l⛓ ɢʀᴏᴜɴᴅ");
        bbTell(b, t, "<##5ED7FF>", "has <##5ED7FF>Grounded <##B8FFFB>you");
        t.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 60, 4));
        t.setVelocity(new Vector(0, -1.5, 0));
        playSound(t.getLocation(), "block.chain.place", 1.5f, 0.6f);
        runLoop(30, 2L, (step, done) -> {
            if (!isAlive(t)) {
                done.run();
                return;
            }
            bbRing(t.getLocation().clone().add(0, 0.1, 0), 0.9,
                    Color.fromRGB(94, 215, 255), 1.0f, 14);
            bbRing(t.getLocation().clone().add(0, 2.1, 0), 0.9,
                    Color.fromRGB(94, 215, 255), 1.0f, 14);
        }, null);
    }

    private void bbDrain(Player b, Player t) {
        bbPopup(b, "<##FE04B4>&l💘 ʜᴇᴀʀᴛ ᴅʀᴀɪɴᴇʀ");
        bbTell(b, t, "<##FE04B4>",
                "is draining your hearts with <##FE04B4>Heart Drainer");
        bbHit(b, t, 2.0);
        runLoop(10, 1L, (step, done) -> {
            if (!isAlive(b)) {
                done.run();
                return;
            }
            bbLine(t.getLocation().clone().add(0, 1, 0),
                    b.getLocation().clone().add(0, 1, 0),
                    Color.fromRGB(254, 4, 180), 1.1f, 0.5);
            t.getWorld().spawnParticle(Particle.HEART,
                    t.getLocation().clone().add(0, 1, 0), 1,
                    0.3, 0.3, 0.3, 0, null, true);
        }, () -> {
            if (isAlive(b)) {
                healEntity(b, 6.0); // 3 hearts
                playSound(b.getLocation(), "entity.player.levelup", 0.6f, 1.8f);
            }
        });
    }

    private void bbVortex(Player b) {
        bbPopup(b, "<##FE04B4>&l💖 ᴠɪᴛᴀʟɪᴛʏ ᴠᴏʀᴛᴇx");
        playSound(b.getLocation(), "block.beacon.activate", 1f, 1.5f);
        b.addPotionEffect(new PotionEffect(
                PotionEffectType.REGENERATION, 100, 2));
        runLoop(40, 1L, (step, done) -> {
            if (!isAlive(b)) {
                done.run();
                return;
            }
            double h = (step % 20) * 0.11;
            Vector v = SpeedGemFeature.sphericalV(1.1, step * 24.0, 0);
            drawDust(b.getLocation().clone().add(0, h, 0).add(v),
                    Color.fromRGB(254, 4, 180), 1.4f, 2, 0, 0, 0);
        }, null);
    }

    private void bbHeartLock(Player b, Player t) {
        bbPopup(b, "<##FE04B4>&l🔒 ʜᴇᴀʀᴛ ʟᴏᴄᴋ");
        bbTell(b, t, "<##FE04B4>",
                "locked your hearts for <##FE04B4>8 seconds");
        Vars.setTemp("-bb::heartlock::" + t.getUniqueId(), bbNow() + 8000L);
        playSound(t.getLocation(), "block.respawn_anchor.deplete", 1f, 1.4f);
        runLoop(16, 2L, (step, done) -> {
            if (!isAlive(t)) {
                done.run();
                return;
            }
            bbRing(t.getLocation().clone().add(0, 1.1, 0), 0.8,
                    Color.fromRGB(254, 4, 180), 1.2f, 12);
        }, null);
    }

    private void bbDash(Player b, Player t) {
        bbPopup(b, "<##EFEFEF>&l⏫ ᴅᴀsʜ");
        Vector v = vecBetween(b.getLocation(), t.getLocation());
        v.setY(0);
        if (v.length() < 0.1) {
            return;
        }
        v.normalize().multiply(1.7);
        v.setY(0.38);
        b.setVelocity(v);
        playSound(b.getLocation(), "entity.breeze.wind_burst", 1.2f, 1.2f);
        runLoop(10, 1L, (step, done) ->
                b.getWorld().spawnParticle(Particle.CLOUD,
                        b.getLocation().clone().add(0, 0.8, 0), 4,
                        0.3, 0.3, 0.3, 0.01, null, true),
                null);
    }

    private void bbBash(Player b, Player t) {
        bbPopup(b, "<##EFEFEF>&l☁ ʙʀᴇᴇᴢʏ ʙᴀsʜ");
        bbTell(b, t, "<##EFEFEF>", "hit you with <##EFEFEF>Breezy Bash");
        t.setVelocity(new Vector(0, 1.6, 0));
        playSound(t.getLocation(), "entity.breeze.shoot", 1.5f, 0.8f);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!isAlive(t)) {
                return;
            }
            t.setVelocity(new Vector(0, -2.6, 0));
            runLoop(20, 1L, (step, done) -> {
                if (Bliss.isOnGround(t) || !isAlive(t)) {
                    done.run();
                    return;
                }
                t.getWorld().spawnParticle(Particle.CLOUD, t.getLocation(),
                        3, 0.2, 0.2, 0.2, 0, null, true);
            }, () -> {
                if (!isAlive(t)) {
                    return;
                }
                bbHit(b, t, 1.5);
                playSound(t.getLocation(), "entity.generic.explode", 1f, 1.8f);
                runLoop(6, 1L, (step, done) ->
                        bbRing(t.getLocation().clone().add(0, 0.15, 0),
                                step * 0.6, Color.fromRGB(239, 239, 239),
                                1.6f, 30),
                        null);
            });
        }, 14L);
    }

    private void bbThunder(Player b, Player t) {
        Vector dir = t.getLocation().getDirection();
        dir.setY(0);
        if (dir.length() < 0.1) {
            return;
        }
        dir.normalize().multiply(1.8);
        Location dest = t.getLocation().clone().subtract(dir);
        if (dest.getBlock().getType().isSolid()
                || dest.clone().add(0, 1, 0).getBlock().getType().isSolid()) {
            return;
        }
        Location from = b.getLocation().clone();
        bbPopup(b, "<##FEFD17>&l⚡ ᴛʜᴜɴᴅᴇʀ sᴛᴇᴘ");
        from.getWorld().strikeLightningEffect(from);
        b.teleport(dest);
        playSound(dest, "entity.enderman.teleport", 1f, 1.4f);
        bbLine(from.clone().add(0, 1, 0), dest.clone().add(0, 1, 0),
                Color.fromRGB(254, 253, 23), 1.5f, 0.3);
        bbTell(b, t, "<##FEFD17>",
                "used <##FEFD17>Thunder Step <##B8FFFB>behind you!");
        bbHit(b, t, 1.0);
    }

    private void bbBlur(Player b, Player t) {
        bbPopup(b, "<##FEFD17>&l💨 ʙʟᴜʀ");
        bbTell(b, t, "<##FEFD17>", "hit you with <##FEFD17>Blur");
        runLoop(4, 4L, (step, done) -> {
            if (!isAlive(t)) {
                done.run();
                return;
            }
            double yaw = (step * 90.0)
                    + ThreadLocalRandom.current().nextDouble(-20.0, 20.0);
            Vector v = SpeedGemFeature.sphericalV(1.3, yaw, 0);
            Location center = t.getLocation().clone().add(0, 1, 0);
            bbLine(center.clone().add(v), center,
                    Color.fromRGB(254, 253, 23), 1.2f, 0.25);
            center.getWorld().spawnParticle(Particle.SWEEP_ATTACK, center, 1,
                    0, 0, 0, 0, null, true);
            playSound(t.getLocation(), "entity.player.attack.sweep",
                    1f, (float) (1.2 + (step * 0.15)));
            bbHit(b, t, 0.75);
        }, null);
    }

    private void bbFrailer(Player b, Player t) {
        bbPopup(b, "<##F10103>&l🤺 ғʀᴀɪʟᴇʀ");
        bbTell(b, t, "<##F10103>", "hit you with <##F10103>Frailer");
        bbStrip(t);
        t.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, 160, 0));
        playSound(t.getLocation(), "block.anvil.land", 0.8f, 0.6f);
        Location c = t.getLocation().clone().add(0, 1.1, 0);
        runLoop(8, 2L, (step, done) -> {
            bbLine(c.clone().add(-0.6, 0.6, 0), c.clone().add(0.6, -0.6, 0),
                    Color.fromRGB(241, 1, 3), 1.3f, 0.15);
            bbLine(c.clone().add(0.6, 0.6, 0), c.clone().add(-0.6, -0.6, 0),
                    Color.fromRGB(241, 1, 3), 1.3f, 0.15);
        }, null);
    }

    private void bbNullify(Player b) {
        bbPopup(b, "<##F10103>&l🤺 ɴᴜʟʟɪғʏ");
        Location l = b.getLocation().clone().add(0, 0.2, 0);
        playSound(l, "block.beacon.deactivate", 1.5f, 0.6f);
        for (Player enemy : bbEnemies(l, 5.0)) {
            bbStrip(enemy);
            bbTell(b, enemy, "<##F10103>",
                    "stripped your effects with <##F10103>Nullify");
        }
        runLoop(10, 1L, (step, done) ->
                bbRing(l, step * 0.5, Color.fromRGB(241, 1, 3), 1.6f, 40),
                null);
    }

    private void bbChad(Player b) {
        bbPopup(b, "<##F10103>&l⚔ ᴄʜᴀᴅ sᴛʀᴇɴɢᴛʜ");
        b.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, 160, 1));
        playSound(b.getLocation(), "entity.ravager.roar", 1f, 1.3f);
        runLoop(20, 4L, (step, done) -> {
            if (!isAlive(b)) {
                done.run();
                return;
            }
            drawDust(b.getLocation().clone().add(0, 1, 0),
                    Color.fromRGB(241, 1, 3), 1.2f, 3, 0.35, 0.6, 0.35);
        }, null);
    }

    private void bbUnlucky(Player b, Player t) {
        bbPopup(b, "<##0EC912>&l🍀 ᴜɴғᴏʀᴛᴜɴᴀᴛᴇ");
        bbTell(b, t, "<##0EC912>",
                "made you <##0EC912>Unfortunate <##B8FFFB>for 10 seconds");
        Vars.setTemp("-bb::unlucky::" + t.getUniqueId(), bbNow() + 10_000L);
        playSound(t.getLocation(), "entity.villager.no", 1f, 0.8f);
        bbLine(b.getLocation().clone().add(0, 1.2, 0),
                t.getLocation().clone().add(0, 1.2, 0),
                Color.fromRGB(14, 201, 18), 1.2f, 0.3);
    }

    private void bbItemLock(Player b, Player t) {
        Material type = t.getInventory().getItemInMainHand().getType();
        String pretty = type.name().toLowerCase(Locale.ROOT).replace("_", " ");
        bbPopup(b, "<##0EC912>&l🔒 ɪᴛᴇᴍ ʟᴏᴄᴋ");
        bbTell(b, t, "<##0EC912>",
                "locked your <##0EC912>" + pretty + " <##B8FFFB>for 8 seconds");
        Vars.setTemp("-bb::locktype::" + t.getUniqueId(), type);
        Vars.setTemp("-bb::lockuntil::" + t.getUniqueId(), bbNow() + 8000L);
        playSound(t.getLocation(), "block.iron_door.close", 1f, 1.4f);
        runLoop(8, 2L, (step, done) -> {
            if (!isAlive(t)) {
                done.run();
                return;
            }
            bbRing(t.getLocation().clone().add(0, 1, 0), 0.6,
                    Color.fromRGB(14, 201, 18), 1.0f, 12);
        }, null);
    }

    private void bbDaggers(Player b, Player t) {
        bbPopup(b, "<##A01FFF>&l🗡 ᴘʜᴀɴᴛᴏᴍ ᴅᴀɢɢᴇʀs");
        bbTell(b, t, "<##A01FFF>", "is throwing <##A01FFF>Phantom Daggers");
        float yaw = b.getLocation().getYaw();
        List<ItemDisplay> dgs = new ArrayList<>(5);
        for (int i = 1; i <= 5; i++) {
            Vector v = SpeedGemFeature.sphericalV(
                    1.2, yaw + 90.0 + ((i - 3) * 30.0), 0);
            Location loc = b.getLocation().clone().add(0, 2.2, 0).add(v);
            ItemDisplay dg = b.getWorld().spawn(loc, ItemDisplay.class, e -> {
                e.setPersistent(false);
                e.setItemStack(new ItemStack(Material.IRON_SWORD));
                e.setTransformation(scaleTransform(0.8f, 0.8f, 0.8f));
                e.setTeleportDuration(1);
                e.addScoreboardTag("bbfx");
            });
            dgs.add(dg);
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            runLoop(dgs.size(), 2L, (step, done) -> {
                bbDaggerFly(b, t, dgs.get(step - 1));
                playSound(b.getLocation(), "item.trident.throw", 1f, 1.5f);
            }, null);
        }, 10L);
    }

    private void bbDaggerFly(Player b, Player t, Entity dg) {
        runLoop(30, 1L, (step, done) -> {
            if (!isAlive(t) || dg.isDead()) {
                done.run();
                return;
            }
            Location pos = t.getLocation().clone().add(0, 1.1, 0);
            Location cur = dg.getLocation().clone();
            if (!cur.getWorld().equals(pos.getWorld())) {
                done.run();
                return;
            }
            Vector v = vecBetween(cur, pos);
            if (v.length() < 1.0) {
                bbHit(b, t, 0.6);
                pos.getWorld().spawnParticle(Particle.WITCH, pos, 12,
                        0.2, 0.3, 0.2, 0.1, null, true);
                done.run();
                return;
            }
            v.normalize().multiply(0.9);
            dg.teleport(cur.add(v));
            drawDust(dg.getLocation(), Color.fromRGB(160, 31, 255),
                    1.0f, 2, 0, 0, 0);
        }, () -> bbKill(dg));
    }

    private void bbVoid(Player b) {
        bbPopup(b, "<##A01FFF>&l🌌 ᴀsᴛʀᴀʟ ᴠᴏɪᴅ");
        Location l = b.getLocation().clone().add(0, 1, 0);
        playSound(l, "entity.warden.heartbeat", 1.5f, 0.8f);
        for (Player enemy : bbEnemies(l, 6.0)) {
            enemy.addPotionEffect(new PotionEffect(
                    PotionEffectType.BLINDNESS, 40, 0));
            enemy.addPotionEffect(new PotionEffect(
                    PotionEffectType.DARKNESS, 80, 0));
            bbTell(b, enemy, "<##A01FFF>",
                    "dragged you into the <##A01FFF>Astral Void");
        }
        runLoop(12, 1L, (step, done) -> {
            double r = 6.0 - (step * 0.45);
            ThreadLocalRandom rng = ThreadLocalRandom.current();
            for (int i = 0; i < 24; i++) {
                Vector v = SpeedGemFeature.sphericalV(
                        r, rng.nextDouble(0, 360), rng.nextDouble(-50, 50));
                drawDust(l.clone().add(v), Color.fromRGB(160, 31, 255),
                        1.5f, 1, 0, 0, 0);
            }
        }, null);
    }

    private void bbWrath(Player b) {
        bbPopup(b, "<##FF9A1F>&l👑 ɢɪʟᴅᴇᴅ ᴡʀᴀᴛʜ");
        Location l = b.getLocation().clone().add(0, 0.2, 0);
        l.getWorld().strikeLightningEffect(l);
        playSound(l, "entity.wither.spawn", 0.5f, 1.8f);
        playSound(l, "block.bell.use", 2f, 0.6f);
        b.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, 200, 1));
        b.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, 200, 2));
        for (Player enemy : bbEnemies(l, 8.0)) {
            bbHit(b, enemy, 2.0);
            bbPush(l, enemy, 1.2, 0.8);
            bbTell(b, enemy, "<##FF9A1F>", "unleashed <##FF9A1F>Gilded Wrath");
        }
        runLoop(14, 1L, (step, done) -> {
            bbRing(l, step * 0.6, Color.fromRGB(255, 215, 0), 1.8f, 44);
            bbRing(l.clone().add(0, 0.4, 0), step * 0.5,
                    Color.fromRGB(255, 154, 31), 1.2f, 30);
        }, null);
    }

    private void bbSnap(Player b, Player t) {
        bbPopup(b, "<##FFD700>&l🫰 sɴᴀᴘ");
        bbTell(b, t, "<##FFD700>", "<##FFD700>Snapped <##B8FFFB>you to him!");
        playSound(b.getLocation(), "entity.player.attack.knockback", 1.5f, 0.6f);
        playSound(t.getLocation(), "block.chain.break", 1.5f, 1.2f);
        runLoop(4, 1L, (step, done) ->
                bbLine(b.getLocation().clone().add(0, 1.2, 0),
                        t.getLocation().clone().add(0, 1.2, 0),
                        Color.fromRGB(255, 215, 0), 1.2f, 0.3),
                () -> {
                    if (!isAlive(b) || !isAlive(t)
                            || !b.getWorld().equals(t.getWorld())) {
                        return;
                    }
                    Vector v = vecBetween(t.getLocation(), b.getLocation());
                    double len = v.length();
                    if (len > 0.5) {
                        v.normalize().multiply(Math.min(2.2, len * 0.28));
                        v.setY(0.45);
                        t.setVelocity(v);
                    }
                    bbHit(b, t, 1.5);
                    t.addPotionEffect(new PotionEffect(
                            PotionEffectType.SLOWNESS, 40, 0));
                });
    }

    private void bbDrill(Player b, Player t) {
        bbPopup(b, "<##FFD700>&l🌀 ɢᴏʟᴅᴇɴ ᴅʀɪʟʟ");
        Location start = b.getLocation().clone().add(0, 1.3, 0);
        Vector dir = vecBetween(start, t.getLocation().clone().add(0, 1, 0));
        if (dir.lengthSquared() < 1e-6) {
            dir = new Vector(1, 0, 0);
        }
        dir.normalize().multiply(0.6);
        playSound(b.getLocation(), "item.trident.riptide_3", 1.5f, 1.4f);

        final Location[] p = {start};
        final Vector stepDir = dir;
        final Set<UUID> hit = new HashSet<>();
        runLoop(24, 1L, (step, done) -> {
            if (p[0].getBlock().getType().isSolid()) {
                done.run();
                return;
            }
            for (int k = 1; k <= 3; k++) {
                Vector v = SpeedGemFeature.sphericalV(
                        0.45, (step * 40.0) + (k * 120.0), step * 25.0);
                drawDust(p[0].clone().add(v), Color.fromRGB(255, 215, 0),
                        1.3f, 1, 0, 0, 0);
            }
            p[0].getWorld().spawnParticle(Particle.CRIT, p[0], 1,
                    0, 0, 0, 0, null, true);
            for (Player enemy : bbEnemies(p[0], 1.3)) {
                if (hit.add(enemy.getUniqueId())) {
                    bbHit(b, enemy, 2.5);
                    playSound(enemy.getLocation(), "block.anvil.place",
                            0.8f, 1.8f);
                }
            }
            p[0] = p[0].clone().add(stepDir);
        }, null);
    }

    private void bbLadder(Player b, Player t) {
        String id = bbId(b);
        bbPopup(b, "<##FFD700>&l🪜 ᴘʀᴏᴘʜᴇᴛ's ʟᴀᴅᴅᴇʀ");
        Vars.setTemp("-bb::ladder::" + id, true);
        playSound(b.getLocation(), "entity.ender_dragon.flap", 1.5f, 1.2f);
        b.setVelocity(new Vector(0, 1.5, 0));

        runLoop(14, 1L, (step, done) -> {
            if (!isAlive(b)) {
                Vars.deleteTemp("-bb::ladder::" + id);
                done.run();
                return;
            }
            bbRing(b.getLocation(), 0.6, Color.fromRGB(255, 215, 0), 1.2f, 10);
        }, () -> {
            if (!isAlive(b)) {
                Vars.deleteTemp("-bb::ladder::" + id);
                return;
            }
            if (bbValid(t) && b.getWorld().equals(t.getWorld())) {
                Vector v = vecBetween(b.getLocation(), t.getLocation());
                if (v.lengthSquared() > 1e-6) {
                    v.normalize().multiply(2.2);
                    b.setVelocity(v);
                }
            }
            runLoop(40, 1L, (step, done) -> {
                if (!isAlive(b) || Bliss.isOnGround(b)) {
                    done.run();
                    return;
                }
                drawDust(b.getLocation(), Color.fromRGB(255, 215, 0),
                        1.6f, 3, 0.2, 0.3, 0.2);
            }, () -> Bukkit.getScheduler().runTaskLater(plugin, () -> {
                Vars.deleteTemp("-bb::ladder::" + id);
                if (!isAlive(b)) {
                    return;
                }
                Location l = b.getLocation().clone().add(0, 0.2, 0);
                playSound(l, "item.mace.smash_ground_heavy", 2f, 0.8f);
                for (Player enemy : bbEnemies(l, 4.0)) {
                    bbHit(b, enemy, 2.0);
                    bbPush(l, enemy, 0.8, 0.7);
                }
                runLoop(6, 1L, (sStep, sDone) ->
                        bbRing(l, sStep * 0.7, Color.fromRGB(255, 215, 0),
                                1.7f, 36),
                        null);
            }, 2L));
        });
    }

    private void bbBlitz(Player b, Player t) {
        bbPopup(b, "<##FF9A1F>&l⚡ ɢɪʟᴅᴇᴅ ʙʟɪᴛᴢ");
        bbTell(b, t, "<##FF9A1F>", "is blitzing you with <##FF9A1F>Gilded Blitz");
        runLoop(3, 5L, (step, done) -> {
            if (!bbValid(t) || !isAlive(b)) {
                done.run();
                return;
            }
            Vector v = SpeedGemFeature.sphericalV(
                    1.6, ThreadLocalRandom.current().nextDouble(0, 360), 0);
            Location dest = t.getLocation().clone().add(v);
            if (dest.getBlock().getType().isSolid()) {
                dest = t.getLocation().clone();
            }
            Location from = b.getLocation().clone();
            b.teleport(dest);
            bbFace(b, t);
            bbLine(from.clone().add(0, 1, 0), dest.clone().add(0, 1, 0),
                    Color.fromRGB(255, 154, 31), 1.4f, 0.3);
            playSound(dest, "entity.enderman.teleport", 1f, 1.7f);
            b.swingMainHand();
            bbHit(b, t, 1.0);
        }, null);
    }

    private void bbRayler(Player b, Player t) {
        bbPopup(b, "<##FF9A1F>&l☀ ʀᴀʏʟᴇʀ");
        bbTell(b, t, "<##FF9A1F>", "is aiming <##FF9A1F>Rayler <##B8FFFB>at you");
        runLoop(15, 1L, (step, done) -> {
            if (!isAlive(b)) {
                done.run();
                return;
            }
            bbRing(b.getLocation().clone().add(0, 1.3, 0),
                    1.2 - (step * 0.07), Color.fromRGB(255, 215, 0), 1.2f, 20);
            if (step % 5 == 0) {
                playSound(b.getLocation(), "block.beacon.power_select",
                        1f, (float) (1.0 + (step * 0.04)));
            }
        }, () -> {
            if (!isAlive(b) || !bbValid(t)
                    || !b.getWorld().equals(t.getWorld())) {
                return;
            }
            Location from = b.getLocation().clone().add(0, 1.4, 0);
            Location to = t.getLocation().clone().add(0, 1, 0);
            playSound(from, "entity.guardian.attack", 1.5f, 1.6f);
            playSound(to, "block.beacon.deactivate", 1.5f, 1.8f);
            bbHit(b, t, 2.5);
            t.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, 100, 0));
            runLoop(6, 1L, (step, done) -> {
                bbLine(from, to, Color.fromRGB(255, 215, 0), 1.7f, 0.3);
                bbLine(from, to, Color.fromRGB(255, 255, 255), 0.6f, 0.6);
            }, null);
        });
    }

    private void bbViola(Player b, Player t) {
        bbPopup(b, "<##FF9A1F>&l🎻 ɢɪʟᴅᴇᴅ ᴠɪᴏʟᴀ");
        Location start = b.getLocation().clone().add(0, 1.2, 0);
        Vector dir = vecBetween(start, t.getLocation().clone().add(0, 1, 0));
        if (dir.lengthSquared() < 1e-6) {
            dir = new Vector(1, 0, 0);
        }
        dir.normalize().multiply(0.8);
        playSound(b.getLocation(), "block.note_block.didgeridoo", 2f, 0.6f);
        playSound(b.getLocation(), "block.note_block.bell", 2f, 1.2f);

        final Location[] p = {start};
        final Vector stepDir = dir;
        final Set<UUID> hit = new HashSet<>();
        runLoop(14, 1L, (step, done) -> {
            bbRing(p[0], 0.4 + (step * 0.1),
                    Color.fromRGB(255, 154, 31), 1.2f, 16);
            p[0].getWorld().spawnParticle(Particle.NOTE, p[0], 1,
                    0.4, 0.4, 0.4, 1.0, null, true);
            for (Player enemy : bbEnemies(p[0], 1.6 + (step * 0.1))) {
                if (hit.add(enemy.getUniqueId())) {
                    bbHit(b, enemy, 1.5);
                    enemy.addPotionEffect(new PotionEffect(
                            PotionEffectType.NAUSEA, 100, 0));
                    enemy.addPotionEffect(new PotionEffect(
                            PotionEffectType.SLOWNESS, 60, 0));
                    bbTell(b, enemy, "<##FF9A1F>",
                            "played <##FF9A1F>Gilded Viola <##B8FFFB>at you");
                }
            }
            p[0] = p[0].clone().add(stepDir);
        }, null);
    }

    private void bbMark(Player b, Player t) {
        bbPopup(b, "<##F10103>&l666 ᴍᴀʀᴋ ᴏғ ᴛʜᴇ ʙᴇᴀsᴛ");
        bbTell(b, t, "<##F10103>",
                "branded you with <##F10103>Mark of the Beast "
                        + "&7(+50% damage taken, 10s)");
        Vars.setTemp("-bb::mark::" + t.getUniqueId(), bbNow() + 10_000L);
        playSound(t.getLocation(), "entity.wither.ambient", 1f, 0.7f);
        playSound(t.getLocation(), "block.respawn_anchor.charge", 1f, 0.6f);
        runLoop(50, 4L, (step, done) -> {
            if (!isAlive(t)) {
                done.run();
                return;
            }
            double a = step * 15.0;
            Vector v = SpeedGemFeature.sphericalV(0.5, a, 0);
            Location top = t.getLocation().clone().add(0, 2.4, 0);
            drawDust(top.clone().add(v), Color.fromRGB(241, 1, 3),
                    1.1f, 1, 0, 0, 0);
            drawDust(top, Color.fromRGB(255, 215, 0), 0.9f, 1, 0, 0, 0);
        }, null);
    }

    // ==================================================================
    // Small utility helpers & async loop runner
    // ==================================================================

    @FunctionalInterface
    private interface StepBody {
        /** @param step 1-based iteration index; call {@code exitLoop.run()} to stop early. */
        void accept(int step, Runnable exitLoop);
    }

    /**
     * Runs {@code count} iterations separated by {@code periodTicks} ticks
     * (first iteration runs immediately, matching Skript's {@code loop N times: ... wait X ticks}),
     * then invokes {@code onComplete} (if non-null) once the loop finishes or exits early.
     */
    private void runLoop(int count, long periodTicks, StepBody body,
                         Runnable onComplete) {
        runLoopStep(1, count, periodTicks, body, onComplete);
    }

    private void runLoopStep(int step, int max, long periodTicks,
                             StepBody body, Runnable onComplete) {
        if (step > max) {
            if (onComplete != null) {
                onComplete.run();
            }
            return;
        }
        final boolean[] stopped = {false};
        body.accept(step, () -> stopped[0] = true);
        if (stopped[0]) {
            if (onComplete != null) {
                onComplete.run();
            }
            return;
        }
        Bukkit.getScheduler().runTaskLater(plugin,
                () -> runLoopStep(step + 1, max, periodTicks, body, onComplete),
                periodTicks);
    }

    private static boolean isAlive(Entity e) {
        return e != null && !e.isDead() && e.isValid();
    }

    private static void healEntity(LivingEntity e, double hp) {
        AttributeInstance maxAttr = e.getAttribute(Attribute.MAX_HEALTH);
        double max = maxAttr != null ? maxAttr.getValue() : 20.0;
        e.setHealth(Math.min(max, e.getHealth() + hp));
    }

    private static Vector vecBetween(Location from, Location to) {
        return to.toVector().subtract(from.toVector());
    }

    private static void playSound(Location loc, String sound,
                                  float vol, float pitch) {
        if (loc != null && loc.getWorld() != null) {
            loc.getWorld().playSound(loc, sound, vol, pitch);
        }
    }

    private static void drawDust(Location loc, Color color, float size,
                                 int count, double ox, double oy, double oz) {
        if (loc == null || loc.getWorld() == null) {
            return;
        }
        loc.getWorld().spawnParticle(Particle.DUST, loc, count,
                ox, oy, oz, 0, new Particle.DustOptions(color, size), true);
    }
}
