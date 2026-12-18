package com.blissmp.features.dev;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.features.events.EnergyGamesFeature;
import com.blissmp.hooks.ConfigTuning;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import io.papermc.paper.connection.PlayerGameConnection;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.dialog.DialogResponseView;
import io.papermc.paper.event.player.PlayerCustomClickEvent;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.input.NumberRangeDialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.nbt.api.BinaryTagHolder;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Conversion of {@code Dev/Blissconfig.sk} — the Bliss SMP admin control hub,
 * Chest GUIs ({@code /bmenu} tabs: Home, Gems, Mythics, Events, Players, Quick
 * Actions, Server Tools), native Paper 1.21.11 {@link Dialog} menus
 * (per-gem cooldown/enable sliders, global cooldown + Dragon Egg bonus,
 * confirmation prompts, Server Options pages synced with {@code options.sk},
 * Merged Gems settings, Fireball Binding Vow settings, Prismatic Blade tuning,
 * Bliss Config hierarchy {@code bcHome}/{@code bcPage}/{@code bcSub}), and
 * {@code /blissguide} ({@code /bguide}, {@code /adminguide}) Admin Guide
 * dialogs.
 */
public final class BlissConfigFeature implements Feature {

    private static final String PREFIX = "&6&lʙʟɪꜱꜱ ꜱᴍᴘ &8» &r";
    private static final String LINE = "&8&m                                   ";

    private static final Map<Character, String> SMALL_CAPS = new HashMap<>();

    private static final List<String> GEMS = List.of(
            "astra", "puff", "speed", "flux", "strength",
            "fire", "life", "wealth", "gold");

    private static final List<String> OPT_CATS = List.of(
            "general", "gems", "fireball", "items", "world");

    private static final List<String> BC_CATS = List.of(
            "gems", "prog", "events", "jugg", "rules", "config");

    private static final List<String> GUIDE_SECS = List.of(
            "setup", "config", "prog", "villager", "dragon", "assessment",
            "items", "mythic", "gold", "dream", "vows", "itemtag",
            "trouble", "faq");

    private static final int[] HUB_LIST_SLOTS = {
            11, 12, 13, 14, 15, 20, 21, 22, 23, 24,
            29, 30, 31, 32, 33, 38, 39, 40, 41, 42
    };

    private static final int[] GEM_SLOTS = {10, 12, 14, 16, 28, 30, 32, 34};

    private static final int[] PLAYER_SLOTS = {
            10, 11, 12, 13, 14, 15, 16,
            19, 20, 21, 22, 23, 24, 25,
            28, 29, 30, 31, 32, 33, 34,
            37, 38, 39, 40, 41, 42, 43
    };

    private BlissMP plugin;

    @Override
    public String name() {
        return "Dev/Blissconfig.sk";
    }

    @Override
    public void enable(BlissMP plugin) {
        this.plugin = plugin;
        bcfgSetup();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            bcfgSnapshotDefaults();
            bcfgApplyOptions();
        }, 1L);

        this.listener = new ConfigListener();
        plugin.getServer().getPluginManager().registerEvents(
                this.listener, plugin);
        plugin.getCommands().register(this::guideCommand,
                "blissguide", "bguide", "adminguide");
    }

    private Listener listener;

    @Override
    public void disable() {
        if (listener != null) {
            HandlerList.unregisterAll(listener);
            listener = null;
        }
    }

    // ==================================================================
    // Small-caps font & setup
    // ==================================================================

    private static void bcfgFontSetup() {
        SMALL_CAPS.clear();
        String from = "abcdefghijklmnopqrstuvwxyz";
        String[] to = {
                "ᴀ", "ʙ", "ᴄ", "ᴅ", "ᴇ", "ꜰ", "ɢ", "ʜ", "ɪ", "ᴊ", "ᴋ", "ʟ", "ᴍ",
                "ɴ", "ᴏ", "ᴘ", "ǫ", "ʀ", "ꜱ", "ᴛ", "ᴜ", "ᴠ", "ᴡ", "x", "ʏ", "ᴢ"
        };
        for (int i = 0; i < from.length(); i++) {
            char c = from.charAt(i);
            SMALL_CAPS.put(c, to[i]);
            SMALL_CAPS.put(Character.toUpperCase(c), to[i]);
            Vars.setTemp("-bcfgsc::" + c, to[i]);
        }
    }

    /** Skript {@code bcfgSc(t)} — small-caps preserving {@code <...>} tags and {@code &}/{@code §} codes. */
    public static String bcfgSc(String t) {
        if (t == null || t.isEmpty()) {
            return t == null ? "" : t;
        }
        if (SMALL_CAPS.isEmpty()) {
            bcfgFontSetup();
        }
        StringBuilder out = new StringBuilder(t.length());
        boolean skip = false;
        boolean tag = false;
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (tag) {
                out.append(c);
                if (c == '>') {
                    tag = false;
                }
            } else if (skip) {
                skip = false;
                out.append(c);
            } else if (c == '<') {
                tag = true;
                out.append(c);
            } else if (c == '&' || c == '§') {
                skip = true;
                out.append(c);
            } else {
                String mapped = SMALL_CAPS.get(c);
                if (mapped != null) {
                    out.append(mapped);
                } else {
                    out.append(c);
                }
            }
        }
        return out.toString();
    }

    public static void bcfgSetup() {
        Vars.deleteTempPrefix("-bcfg::");
        bcfgFontSetup();
        Vars.setTemp("-bcfg::prefix", PREFIX);
        Vars.setTemp("-bcfg::line", LINE);
        Vars.setTemp("-bcfg::gems::*", new ArrayList<>(GEMS));

        Vars.setTemp("-bcfg::gemname::astra", bcfgSc("&5&lAstra"));
        Vars.setTemp("-bcfg::gemname::puff", bcfgSc("&f&lPuff"));
        Vars.setTemp("-bcfg::gemname::speed", bcfgSc("&e&lSpeed"));
        Vars.setTemp("-bcfg::gemname::flux", bcfgSc("&b&lFlux"));
        Vars.setTemp("-bcfg::gemname::strength", bcfgSc("&4&lStrength"));
        Vars.setTemp("-bcfg::gemname::fire", bcfgSc("&6&lFire"));
        Vars.setTemp("-bcfg::gemname::life", bcfgSc("&d&lLife"));
        Vars.setTemp("-bcfg::gemname::wealth", bcfgSc("&2&lWealth"));
        Vars.setTemp("-bcfg::gemname::gold", bcfgSc("&6&lGold"));

        for (String gem : GEMS) {
            Vars.deleteTemp("-bcfg::abils::" + gem + "::*");
        }
        bcfgAbil("astra", "Daggers", "Dimensional Daggers");
        bcfgAbil("astra", "Astral", "Astral Projection");
        bcfgAbil("astra", "Drift", "Dimensional Drift");
        bcfgAbil("astra", "Unbounded", "Unbounded");
        bcfgAbil("astra", "Void", "Void");
        bcfgAbil("puff", "Dash", "Dash");
        bcfgAbil("puff", "DoubleJump", "Double Jump");
        bcfgAbil("puff", "BreezyBash", "Breezy Bash");
        bcfgAbil("speed", "Blur", "Blur");
        bcfgAbil("speed", "Thunder", "Thunder Step");
        bcfgAbil("flux", "EnergyBeam", "Energy Beam");
        bcfgAbil("flux", "KineticBurst", "Kinetic Burst");
        bcfgAbil("flux", "KineticOverdrive", "Kinetic Overdrive");
        bcfgAbil("strength", "Bounty", "Bounty Hunter");
        bcfgAbil("strength", "ChadStrength", "Chad Strength");
        bcfgAbil("strength", "Frailer", "Nullify / Frailer");
        bcfgAbil("fire", "Fireball", "Fireball");
        bcfgAbil("fire", "Campfire", "Campfire");
        bcfgAbil("fire", "Crisp", "Crisp");
        bcfgAbil("life", "HeartLock", "Heart Lock");
        bcfgAbil("life", "LifeCircle", "Circle of Life");
        bcfgAbil("life", "HeartPrecinct", "Heart Precinct");
        bcfgAbil("life", "Vitality", "Vitality Vortex");
        bcfgAbil("wealth", "Unfortunate", "Unfortune");
        bcfgAbil("wealth", "RichRush", "Rich Rush");
        bcfgAbil("gold", "rayler", "Rayler");
        bcfgAbil("gold", "triple", "Triple Beam");
        bcfgAbil("gold", "snapdrill", "Snap / Golden Drill");
        bcfgAbil("gold", "wrath", "Gilded Wrath");
        bcfgAbil("gold", "ladder", "Prophet's Ladder");
        bcfgAbil("gold", "mark", "Mark of the Beast");
    }

    private static void bcfgAbil(String gem, String key, String name) {
        String listKey = "-bcfg::abils::" + gem + "::*";
        List<Object> raw = Vars.getTempList(listKey);
        List<Object> list = raw != null ? new ArrayList<>(raw) : new ArrayList<>();
        list.add(key);
        Vars.setTemp(listKey, list);
        Vars.setTemp("-bcfg::gemof::" + key, gem);
        Vars.setTemp("bcfg::gemof::" + key, gem);
        Vars.setTemp("-bcfg::name::" + key, bcfgSc(name));
    }

    private static List<String> abilsOf(String gem) {
        List<Object> raw = Vars.getTempList("-bcfg::abils::" + gem + "::*");
        List<String> out = new ArrayList<>();
        if (raw != null) {
            for (Object o : raw) {
                if (o != null) {
                    out.add(String.valueOf(o));
                }
            }
        }
        return out;
    }

    // ==================================================================
    // Formatting & Config helpers (also public for cross-feature callers)
    // ==================================================================

    public static void bcfgMsg(Player p, String msg) {
        bcfgMsg(p, msg, "ok", "");
    }

    public static void bcfgMsg(Player p, String msg, String kind) {
        bcfgMsg(p, msg, kind, "");
    }

    public static void bcfgMsg(Player p, String msg, String kind, String tail) {
        Text.send(p, PREFIX + bcfgSc(msg) + (tail != null ? tail : ""));
        if ("ok".equals(kind)) {
            p.playSound(p.getLocation(), "entity.experience_orb.pickup", 0.6f, 1.4f);
        } else if ("warn".equals(kind)) {
            p.playSound(p.getLocation(), "block.note_block.pling", 0.7f, 0.8f);
        } else if ("error".equals(kind)) {
            p.playSound(p.getLocation(), "block.note_block.bass", 0.8f, 0.6f);
        }
    }

    private static String bhubTitle(String page) {
        return "&6&l✦ ʙʟɪꜱꜱ ꜱᴍᴘ ✦ &8│ &f&l" + page;
    }

    private static String bcTitle(String page) {
        return "&6&l✦ ʙʟɪꜱꜱ ᴄᴏɴꜰɪɢ ✦ &8│ &f&l" + page;
    }

    private static String bhubRow(String label, String value) {
        return "&6▍ &7" + label + "  " + value;
    }

    private static String bcfgDot(boolean b) {
        return b ? "&a●" : "&c●";
    }

    private static String bcfgOnOff(boolean b) {
        return b ? "&a&l✔ ᴏɴ" : "&c&l✘ ᴏꜰꜰ";
    }

    private static String bcfgBar(double pct) {
        int n = (int) Math.round(pct / 25.0);
        if (n > 12) {
            n = 12;
        }
        if (n < 0) {
            n = 0;
        }
        String c = pct < 100 ? "&a" : (pct > 100 ? "&c" : "&f");
        StringBuilder full = new StringBuilder();
        StringBuilder empty = new StringBuilder();
        for (int i = 1; i <= 12; i++) {
            if (i <= n) {
                full.append("▰");
            } else {
                empty.append("▱");
            }
        }
        return c + full + "&8" + empty;
    }

    public static double bcfgClamp(double v, double lo, double hi, double step) {
        double rounded = Math.round(v / step) * step;
        if (rounded < lo) {
            return lo;
        }
        if (rounded > hi) {
            return hi;
        }
        return rounded;
    }

    public static int bcfgPct(String key) {
        Object raw = Vars.get("bliss::cfg::cd::" + key);
        if (raw instanceof Number n) {
            return (int) Math.round(bcfgClamp(n.doubleValue(), 0, 300, 5));
        }
        return 100;
    }

    public static int bcfgGemChanged(String gem) {
        int c = 0;
        for (String a : abilsOf(gem)) {
            if (Boolean.TRUE.equals(Vars.get("bliss::cfg::off::" + a))) {
                c++;
            } else if (Vars.isSet("bliss::cfg::cd::" + a)) {
                c++;
            }
        }
        return c;
    }

    public static int bcfgEditedGems() {
        int c = 0;
        for (String gem : GEMS) {
            if (Boolean.TRUE.equals(Vars.get("bliss::cfg::gemoff::" + gem))) {
                c++;
            } else if (bcfgGemChanged(gem) > 0) {
                c++;
            }
        }
        return c;
    }

    private static String bcfgGemTip(String gem) {
        StringBuilder t = new StringBuilder(
                Vars.getTempString("-bcfg::gemname::" + gem, gem));
        if (Boolean.TRUE.equals(Vars.get("bliss::cfg::gemoff::" + gem))) {
            t.append(" &8(&cᴅɪꜱᴀʙʟᴇᴅ&8)");
        }
        t.append("\n&8&m                          ");
        for (String a : abilsOf(gem)) {
            String s = Boolean.TRUE.equals(Vars.get("bliss::cfg::off::" + a))
                    ? "&c✘" : "&a✔";
            int pct = bcfgPct(a);
            t.append("\n").append(s).append(" &f")
                    .append(Vars.getTempString("-bcfg::name::" + a, a))
                    .append("\n   ").append(bcfgBar(pct))
                    .append(" &7").append(pct).append("%");
        }
        t.append("\n&8&m                          \n&6» ᴄʟɪᴄᴋ ᴛᴏ ᴇᴅɪᴛ");
        return t.toString();
    }

    public static String bcfgKeyOf(String cooldown) {
        return ConfigTuning.keyOf(cooldown);
    }

    public static Player bcfgPlayer(String id) {
        return ConfigTuning.playerById(id);
    }

    public static boolean bcfgAbilBlocked(String abil) {
        return ConfigTuning.abilityBlocked(abil);
    }

    public static boolean bcfgBlocked(String cooldown) {
        return ConfigTuning.blocked(cooldown);
    }

    public static double bcfgScale(String cooldown, double ms) {
        return ConfigTuning.scale(cooldown, ms);
    }

    // Binding Vow tuning accessors
    public static boolean bvEnabled() {
        return !Boolean.TRUE.equals(Vars.get("bliss::cfg::vow::off"));
    }

    public static long bvCooldownMs() {
        double cd = asDouble(Vars.get("bliss::cfg::vow::cd"), 60.0);
        double ms = cd * 1000.0;
        Object global = Vars.get("bliss::cfg::globalcd");
        if (global instanceof Number n) {
            ms = ms * n.doubleValue() / 100.0;
        }
        return (long) Math.floor(ms);
    }

    public static double bvChargeMult() {
        return asDouble(Vars.get("bliss::cfg::vow::charge"), 100.0) / 100.0;
    }

    public static double bvDmgMult() {
        return asDouble(Vars.get("bliss::cfg::vow::dmg"), 100.0) / 100.0;
    }

    public static double bvBoomMult() {
        return asDouble(Vars.get("bliss::cfg::vow::boom"), 100.0) / 100.0;
    }

    public static List<Player> bvHolders() {
        List<Player> out = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            for (ItemStack item : p.getInventory().getContents()) {
                if (item != null && "VowGem".equals(Bliss.getGem(item))) {
                    out.add(p);
                    break;
                }
            }
        }
        return out;
    }

    // ==================================================================
    // Options.sk live toggle registry
    // ==================================================================

    private static String bcfgOptCatName(String cat) {
        return switch (cat) {
            case "general" -> "&f⚙ &fɢᴇɴᴇʀᴀʟ";
            case "gems" -> "&d✦ &fɢᴇᴍ ᴀʙɪʟɪᴛɪᴇꜱ";
            case "fireball" -> "&c🔥 &fꜰɪʀᴇʙᴀʟʟꜱ";
            case "items" -> "&e⛏ &fɪᴛᴇᴍꜱ";
            default -> "&b🌍 &fᴡᴏʀʟᴅ";
        };
    }

    private static List<String> bcfgOptIdsOf(String cat) {
        return switch (cat) {
            case "general" -> List.of("multiplegems", "mergedenergy", "mergedbreak");
            case "gems" -> List.of("dolphingrace", "itemtagtrack", "bloodthorns",
                    "fireshower", "fluxmobs", "fluxdamage", "goldinv",
                    "goldremove", "goldcopykill", "goldcopyenergy",
                    "goldreturn", "goldlock", "goldresetdeath");
            case "fireball" -> List.of("fbtrail", "fbfx", "fbgrief");
            case "items" -> List.of("macecraft", "macegui", "egggui");
            default -> List.of("villagers", "motd", "tradeannounce");
        };
    }

    private static List<String> bcfgOptIds() {
        List<String> all = new ArrayList<>();
        for (String cat : OPT_CATS) {
            all.addAll(bcfgOptIdsOf(cat));
        }
        return all;
    }

    private static String bcfgOptInfo(String id) {
        return switch (id) {
            case "multiplegems" -> "Hold multiple gems;;Players may carry more than one gem";
            case "mergedenergy" -> "Merged gem uses player energy;;Cooldowns match their normal gem";
            case "mergedbreak" -> "Merged gem can break;;At 0 energy the merged gem stops working";
            case "dolphingrace" -> "Speed: dolphin's grace;;Given when boots are taken off";
            case "itemtagtrack" -> "Strength: item-tag bounty;;Bounty tracks with item tags, not heads";
            case "bloodthorns" -> "Strength: blood thorns;;Removed by Bliss in progression 3";
            case "fireshower" -> "Fire: meteor shower;;Removed by Bliss in progression 4";
            case "fluxmobs" -> "Flux: ground hits mobs;;Ground ability works on non-players";
            case "fluxdamage" -> "Flux: ground damage;;Ground ability deals damage";
            case "goldinv" -> "Gold: effects from inventory;;Can lag with lots of gold gems";
            case "goldremove" -> "Gold: remove victim gem on harvest;;ON = removes victim gem; OFF = copies power only";
            case "goldcopykill" -> "Gold: kill victim in copy mode;;In copy mode, let the lethal hit kill the victim";
            case "goldcopyenergy" -> "Gold: drain energy in copy mode;;In non-lethal copy mode, drain 1 victim energy";
            case "goldreturn" -> "Gold: return gem on harvester death;;Returns removed victim gems when harvester dies";
            case "goldlock" -> "Gold: lock victim gem;;Blocks removed-gem victims from picking up new gems";
            case "goldresetdeath" -> "Gold: reset gold gem on death;;Clears harvested fragments when holder dies";
            case "fbtrail" -> "Fireball trail;;Spiral particles while it flies";
            case "fbfx" -> "Fireball explosion VFX;;Big sphere / tendril effect on impact";
            case "fbgrief" -> "Fireballs break blocks;;Off = explosions keep the terrain";
            case "macecraft" -> "Mace crafting;;Allow crafting the mace";
            case "macegui" -> "Mace in containers;;Allow storing the mace in chests";
            case "egggui" -> "Dragon egg in containers;;Allow storing the egg in chests";
            case "villagers" -> "Protect normal villagers;;Villagers can't be hurt";
            case "motd" -> "Bliss server MOTD;;Show the Bliss MOTD in the server list";
            case "tradeannounce" -> "Announce trading vows;;Broadcast when two players trade";
            default -> id + ";;";
        };
    }

    private static String bcfgOptName(String id) {
        String[] parts = bcfgOptInfo(id).split(";;", -1);
        return bcfgSc("&f" + parts[0]);
    }

    private static String bcfgOptDesc(String id) {
        String[] parts = bcfgOptInfo(id).split(";;", -1);
        return parts.length > 1 ? parts[1] : "";
    }

    public static boolean bcfgOptGet(String id) {
        Object v = switch (id) {
            case "multiplegems" -> Vars.getTemp("-Options::MultipleGems");
            case "mergedenergy" -> Vars.getTemp("-Options::Merged::UsePlayerEnergy");
            case "mergedbreak" -> Vars.getTemp("-Options::Merged::CanBreak");
            case "dolphingrace" -> Vars.getTemp("-speed::dolphingrace");
            case "itemtagtrack" -> Vars.getTemp("-strength::bountyhunter::itemtagtrack");
            case "bloodthorns" -> Vars.getTemp("-strength::bloodthorns");
            case "fireshower" -> Vars.getTemp("-fire::shower");
            case "fluxmobs" -> Vars.getTemp("-Options::FluxGroundForNonPlayers");
            case "fluxdamage" -> Vars.getTemp("-Options::FluxGroundDamage");
            case "goldinv" -> Vars.getTemp("-Gold::Effects::INV");
            case "goldremove" -> Vars.getTemp("-Options::GoldGem::RemoveVictimGem");
            case "goldcopykill" -> Vars.getTemp("-Options::GoldGem::KillVictimInCopyMode");
            case "goldcopyenergy" -> Vars.getTemp("-Options::GoldGem::DrainVictimEnergyInCopyMode");
            case "goldreturn" -> Vars.getTemp("-Options::GoldGem::ReturnGemOnHarvesterDeath");
            case "goldlock" -> Vars.getTemp("-Options::GoldGem::LockVictimGem");
            case "goldresetdeath" -> Vars.getTemp("-Options::GoldGem::ResetGoldGemOnDeath");
            case "fbtrail" -> Vars.getTemp("-Options::Fireball::Trail");
            case "fbfx" -> Vars.getTemp("-Options::Fireball::ExplosionFX");
            case "fbgrief" -> Vars.getTemp("-Options::Fireball::BreakBlocks");
            case "macecraft" -> Vars.getTemp("-mace::crafting");
            case "macegui" -> Vars.getTemp("-mace::gui");
            case "egggui" -> Vars.getTemp("-dragon::egggui");
            case "villagers" -> Vars.getTemp("-protect::normal::villager");
            case "motd" -> Vars.get("BlissMotd");
            case "tradeannounce" -> Vars.getTemp("-Vows::trade::announce");
            default -> null;
        };
        return Boolean.TRUE.equals(v);
    }

    public static void bcfgOptSet(String id, boolean v) {
        switch (id) {
            case "multiplegems" -> Vars.setTemp("-Options::MultipleGems", v);
            case "mergedenergy" -> {
                Vars.setTemp("-Options::Merged::UsePlayerEnergy", v);
                Vars.deleteTemp("-mg::energy::*");
            }
            case "mergedbreak" -> {
                Vars.setTemp("-Options::Merged::CanBreak", v);
                Vars.deleteTemp("-mg::energy::*");
            }
            case "dolphingrace" -> Vars.setTemp("-speed::dolphingrace", v);
            case "itemtagtrack" -> Vars.setTemp("-strength::bountyhunter::itemtagtrack", v);
            case "bloodthorns" -> Vars.setTemp("-strength::bloodthorns", v);
            case "fireshower" -> Vars.setTemp("-fire::shower", v);
            case "fluxmobs" -> Vars.setTemp("-Options::FluxGroundForNonPlayers", v);
            case "fluxdamage" -> Vars.setTemp("-Options::FluxGroundDamage", v);
            case "goldinv" -> Vars.setTemp("-Gold::Effects::INV", v);
            case "goldremove" -> setGoldHarvestOption("-Options::GoldGem::RemoveVictimGem",
                    "gold-gem.harvest.remove-victim-gem", v);
            case "goldcopykill" -> setGoldHarvestOption("-Options::GoldGem::KillVictimInCopyMode",
                    "gold-gem.harvest.kill-victim-in-copy-mode", v);
            case "goldcopyenergy" -> setGoldHarvestOption("-Options::GoldGem::DrainVictimEnergyInCopyMode",
                    "gold-gem.harvest.drain-victim-energy-in-copy-mode", v);
            case "goldreturn" -> setGoldHarvestOption("-Options::GoldGem::ReturnGemOnHarvesterDeath",
                    "gold-gem.harvest.return-gem-on-harvester-death", v);
            case "goldlock" -> setGoldHarvestOption("-Options::GoldGem::LockVictimGem",
                    "gold-gem.harvest.lock-victim-gem", v);
            case "goldresetdeath" -> setGoldHarvestOption("-Options::GoldGem::ResetGoldGemOnDeath",
                    "gold-gem.harvest.reset-gold-gem-on-death", v);
            case "fbtrail" -> Vars.setTemp("-Options::Fireball::Trail", v);
            case "fbfx" -> Vars.setTemp("-Options::Fireball::ExplosionFX", v);
            case "fbgrief" -> Vars.setTemp("-Options::Fireball::BreakBlocks", v);
            case "macecraft" -> Vars.setTemp("-mace::crafting", v);
            case "macegui" -> Vars.setTemp("-mace::gui", v);
            case "egggui" -> Vars.setTemp("-dragon::egggui", v);
            case "villagers" -> Vars.setTemp("-protect::normal::villager", v);
            case "motd" -> Vars.set("BlissMotd", v);
            case "tradeannounce" -> Vars.setTemp("-Vows::trade::announce", v);
            default -> { }
        }
    }

    private static void setGoldHarvestOption(String tempKey, String configPath, boolean value) {
        Vars.setTemp(tempKey, value);
        BlissMP plugin = BlissMP.getInstance();
        if (plugin != null && plugin.getConfigManager() != null) {
            plugin.getConfig().set(configPath, value);
            plugin.saveConfig();
        }
    }

    private static void bcfgSnapshotDefaults() {
        for (String id : bcfgOptIds()) {
            if (!Vars.isTempSet("-bcfgdef::" + id)) {
                Vars.setTemp("-bcfgdef::" + id, bcfgOptGet(id));
            }
        }
    }

    private static void bcfgApplyOptions() {
        for (String id : bcfgOptIds()) {
            Object saved = Vars.get("bliss::cfg::opt::" + id);
            if (saved instanceof Boolean b) {
                bcfgOptSet(id, b);
            }
        }
    }

    private static void bcfgResetOptions(String cat) {
        List<String> ids = "all".equals(cat) ? bcfgOptIds() : bcfgOptIdsOf(cat);
        for (String id : ids) {
            Vars.delete("bliss::cfg::opt::" + id);
            Object def = Vars.getTemp("-bcfgdef::" + id);
            if (def instanceof Boolean b) {
                bcfgOptSet(id, b);
            }
        }
    }

    private static String bcfgOptCount(String cat) {
        int on = 0;
        int all = 0;
        for (String id : bcfgOptIdsOf(cat)) {
            all++;
            if (bcfgOptGet(id)) {
                on++;
            }
        }
        return "&f" + on + "&8/&f" + all;
    }

    // ==================================================================
    // Hub Chest GUIs (/bmenu)
    // ==================================================================

    private static String bhubData(String id) {
        return switch (id) {
            case "eclipsefang" -> "&5&lEclipse Fang;;Mythic sword, heavy particles;;eclipsefang give";
            case "tempestreaver" -> "&b&lTempest Reaver;;Lightning sword;;tempestreaver give";
            case "soulreaper" -> "&8&lSoulreaper;;Custom mace;;soulreaper give";
            case "frostbrand" -> "&3&lFrostbrand;;Frost netherite sword;;frostbrand give";
            case "megamace" -> "&6&lMega Mace;;Smash, mega smash, mega leap;;megamace give";
            case "phasingsword" -> "&d&lPhasing Sword;;Phase dash, strike, cloak;;phasingsword give";
            case "pullrod" -> "&e&lDivine Rod;;Pulls players onto you;;pullrod give";
            case "slop" -> "&f&lSlop Items;;Supernova, Cataclysm, Aurora Wand;;slop give";
            case "mythic" -> "&a&lMythics Pack;;Voidrender, Emberheart, Scythe;;mythic give";
            case "armorset" -> "&9&lArmor Sets;;Wraithplate, Dragonscale, Frostweave;;armorset give";
            case "cosmosgem" -> "&8&lCosmos Gem;;Obsidian core, dome, dash;;cosmosgem give";
            case "eggroll" -> "&5&lDragon Egg Roll;;Pick a random egg holder;;eggroll";
            case "honoredone" -> "&5&lHonored One;;Event controls;;blissdev assessment honoredone";
            case "compass" -> "&e&lHonored Compass;;Track the Honored One;;blissdev assessment compass";
            case "prophet" -> "&d&lProphet;;Toggle the sculk soul back particles;;prophet";
            case "delprophet" -> "&7&lRemove Prophet;;Turn the particles off;;delprophet";
            case "balance" -> "&f&lBalance;;Flower particle show;;balance";
            case "wisps" -> "&b&lWisps;;Wisp controls;;blissdev wisps";
            case "rules" -> "&e&lRules;;Show the server rules;;rules";
            case "discord" -> "&9&lDiscord;;Show the discord link;;discord";
            case "bliss" -> "&6&lBliss;;Open the /bliss command;;bliss";
            case "withdraw" -> "&a&lWithdraw;;Withdraw a gem;;withdraw";
            case "explosionpower" -> "&c&lExplosion Power;;Check the explosion damage percent;;explosionpower";
            case "cd" -> "&a&lReset My Cooldowns;;Clears your own cooldowns;;cd";
            case "menu" -> "&6&lGems Chest;;Open the gems chest menu;;menu";
            default -> "&7" + id + ";;;;";
        };
    }

    private static String bhubField(String id, int n) {
        String[] parts = bhubData(id).split(";;", -1);
        int idx = n - 1;
        return idx >= 0 && idx < parts.length ? parts[idx] : "";
    }

    private static List<String> bhubIds(String tab) {
        if ("mythics".equals(tab)) {
            return List.of("eclipsefang", "tempestreaver", "soulreaper",
                    "frostbrand", "megamace", "phasingsword", "pullrod",
                    "slop", "mythic", "armorset", "cosmosgem");
        }
        if ("events".equals(tab)) {
            return List.of("eggroll", "honoredone", "compass", "prophet",
                    "delprophet", "balance", "wisps");
        }
        return List.of("rules", "discord", "bliss", "withdraw", "menu",
                "explosionpower", "cd");
    }

    private static int bhubMergedCount() {
        int n = 0;
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (Vars.isSet("MergedGem::" + p.getUniqueId())) {
                n++;
            }
        }
        return n;
    }

    private static ItemStack bhubIcon(String id) {
        Material mat = switch (id) {
            case "eclipsefang" -> Material.NETHERITE_SWORD;
            case "tempestreaver" -> Material.TRIDENT;
            case "soulreaper", "megamace" -> Material.MACE;
            case "frostbrand" -> Material.DIAMOND_SWORD;
            case "phasingsword" -> Material.IRON_SWORD;
            case "pullrod" -> Material.FISHING_ROD;
            case "slop" -> Material.BLAZE_ROD;
            case "mythic" -> Material.NETHER_STAR;
            case "armorset" -> Material.NETHERITE_CHESTPLATE;
            case "cosmosgem" -> Material.OBSIDIAN;
            case "eggroll" -> Material.DRAGON_EGG;
            case "honoredone" -> Material.GOLDEN_HELMET;
            case "compass" -> Material.COMPASS;
            case "prophet" -> Material.SCULK_CATALYST;
            case "delprophet" -> Material.SCULK;
            case "balance" -> Material.PINK_PETALS;
            case "wisps" -> Material.ECHO_SHARD;
            case "rules" -> Material.BOOK;
            case "discord" -> Material.WRITABLE_BOOK;
            case "bliss", "astra" -> Material.AMETHYST_SHARD;
            case "withdraw", "wealth" -> Material.EMERALD;
            case "explosionpower" -> Material.TNT;
            case "cd" -> Material.CLOCK;
            case "menu" -> Material.CHEST;
            case "puff" -> Material.FEATHER;
            case "speed" -> Material.SUGAR;
            case "flux" -> Material.PRISMARINE_CRYSTALS;
            case "strength" -> Material.REDSTONE;
            case "fire" -> Material.BLAZE_POWDER;
            case "life" -> Material.PINK_DYE;
            case "gold" -> Material.GOLD_INGOT;
            default -> Material.PAPER;
        };
        return new ItemStack(mat);
    }

    private static Inventory bhubGui(Player p, String page) {
        String u = p.getUniqueId().toString();
        Vars.deleteTemp("-bhub::act::" + u + "::*");
        Vars.deleteTemp("-bhub::alt::" + u + "::*");
        Inventory g = Bukkit.createInventory(null, 54,
                Text.mm("<##FFD773>&lʙʟɪꜱꜱ &8» &f&l" + bcfgSc(page)));
        ItemStack gray = blankPane(Material.GRAY_STAINED_GLASS_PANE);
        ItemStack yellow = blankPane(Material.YELLOW_STAINED_GLASS_PANE);
        ItemStack orange = blankPane(Material.ORANGE_STAINED_GLASS_PANE);
        for (int i = 0; i <= 53; i++) {
            g.setItem(i, gray);
        }
        for (int i = 1; i <= 7; i++) {
            g.setItem(i, yellow);
            g.setItem(i + 45, yellow);
        }
        g.setItem(0, orange);
        g.setItem(8, orange);
        g.setItem(45, orange);
        g.setItem(53, orange);
        return g;
    }

    private static ItemStack blankPane(Material mat) {
        ItemStack stack = new ItemStack(mat);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.displayName(Component.text(" "));
            stack.setItemMeta(meta);
        }
        return stack;
    }

    private static void bhubSet(Player p, Inventory g, int slot, ItemStack item,
                                String act, String alt) {
        g.setItem(slot, item);
        String u = p.getUniqueId().toString();
        Vars.setTemp("-bhub::act::" + u + "::" + slot, act);
        if (alt != null && !alt.isEmpty()) {
            Vars.setTemp("-bhub::alt::" + u + "::" + slot, alt);
        }
    }

    private static void bhubSet(Player p, Inventory g, int slot, ItemStack item,
                                String act) {
        bhubSet(p, g, slot, item, act, "");
    }

    private static void bhubShow(Player p, Inventory g) {
        Vars.setTemp("-bhub::gui::" + p.getUniqueId(), g);
        p.openInventory(g);
        p.playSound(p.getLocation(), "ui.button.click", 0.3f, 1.6f);
    }

    private static List<Component> bhubLore(String desc, String click) {
        List<Component> out = new ArrayList<>();
        for (String line : desc.split("\\|", -1)) {
            out.add(Text.mm("&7" + bcfgSc(line)));
        }
        out.add(Component.empty());
        out.add(Text.mm("&8» &7" + bcfgSc(click)));
        return out;
    }

    private static ItemStack bhubBtn(ItemStack base, String name,
                                     String desc, String click) {
        ItemStack r = base.clone();
        r.setAmount(1);
        ItemMeta meta = r.getItemMeta();
        if (meta != null) {
            meta.displayName(Text.mm(bcfgSc(name)));
            meta.lore(bhubLore(desc, click));
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS);
            r.setItemMeta(meta);
        }
        return r;
    }

    private static ItemStack bhubBtn(Material mat, String name, String desc) {
        return bhubBtn(new ItemStack(mat), name, desc, "click to open");
    }

    private static ItemStack bhubBtn(Material mat, String name,
                                     String desc, String click) {
        return bhubBtn(new ItemStack(mat), name, desc, click);
    }

    private static ItemStack bhubBtn(ItemStack base, String name, String desc) {
        return bhubBtn(base, name, desc, "click to open");
    }

    private static ItemStack bhubReal(ItemStack base, String desc,
                                      String click) {
        ItemStack r = base.clone();
        r.setAmount(1);
        ItemMeta meta = r.getItemMeta();
        if (meta != null) {
            meta.lore(bhubLore(desc, click));
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
            r.setItemMeta(meta);
        }
        return r;
    }

    private static void bhubFrame(Player p, Inventory g, boolean back) {
        if (back) {
            bhubSet(p, g, 45, bhubBtn(Material.ARROW, "&f&lback",
                    "go back to the main menu.", "click to go back"), "tab:home");
        }
        bhubSet(p, g, 49, bhubBtn(Material.BARRIER, "<##FF686F>&lclose",
                "close this menu.", "click to close"), "close");
    }

    /** Skript {@code bhubOpen(p, tab)} — main entry point called from {@code /blissdev bmenu}. */
    public static void bhubOpen(Player p, String tab) {
        String t = tab == null ? "home" : tab;
        switch (t) {
            case "cooldowns" -> bcfgGlobalDialog(p);
            case "merged" -> mergedDialog(p);
            case "config" -> bcfgOptionsHome(p);
            case "gems" -> bhubGems(p);
            case "mythics" -> bhubMythics(p);
            case "events", "server" -> bhubList(p, t);
            case "players" -> bhubPlayers(p);
            case "quick" -> bhubQuick(p);
            default -> bhubHome(p);
        }
    }

    public static void vowsDialog(Player p) {
        bhubOpen(p, "home");
    }

    public static void bcfgMainDialog(Player p) {
        bhubOpen(p, "home");
    }

    private static ItemStack bhubGemIcon(String gem) {
        if ("gold".equals(gem)) {
            ItemStack gold = tempItem("Bliss.Gold.Gem");
            return gold != null ? gold.clone()
                    : new ItemStack(Material.PRISMARINE_CRYSTALS);
        }
        ItemStack t2 = tempItem("gem::" + gem + "::2::10");
        if (t2 != null) {
            return t2.clone();
        }
        ItemStack i = new ItemStack(Material.PRISMARINE_SHARD);
        Object cmd = tempCompat("gem::" + gem + "::cmd");
        if (cmd instanceof Number n) {
            ItemMeta meta = i.getItemMeta();
            if (meta != null) {
                Bliss.setCustomModelData(meta, n.intValue());
                i.setItemMeta(meta);
            }
        }
        return i;
    }

    private static String bhubGemName(String gem) {
        if ("gold".equals(gem)) {
            return "&x&F&D&B&1&3&0&lɢᴏʟᴅ <##FFD773>ɢᴇᴍ";
        }
        Object name = tempCompat("gem::" + gem + "::name");
        if (name != null) {
            return name + " <##FFD773>ɢᴇᴍ";
        }
        return bcfgSc("&f&l" + gem + " gem");
    }

    private static void bhubHome(Player p) {
        Inventory g = bhubGui(p, "menu");
        int gcd = (int) Math.round(asDouble(Vars.get("bliss::cfg::globalcd"), 100.0));
        String egg = Boolean.FALSE.equals(Vars.get("bliss::cfg::dragonegg"))
                ? "<##FF686F>ᴏꜰꜰ" : "<##7CFFB2>ᴏɴ";
        String ev = "&8ɴᴏɴᴇ";
        if (Boolean.TRUE.equals(Vars.get("EnergyGames"))) {
            ev = "<##C8FFF5>ᴇɴᴇʀɢʏ ɢᴀᴍᴇꜱ";
        } else if (Boolean.TRUE.equals(Vars.get("DragonGames"))) {
            ev = "<##B36BFF>ᴅʀᴀɢᴏɴ ɢᴀᴍᴇꜱ";
        }

        ItemStack star = new ItemStack(Material.NETHER_STAR);
        ItemMeta sm = star.getItemMeta();
        if (sm != null) {
            sm.displayName(Text.mm("<##FFD773>&lʙʟɪꜱꜱ ꜱᴍᴘ"));
            sm.lore(Arrays.asList(
                    Text.mm("&7ᴀᴅᴍɪɴ ᴄᴏɴᴛʀᴏʟ ᴘᴀɴᴇʟ"),
                    Component.empty(),
                    Text.mm("&7ᴏɴʟɪɴᴇ &8» &f" + Bukkit.getOnlinePlayers().size()),
                    Text.mm("&7ɢʟᴏʙᴀʟ ᴄᴅ &8» &f" + gcd + "%"),
                    Text.mm("&7ᴇɢɢ ʙᴏɴᴜꜱ &8» " + egg),
                    Text.mm("&7ᴇᴅɪᴛᴇᴅ ɢᴇᴍꜱ &8» &f" + bcfgEditedGems() + "&8/&f9"),
                    Text.mm("&7ᴍᴇʀɢᴇᴅ ᴏɴʟɪɴᴇ &8» &f" + bhubMergedCount()),
                    Text.mm("&7ᴇᴠᴇɴᴛ &8» " + ev)));
            star.setItemMeta(sm);
        }
        bhubSet(p, g, 4, star, "none");
        bhubSet(p, g, 11, bhubBtn(bhubGemIcon("astra"), "<##E080FF>&lgems",
                "tune every gem ability's|cooldown, or give a gem."), "tab:gems");
        bhubSet(p, g, 12, bhubBtn(Material.CLOCK, "<##7CFFB2>&lglobal cooldown",
                "one slider for every|cooldown + the dragon egg."), "tab:cooldowns");
        bhubSet(p, g, 13, bhubBtn(Material.ENDER_EYE, "<##B36BFF>&lmerged gems",
                "energy, reach and who|has a merged gem."), "tab:merged");
        ItemStack my = tempItem("Bliss.Heretic.Gem");
        if (my == null) {
            my = new ItemStack(Material.NETHERITE_SWORD);
        }
        bhubSet(p, g, 14, bhubBtn(my, "<##FF686F>&lmythics",
                "mythic gems, the mega mace|and the special sets."), "tab:mythics");
        bhubSet(p, g, 15, bhubBtn(Material.BEACON, "<##FFD773>&levents",
                "honored one, egg roll,|prophet and more."), "tab:events");
        bhubSet(p, g, 20, bhubBtn(Material.PLAYER_HEAD, "<##82F3FF>&lplayers",
                "everyone online with their|gem, tier and energy."), "tab:players");
        bhubSet(p, g, 21, bhubBtn(Material.BLAZE_POWDER, "<##FFB347>&lquick actions",
                "heal, time, weather,|gamemode and cleanup."), "tab:quick");
        bhubSet(p, g, 22, bhubBtn(Material.CHEST, "<##FFE4AB>&lgems chest",
                "opens the /gems menu."), "cmd:gems");
        bhubSet(p, g, 23, bhubBtn(Material.COMPASS, "<##82F3FF>&lserver tools",
                "rules, discord, withdraw|and quick commands."), "tab:server");
        bhubSet(p, g, 24, bhubBtn(Material.COMPARATOR, "<##FFB347>&lconfig",
                "every toggle from options.sk,|sorted into pages."), "tab:config");
        bhubSet(p, g, 31, bhubBtn(Material.RECOVERY_COMPASS,
                "<##7CFFB2>&lreset all cooldowns",
                "clears every online|player's ability cooldowns."), "do:resetcds");
        bhubFrame(p, g, false);
        bhubShow(p, g);
    }

    private static void bhubGems(Player p) {
        Inventory g = bhubGui(p, "gems");
        int i = 0;
        for (String gem : GEMS) {
            if ("gold".equals(gem)) {
                continue;
            }
            if (i >= GEM_SLOTS.length) {
                break;
            }
            List<Component> lore = new ArrayList<>();
            String st = Boolean.TRUE.equals(Vars.get("bliss::cfg::gemoff::" + gem))
                    ? "<##FF686F>ᴅɪꜱᴀʙʟᴇᴅ" : "<##7CFFB2>ᴇɴᴀʙʟᴇᴅ";
            List<String> abils = abilsOf(gem);
            lore.add(Text.mm("&7ꜱᴛᴀᴛᴜꜱ &8» " + st));
            lore.add(Text.mm("&7ᴇᴅɪᴛᴇᴅ &8» &f" + bcfgGemChanged(gem)
                    + "&8/&f" + abils.size()));
            lore.add(Component.empty());
            for (String a : abils) {
                String c = Boolean.TRUE.equals(Vars.get("bliss::cfg::off::" + a))
                        ? "<##FF686F>✘ &8&m" : "<##7CFFB2>✔ &f";
                String plain = Text.strip(Vars.getTempString("-bcfg::name::" + a, a));
                lore.add(Text.mm(c + plain + " &8» &7" + bcfgPct(a) + "%"));
            }
            lore.add(Component.empty());
            lore.add(Text.mm("&8» &7ʟᴇꜰᴛ ᴄʟɪᴄᴋ ᴛᴏ ᴇᴅɪᴛ"));
            lore.add(Text.mm("&8» &7ʀɪɢʜᴛ ᴄʟɪᴄᴋ ꜰᴏʀ ᴀ ᴛɪᴇʀ 2 ɢᴇᴍ"));

            ItemStack it = bhubGemIcon(gem).clone();
            it.setAmount(1);
            ItemMeta meta = it.getItemMeta();
            if (meta != null) {
                meta.displayName(Text.mm(bhubGemName(gem)));
                meta.lore(lore);
                meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
                it.setItemMeta(meta);
            }
            bhubSet(p, g, GEM_SLOTS[i++], it, "gem:" + gem, "givegem:" + gem);
        }
        int gcd = (int) Math.round(asDouble(Vars.get("bliss::cfg::globalcd"), 100.0));
        bhubSet(p, g, 22, bhubBtn(Material.AMETHYST_CLUSTER,
                "<##E080FF>&lgem overview",
                "edited gems: &f" + bcfgEditedGems()
                        + "&8/&f8|&7global cooldown: &f" + gcd + "%",
                "click for the global slider"), "tab:cooldowns");
        bhubSet(p, g, 20, bhubBtn(Material.CHEST, "<##FFE4AB>&lgems chest",
                "opens the /gems menu."), "cmd:gems");
        bhubSet(p, g, 24, bhubBtn(Material.ENDER_EYE, "<##B36BFF>&lmerged gems",
                "merged gem settings."), "tab:merged");
        bhubFrame(p, g, true);
        bhubShow(p, g);
    }

    private static ItemStack bhubMythicItem(String key) {
        return switch (key) {
            case "gold" -> tempItem("Bliss.Gold.Gem");
            case "awakened" -> {
                ItemStack awk = Vars.getItem("Bliss.AwakenedGoldGem");
                yield awk != null ? awk : tempItem("Bliss.Gold.Full.Gem");
            }
            case "heretic" -> tempItem("Bliss.Heretic.Gem");
            case "auratus" -> tempItem("Bliss.Auratus.Gem");
            case "firevow" -> tempItem("Bliss.Fire.Vow");
            case "pedge" -> tempItem("item::PEdgeItem");
            case "megamace" -> Vars.getItem("Mega::Mace");
            default -> null;
        };
    }

    private static ItemStack bhubOgItem(String piece) {
        Material mat;
        String n;
        switch (piece) {
            case "helmet" -> { mat = Material.NETHERITE_HELMET; n = "ʜᴇʟᴍᴇᴛ"; }
            case "chestplate" -> { mat = Material.NETHERITE_CHESTPLATE; n = "ᴄʜᴇꜱᴛᴘʟᴀᴛᴇ"; }
            case "leggings" -> { mat = Material.NETHERITE_LEGGINGS; n = "ʟᴇɢɢɪɴɢꜱ"; }
            case "boots" -> { mat = Material.NETHERITE_BOOTS; n = "ʙᴏᴏᴛꜱ"; }
            case "sword" -> { mat = Material.NETHERITE_SWORD; n = "ꜱᴡᴏʀᴅ"; }
            default -> { mat = Material.NETHERITE_AXE; n = "ᴀxᴇ"; }
        }
        ItemStack i = new ItemStack(mat);
        if ("sword".equals(piece) || "axe".equals(piece)) {
            i.addUnsafeEnchantment(Enchantment.SHARPNESS, 5);
        } else {
            i.addUnsafeEnchantment(Enchantment.PROTECTION, 4);
        }
        if ("boots".equals(piece)) {
            i.addUnsafeEnchantment(Enchantment.FEATHER_FALLING, 4);
        }
        i.addUnsafeEnchantment(Enchantment.UNBREAKING, 3);
        i.addUnsafeEnchantment(Enchantment.MENDING, 1);
        ItemMeta meta = i.getItemMeta();
        if (meta != null) {
            meta.displayName(Text.mm("<##7A5C4F>&lᴏʀɪɢɪɴᴀʟ <##A08779>&l" + n));
            meta.lore(List.of(
                    Text.mm("&8ᴛʜᴇ ꜰɪʀꜱᴛ ᴏꜰ ɪᴛꜱ ᴋɪɴᴅ"),
                    Text.mm("<##A08779>ᴏʀɪɢɪɴᴀʟ ɴᴇᴛʜᴇʀɪᴛᴇ ꜱᴇᴛ")));
            i.setItemMeta(meta);
        }
        return i;
    }

    private static void bhubOgSet(Player p) {
        for (String piece : List.of("helmet", "chestplate", "leggings",
                "boots", "sword", "axe")) {
            p.getInventory().addItem(bhubOgItem(piece));
        }
    }

    private static ItemStack bhubEgItem(String piece) {
        return switch (piece) {
            case "helmet" -> EnergyGamesFeature.getEnergyHelmet();
            case "chestplate" -> EnergyGamesFeature.getEnergyChestplate();
            case "leggings" -> EnergyGamesFeature.getEnergyLeggings();
            default -> EnergyGamesFeature.getEnergyBoots();
        };
    }

    private static ItemStack bhubPiece(ItemStack base, String setname) {
        ItemStack r = base.clone();
        r.setAmount(1);
        ItemMeta meta = r.getItemMeta();
        if (meta != null) {
            List<Component> lore = meta.lore() != null
                    ? new ArrayList<>(meta.lore()) : new ArrayList<>();
            if (!lore.isEmpty()) {
                lore.add(Component.empty());
            }
            lore.add(Text.mm("&7ᴘᴀʀᴛ ᴏꜰ ᴛʜᴇ " + setname));
            lore.add(Component.empty());
            lore.add(Text.mm("&8» &7ʟᴇꜰᴛ ᴄʟɪᴄᴋ ᴛᴏ ɢᴇᴛ ᴛʜɪꜱ ᴘɪᴇᴄᴇ"));
            lore.add(Text.mm("&8» &7ʀɪɢʜᴛ ᴄʟɪᴄᴋ ꜰᴏʀ ᴛʜᴇ ᴡʜᴏʟᴇ ꜱᴇᴛ"));
            meta.lore(lore);
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
            r.setItemMeta(meta);
        }
        return r;
    }

    private static void bhubMythics(Player p) {
        Inventory g = bhubGui(p, "mythics");
        int[] gs = {10, 11, 12, 14, 15, 16};
        String[] keys = {"gold", "awakened", "heretic", "auratus", "firevow", "pedge"};
        String[] desc = {
                "the gold mythic gem.",
                "the awakened gold gem.",
                "the heretic mythic gem.",
                "the auratus mythic gem.",
                "the fireball binding vow gem.",
                "the prismatic edge blade."
        };
        for (int i = 0; i < keys.length; i++) {
            ItemStack it = bhubMythicItem(keys[i]);
            if (it != null) {
                bhubSet(p, g, gs[i], bhubReal(it, desc[i], "click to get it"),
                        "item:" + keys[i]);
            }
        }
        String egn = "<##C8FFF5>ᴇɴᴇʀɢʏ ɢᴀᴍᴇꜱ ꜱᴇᴛ";
        int[] es = {20, 21, 23, 24};
        String[] ePieces = {"helmet", "chestplate", "leggings", "boots"};
        for (int i = 0; i < ePieces.length; i++) {
            bhubSet(p, g, es[i], bhubPiece(bhubEgItem(ePieces[i]), egn),
                    "piece:eg:" + ePieces[i], "do:egset");
        }
        String ogn = "<##A08779>ᴏʀɪɢɪɴᴀʟ ɴᴇᴛʜᴇʀɪᴛᴇ ꜱᴇᴛ";
        int[] os = {29, 30, 32, 33, 39, 41};
        String[] oPieces = {"helmet", "chestplate", "leggings", "boots", "sword", "axe"};
        for (int i = 0; i < oPieces.length; i++) {
            bhubSet(p, g, os[i], bhubPiece(bhubOgItem(oPieces[i]), ogn),
                    "piece:og:" + oPieces[i], "do:ogset");
        }
        ItemStack mace = Vars.getItem("Mega::Mace");
        if (mace != null) {
            bhubSet(p, g, 40, bhubReal(mace,
                    "smash, mega smash and|mega leap.", "click to get it"),
                    "item:megamace");
        }
        bhubFrame(p, g, true);
        bhubShow(p, g);
    }

    private static void bhubPlayers(Player p) {
        Inventory g = bhubGui(p, "players");
        int idx = 0;
        for (Player t : Bukkit.getOnlinePlayers()) {
            if (idx >= PLAYER_SLOTS.length) {
                break;
            }
            List<Component> lore = new ArrayList<>();
            int s = tvGemSlot(t);
            if (s >= 0) {
                ItemStack gi = t.getInventory().getItem(s);
                String gem = Bliss.getGem(gi);
                Integer energy = Bliss.getEnergy(gi);
                lore.add(Text.mm("&7ɢᴇᴍ &8» "
                        + bhubGemName(gem != null ? gem : "")));
                lore.add(Text.mm("&7ᴛɪᴇʀ &8» &f" + Bliss.getTier(gi)));
                lore.add(Text.mm("&7ᴇɴᴇʀɢʏ &8» &f"
                        + (energy != null ? energy : 0)));
            } else {
                lore.add(Text.mm("&7ɢᴇᴍ &8» &8ɴᴏɴᴇ"));
            }
            if (Vars.isSet("MergedGem::" + t.getUniqueId())) {
                lore.add(Text.mm("&7ᴍᴇʀɢᴇᴅ &8» <##B36BFF>ʏᴇꜱ"));
            }
            double maxHp = t.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH) != null
                    ? t.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH).getValue()
                    : 20.0;
            lore.add(Text.mm("&7ʜᴇᴀʟᴛʜ &8» &c" + Math.round(t.getHealth())
                    + "&8/&c" + Math.round(maxHp)));
            lore.add(Text.mm("&7ᴡᴏʀʟᴅ &8» &f" + t.getWorld().getName()));
            lore.add(Component.empty());
            lore.add(Text.mm("&8» &7ʟᴇꜰᴛ ᴄʟɪᴄᴋ ᴛᴏ ᴛᴇʟᴇᴘᴏʀᴛ"));
            lore.add(Text.mm("&8» &7ʀɪɢʜᴛ ᴄʟɪᴄᴋ ᴛᴏ ᴏᴘᴇɴ ᴛʜᴇɪʀ ɪɴᴠᴇɴᴛᴏʀʏ"));

            ItemStack head = new ItemStack(Material.PLAYER_HEAD);
            ItemMeta meta = head.getItemMeta();
            if (meta instanceof SkullMeta skull) {
                skull.setOwningPlayer(t);
                skull.displayName(Text.mm("<##82F3FF>&l" + t.getName()));
                skull.lore(lore);
                head.setItemMeta(skull);
            }
            bhubSet(p, g, PLAYER_SLOTS[idx++], head,
                    "tp:" + t.getUniqueId(), "inv:" + t.getUniqueId());
        }
        bhubFrame(p, g, true);
        bhubShow(p, g);
    }

    private static void bhubQuick(Player p) {
        Inventory g = bhubGui(p, "quick actions");
        bhubSet(p, g, 11, bhubBtn(Material.GOLDEN_APPLE, "<##FF686F>&lheal + feed",
                "full health, hunger|and no fire.", "click to heal"), "do:heal");
        bhubSet(p, g, 12, bhubBtn(Material.SUNFLOWER, "<##FFD773>&lday",
                "set the time to morning.", "click to set"), "do:day");
        bhubSet(p, g, 13, bhubBtn(Material.CLOCK, "<##B36BFF>&lnight",
                "set the time to night.", "click to set"), "do:night");
        bhubSet(p, g, 14, bhubBtn(Material.WATER_BUCKET, "<##82F3FF>&lclear weather",
                "stop the rain and storms.", "click to clear"), "do:weather");
        bhubSet(p, g, 15, bhubBtn(Material.GRASS_BLOCK, "<##7CFFB2>&lgamemode",
                "swap between creative|and survival.", "click to swap"), "do:gm");
        bhubSet(p, g, 21, bhubBtn(Material.HOPPER, "<##FFB347>&lclear ground items",
                "removes every dropped item|in your world.", "click to clear"), "do:items");
        bhubSet(p, g, 22, bhubBtn(Material.RECOVERY_COMPASS,
                "<##7CFFB2>&lreset all cooldowns",
                "clears every online|player's ability cooldowns.",
                "click to reset"), "do:resetcds");
        bhubSet(p, g, 23, bhubBtn(Material.CLOCK, "<##FFE4AB>&lreset my cooldowns",
                "clears only your own|cooldowns.", "click to reset"), "cmd:cd");
        bhubFrame(p, g, true);
        bhubShow(p, g);
    }

    private static void bhubList(Player p, String tab) {
        String page = "server".equals(tab) ? "server tools" : "events";
        Inventory g = bhubGui(p, page);
        List<String> ids = bhubIds(tab);
        for (int i = 0; i < ids.size() && i < HUB_LIST_SLOTS.length; i++) {
            String id = ids.get(i);
            ItemStack it = bhubBtn(bhubIcon(id), bhubField(id, 1),
                    bhubField(id, 2) + ".", "click to run");
            bhubSet(p, g, HUB_LIST_SLOTS[i], it, "cmd:" + bhubField(id, 3));
        }
        bhubFrame(p, g, true);
        bhubShow(p, g);
    }

    private static void bhubAction(Player p, String what) {
        switch (what) {
            case "heal" -> {
                if (!p.isDead()) {
                    double maxHp = p.getAttribute(
                            org.bukkit.attribute.Attribute.MAX_HEALTH) != null
                            ? p.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH)
                                    .getValue() : 20.0;
                    p.setHealth(maxHp);
                }
                p.setFoodLevel(20); // Skript 10 shanks = 20 food points
                p.setSaturation(20f);
                p.setFireTicks(0);
                bcfgMsg(p, "&a✔ Healed and fed.");
            }
            case "day" -> {
                p.getWorld().setTime(1000L); // 7:00
                bcfgMsg(p, "&a✔ It's morning.");
            }
            case "night" -> {
                p.getWorld().setTime(12000L); // 18:00
                bcfgMsg(p, "&a✔ It's night.");
            }
            case "weather" -> {
                World w = p.getWorld();
                w.setStorm(false);
                w.setThundering(false);
                bcfgMsg(p, "&a✔ Weather cleared.");
            }
            case "gm" -> {
                if (p.getGameMode() == GameMode.CREATIVE) {
                    p.setGameMode(GameMode.SURVIVAL);
                    bcfgMsg(p, "&a✔ Survival mode.");
                } else {
                    p.setGameMode(GameMode.CREATIVE);
                    bcfgMsg(p, "&a✔ Creative mode.");
                }
            }
            case "items" -> {
                int c = 0;
                for (Item item : p.getWorld().getEntitiesByClass(Item.class)) {
                    c++;
                    item.remove();
                }
                bcfgMsg(p, "&a✔ Removed &f" + c + " &aground items.");
            }
            case "resetcds" -> {
                for (Player pl : Bukkit.getOnlinePlayers()) {
                    Bliss.resetCooldown(pl);
                }
                bcfgMsg(p, "&b⟳ Reset every online player's cooldowns.");
            }
            case "egset" -> {
                EnergyGamesFeature.giveEnergySet(p);
                bcfgMsg(p, "&a✚ Gave you the Energy Games set.");
            }
            case "ogset" -> {
                bhubOgSet(p);
                bcfgMsg(p, "&a✚ Gave you the Original Netherite set.");
            }
            default -> { }
        }
    }

    private void bhubDo(Player p, String act) {
        String[] parts = act.split(":", -1);
        String kind = parts.length > 0 ? parts[0] : "";
        String val = parts.length > 1 ? parts[1] : "";
        switch (kind) {
            case "none" -> { return; }
            case "close" -> { p.closeInventory(); return; }
            case "do" -> { bhubAction(p, val); return; }
            case "piece" -> {
                String pc = parts.length > 2 ? parts[2] : "";
                if ("eg".equals(val)) {
                    p.getInventory().addItem(bhubEgItem(pc));
                } else {
                    p.getInventory().addItem(bhubOgItem(pc));
                }
                p.playSound(p.getLocation(), "entity.item.pickup", 1f, 0.8f);
                return;
            }
            case "givegem" -> {
                ItemStack t2 = tempItem("gem::" + val + "::2::10");
                if (t2 != null) {
                    ItemStack one = t2.clone();
                    one.setAmount(1);
                    p.getInventory().addItem(one);
                } else {
                    p.performCommand("bliss gem " + p.getName() + " " + val + " 2");
                }
                p.playSound(p.getLocation(), "entity.item.pickup", 1f, 0.8f);
                bcfgMsg(p, "&a✚ Gave you a tier 2 ", "ok", bhubGemName(val));
                return;
            }
            case "tp" -> {
                Player t = bcfgPlayer(val);
                if (t != null) {
                    p.closeInventory();
                    p.teleport(t);
                    bcfgMsg(p, "&a✔ Teleported to ", "ok", "&f" + t.getName());
                }
                return;
            }
            case "inv" -> {
                Player t = bcfgPlayer(val);
                if (t != null) {
                    p.closeInventory();
                    Bukkit.getScheduler().runTaskLater(plugin,
                            () -> p.openInventory(t.getInventory()), 1L);
                }
                return;
            }
            case "item" -> {
                ItemStack it = "awakened".equals(val)
                        ? buildAwakenedGoldGem("astra") : bhubMythicItem(val);
                if (it != null) {
                    ItemStack one = it.clone();
                    one.setAmount(1);
                    p.getInventory().addItem(one);
                    p.playSound(p.getLocation(), "entity.item.pickup", 1f, 0.8f);
                    bcfgMsg(p, "&a✚ Gave you ", "ok",
                            Text.serialize(Bliss.itemName(one)));
                }
                return;
            }
            case "tab" -> {
                if (List.of("home", "gems", "mythics", "events",
                        "server", "players", "quick").contains(val)) {
                    bhubOpen(p, val);
                    return;
                }
            }
            default -> { }
        }

        p.closeInventory();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline()) {
                return;
            }
            if ("tab".equals(kind)) {
                bhubOpen(p, val);
            } else if ("gem".equals(kind)) {
                bcfgGemDialog(p, val);
            } else if ("dlg".equals(kind)) {
                if ("fireball".equals(val)) {
                    bcfgVowDialog(p);
                }
            } else if ("cmd".equals(kind)) {
                String fullCmd = act.length() > 4 ? act.substring(4) : "";
                if (!fullCmd.isEmpty()) {
                    p.performCommand(fullCmd);
                }
            }
        }, 1L);
    }

    // ==================================================================
    // Native Paper 1.21.11 Dialogs
    // ==================================================================

    private static ActionButton dynButton(String label, String tooltip,
                                          String id, String snbt) {
        ActionButton.Builder b = ActionButton.builder(Text.mm(label));
        if (tooltip != null && !tooltip.isEmpty()) {
            b.tooltip(Text.mm(tooltip));
        }
        BinaryTagHolder tag = snbt != null && !snbt.isEmpty()
                ? BinaryTagHolder.binaryTagHolder(snbt) : null;
        b.action(DialogAction.customClick(Key.key(id), tag));
        return b.build();
    }

    private static ActionButton dynButton(String label, String tooltip,
                                          String id) {
        return dynButton(label, tooltip, id, null);
    }

    private static DialogInput boolInput(String key, String label,
                                         boolean initial) {
        return DialogInput.bool(key, Text.mm(label))
                .initial(initial)
                .build();
    }

    private static DialogInput rangeInput(String key, String label,
                                          float start, float end, float step,
                                          float initial, String labelFormat) {
        NumberRangeDialogInput.Builder b = DialogInput
                .numberRange(key, Text.mm(label), start, end)
                .width(250)
                .step(step)
                .initial(initial);
        if (labelFormat != null && !labelFormat.isEmpty()) {
            b.labelFormat(labelFormat);
        }
        return b.build();
    }

    private static void showMultiAction(Player p, String title, int columns,
                                        List<DialogBody> bodies,
                                        List<DialogInput> inputs,
                                        List<ActionButton> actions) {
        Dialog dialog = Dialog.create(factory -> factory.empty()
                .base(DialogBase.builder(Text.mm(title))
                        .body(bodies)
                        .inputs(inputs)
                        .build())
                .type(DialogType.multiAction(actions)
                        .columns(columns)
                        .build()));
        p.showDialog(dialog);
    }

    public static void bcfgGemDialog(Player p, String gem) {
        if (gem == null || gem.isEmpty()) {
            return;
        }
        boolean gemOn = !Boolean.TRUE.equals(Vars.get("bliss::cfg::gemoff::" + gem));
        String name = Vars.getTempString("-bcfg::gemname::" + gem, gem);
        int changed = bcfgGemChanged(gem);
        List<String> abils = abilsOf(gem);
        String info = "&7ᴄᴏᴏʟᴅᴏᴡɴꜱ ᴀʀᴇ ᴀ ᴘᴇʀᴄᴇɴᴛ ᴏꜰ ɴᴏʀᴍᴀʟ.\n"
                + "&a« ꜰᴀꜱᴛᴇʀ  &8· &f100% ɴᴏʀᴍᴀʟ &8· &cꜱʟᴏᴡᴇʀ »\n"
                + "&f50% &8· &7ʜᴀʟꜰ    &f0% &8· &7ɴᴏɴᴇ\n"
                + LINE + "\n"
                + "&7ꜱᴛᴀᴛᴜꜱ  " + bcfgOnOff(gemOn) + "  &8·  &7ᴇᴅɪᴛᴇᴅ &f"
                + changed + "&8/&f" + abils.size();

        List<DialogInput> inputs = new ArrayList<>();
        inputs.add(boolInput("gem_on",
                "&6✦ " + name + " &7ɢᴇᴍ ᴇɴᴀʙʟᴇᴅ", gemOn));
        for (String a : abils) {
            boolean on = !Boolean.TRUE.equals(Vars.get("bliss::cfg::off::" + a));
            inputs.add(boolInput("on_" + a,
                    "&6✦ &f&l" + Vars.getTempString("-bcfg::name::" + a, a), on));
            inputs.add(rangeInput("cd_" + a, "&8    ↳ &7ᴄᴏᴏʟᴅᴏᴡɴ",
                    0f, 300f, 5f, (float) bcfgPct(a), "options.percent_value"));
        }

        String gemNbt = "{gem:\"" + escSnbt(gem) + "\"}";
        List<ActionButton> actions = List.of(
                dynButton("&a&l✔ ꜱᴀᴠᴇ", "&7ᴀᴘᴘʟʏ ᴛʜᴇꜱᴇ ꜱᴇᴛᴛɪɴɢꜱ",
                        "blissdev:save_gem", gemNbt),
                dynButton("&e↺ ᴅᴇꜰᴀᴜʟᴛꜱ",
                        "&7ᴛᴜʀɴ ᴇᴠᴇʀʏᴛʜɪɴɢ ᴏɴ ᴀɴᴅ ꜱᴇᴛ\n&7ᴀʟʟ ᴄᴏᴏʟᴅᴏᴡɴꜱ ʙᴀᴄᴋ ᴛᴏ &f100%",
                        "blissdev:default_gem", gemNbt),
                dynButton("&7« ʙᴀᴄᴋ", null,
                        "blissdev:hub_tab", "{tab:\"gems\"}")
        );

        showMultiAction(p, bhubTitle(Text.strip(name)), 3,
                List.of(DialogBody.plainMessage(Text.mm(info))),
                inputs, actions);
    }

    public static void bcfgGlobalDialog(Player p) {
        boolean egg = !Boolean.FALSE.equals(Vars.get("bliss::cfg::dragonegg"));
        int g = (int) Math.round(bcfgClamp(
                asDouble(Vars.get("bliss::cfg::globalcd"), 100.0), 0, 300, 5));
        String info = "&7ᴍᴜʟᴛɪᴘʟɪᴇꜱ &fᴇᴠᴇʀʏ &7ɢᴇᴍ ᴄᴏᴏʟᴅᴏᴡɴ, ᴏɴ ᴛᴏᴘ ᴏꜰ\n"
                + "&7ᴇᴀᴄʜ ᴀʙɪʟɪᴛʏ'ꜱ ᴏᴡɴ ᴘᴇʀᴄᴇɴᴛ.\n"
                + LINE + "\n"
                + "&6✦ &7ᴄᴜʀʀᴇɴᴛ  " + bcfgBar(g) + " &f&l" + g + "%\n"
                + "&6✦ &7ᴅʀᴀɢᴏɴ ᴇɢɢ ʙᴏɴᴜꜱ  " + bcfgOnOff(egg);

        List<DialogInput> inputs = List.of(
                rangeInput("global_cd", "&6✦ &fᴀʟʟ ᴄᴏᴏʟᴅᴏᴡɴꜱ",
                        0f, 300f, 5f, (float) g, "options.percent_value"),
                boolInput("dragonegg",
                        "&6✦ ᴅʀᴀɢᴏɴ ᴇɢɢ &fʜᴀʟᴠᴇꜱ ᴄᴏᴏʟᴅᴏᴡɴꜱ", egg)
        );
        List<ActionButton> actions = List.of(
                dynButton("&a&l✔ ꜱᴀᴠᴇ", "&7ᴀᴘᴘʟʏ ɢʟᴏʙᴀʟ ꜱᴇᴛᴛɪɴɢꜱ",
                        "blissdev:save_global"),
                dynButton("&a⟳ ʀᴇꜱᴇᴛ ᴄᴏᴏʟᴅᴏᴡɴꜱ",
                        "&7ᴄʟᴇᴀʀꜱ ᴇᴠᴇʀʏ ᴏɴʟɪɴᴇ ᴘʟᴀʏᴇʀ'ꜱ\n&7ᴄᴜʀʀᴇɴᴛ ᴀʙɪʟɪᴛʏ ᴄᴏᴏʟᴅᴏᴡɴꜱ",
                        "blissdev:reset_cds"),
                dynButton("&c&l⚠ ʀᴇꜱᴇᴛ ᴇᴠᴇʀʏᴛʜɪɴɢ",
                        "&cᴘᴜᴛꜱ ᴛʜᴇ ᴡʜᴏʟᴇ ʙʟɪꜱꜱ ᴄᴏɴꜰɪɢ\n&cʙᴀᴄᴋ ᴛᴏ ᴅᴇꜰᴀᴜʟᴛꜱ &7(ᴀꜱᴋꜱ ꜰɪʀꜱᴛ)",
                        "blissdev:reset_all_ask"),
                dynButton("&7« ʙᴀᴄᴋ", null, "blissdev:cfg_main")
        );
        showMultiAction(p, bhubTitle("ɢʟᴏʙᴀʟ ᴄᴏᴏʟᴅᴏᴡɴ"), 2,
                List.of(DialogBody.plainMessage(Text.mm(info))),
                inputs, actions);
    }

    private static void bcfgConfirm(Player p, String title, String text,
                                    String yesLabel, String yesId,
                                    String noId, String cat) {
        String snbt = "{cat:\"" + escSnbt(cat == null ? "" : cat) + "\"}";
        String body = LINE + "\n" + text + "\n" + LINE
                + "\n&c⚠ ᴛʜɪꜱ ᴄᴀɴ'ᴛ ʙᴇ ᴜɴᴅᴏɴᴇ.";
        Dialog dialog = Dialog.create(factory -> factory.empty()
                .base(DialogBase.builder(Text.mm(title))
                        .body(List.of(DialogBody.plainMessage(Text.mm(body))))
                        .build())
                .type(DialogType.confirmation(
                        dynButton(yesLabel, null, yesId, snbt),
                        dynButton("&7✖ ᴄᴀɴᴄᴇʟ", null, noId, snbt))));
        p.showDialog(dialog);
    }

    public static void bcfgOptionsHome(Player p) {
        StringBuilder b = new StringBuilder(
                "&6&lꜱᴇʀᴠᴇʀ ᴏᴘᴛɪᴏɴꜱ\n&7ᴛᴏɢɢʟᴇꜱ ꜰʀᴏᴍ ᴏᴘᴛɪᴏɴꜱ.ꜱᴋ, ᴀᴘᴘʟʏ ʟɪᴠᴇ\n"
                        + LINE);
        List<ActionButton> actions = new ArrayList<>();
        for (String cat : OPT_CATS) {
            String cn = Text.strip(bcfgOptCatName(cat));
            String cv = bcfgOptCount(cat) + " &7ᴏɴ";
            b.append("\n").append(bhubRow(cn, cv));

            StringBuilder tip = new StringBuilder(
                    bcfgOptCatName(cat) + "\n" + LINE);
            for (String id : bcfgOptIdsOf(cat)) {
                tip.append("\n").append(bcfgDot(bcfgOptGet(id)))
                        .append(" &f").append(bcfgOptName(id));
            }
            tip.append("\n\n&6» ᴄʟɪᴄᴋ ᴛᴏ ᴇᴅɪᴛ");
            actions.add(dynButton(
                    bcfgOptCatName(cat) + " &8(" + bcfgOptCount(cat) + "&8)",
                    tip.toString(),
                    "blissdev:cfg_options", "{cat:\"" + cat + "\"}"));
        }
        actions.add(dynButton("&a⟳ &fʀᴇꜱᴇᴛ ᴀʟʟ ᴄᴅꜱ",
                "&a⟳ ʀᴇꜱᴇᴛ ᴀʟʟ ᴄᴏᴏʟᴅᴏᴡɴꜱ\n" + LINE
                        + "\n&7ᴄʟᴇᴀʀꜱ ᴇᴠᴇʀʏ ᴏɴʟɪɴᴇ\n&7ᴘʟᴀʏᴇʀ'ꜱ ᴄᴏᴏʟᴅᴏᴡɴꜱ.",
                "blissdev:reset_cds"));
        String epLabel = bcfgSc(bhubField("explosionpower", 1));
        actions.add(dynButton(epLabel,
                epLabel + "\n" + LINE + "\n&7" + bhubField("explosionpower", 2),
                "blissdev:hub_cmd", "{cmd:\"explosionpower\"}"));
        actions.add(dynButton("&c⚠ &fʀᴇꜱᴇᴛ ᴇᴠᴇʀʏᴛʜɪɴɢ",
                "&c⚠ ʀᴇꜱᴇᴛ ᴇᴠᴇʀʏᴛʜɪɴɢ\n" + LINE
                        + "\n&7ᴘᴜᴛꜱ ᴛʜᴇ ᴡʜᴏʟᴇ ᴄᴏɴꜰɪɢ ʙᴀᴄᴋ\n&7ᴛᴏ ᴏᴘᴛɪᴏɴꜱ.ꜱᴋ ᴅᴇꜰᴀᴜʟᴛꜱ. &8(ᴀꜱᴋꜱ ꜰɪʀꜱᴛ)",
                "blissdev:reset_all_ask"));
        actions.add(dynButton("&7« ʙᴀᴄᴋ ᴛᴏ ᴍᴇɴᴜ", null,
                "blissdev:hub_tab", "{tab:\"home\"}"));

        showMultiAction(p, bhubTitle("ꜱᴇʀᴠᴇʀ ᴏᴘᴛɪᴏɴꜱ"), 2,
                List.of(DialogBody.plainMessage(Text.mm(b.toString()))),
                List.of(), actions);
    }

    public static void bcfgOptionsDialog(Player p, String cat) {
        String c = OPT_CATS.contains(cat) ? cat : "general";
        StringBuilder b = new StringBuilder(
                bcfgOptCatName(c) + " &8· " + bcfgOptCount(c) + " &7ᴏɴ\n" + LINE);
        List<DialogInput> inputs = new ArrayList<>();
        for (String id : bcfgOptIdsOf(c)) {
            boolean cur = bcfgOptGet(id);
            b.append("\n").append(bcfgDot(cur)).append(" &f")
                    .append(bcfgOptName(id)).append("\n   &8")
                    .append(bcfgOptDesc(id));
            inputs.add(boolInput("opt_" + id, "&6✦ " + bcfgOptName(id), cur));
        }
        b.append("\n").append(LINE)
                .append("\n&8ᴄʜᴀɴɢᴇꜱ ᴀᴘᴘʟʏ ᴡʜᴇɴ ʏᴏᴜ ᴘʀᴇꜱꜱ ꜱᴀᴠᴇ");

        String snbt = "{cat:\"" + c + "\"}";
        List<ActionButton> actions = List.of(
                dynButton("&a&l✔ ꜱᴀᴠᴇ", "&7ᴀᴘᴘʟʏ ᴛʜᴇꜱᴇ ᴏᴘᴛɪᴏɴꜱ",
                        "blissdev:save_options", snbt),
                dynButton("&e↺ ᴅᴇꜰᴀᴜʟᴛꜱ",
                        "&7ᴘᴜᴛ ᴛʜɪꜱ ᴘᴀɢᴇ ʙᴀᴄᴋ ᴛᴏ\n&7ᴏᴘᴛɪᴏɴꜱ.ꜱᴋ &8(ᴀꜱᴋꜱ ꜰɪʀꜱᴛ)",
                        "blissdev:reset_opts_ask", snbt),
                dynButton("&7« ʙᴀᴄᴋ", null,
                        "blissdev:hub_tab", "{tab:\"config\"}")
        );
        showMultiAction(p, bhubTitle(Text.strip(bcfgOptCatName(c))), 3,
                List.of(DialogBody.plainMessage(Text.mm(b.toString()))),
                inputs, actions);
    }

    public static void mergedDialog(Player p) {
        StringBuilder list = new StringBuilder();
        for (Player pl : Bukkit.getOnlinePlayers()) {
            Object g = Vars.get("MergedGem::" + pl.getUniqueId());
            if (g != null) {
                list.append("\n&8  • &f").append(pl.getName())
                        .append(" &8» ").append(mgTitle(String.valueOf(g)))
                        .append(" &8(ᴇɴᴇʀɢʏ &f").append(mgEnergy(pl))
                        .append("&8)");
            }
        }
        if (list.isEmpty()) {
            list.append("\n&8  ɴᴏʙᴏᴅʏ ᴏɴʟɪɴᴇ ʜᴀꜱ ᴏɴᴇ");
        }
        boolean useE = !Boolean.FALSE.equals(
                Vars.getTemp("-Options::Merged::UsePlayerEnergy"));
        boolean brk = Boolean.TRUE.equals(
                Vars.getTemp("-Options::Merged::CanBreak"));
        String b = "&5&lᴍᴇʀɢᴇᴅ ɢᴇᴍꜱ\n"
                + "&7ᴛʜᴇʏ ʀᴜɴ ᴛʜᴇ ʀᴇᴀʟ ɢᴇᴍ ᴀʙɪʟɪᴛɪᴇꜱ, ꜱᴏ\n"
                + "&7ᴄᴏᴏʟᴅᴏᴡɴꜱ ᴍᴀᴛᴄʜ ᴀ ɴᴏʀᴍᴀʟ ɢᴇᴍ.\n"
                + LINE + "\n&6▍ &7ʜᴏʟᴅᴇʀꜱ" + list + "\n"
                + LINE + "\n&8ɢɪᴠᴇ ᴡɪᴛʜ &7/ᴍᴇʀɢᴇᴅɢᴇᴍ <ɢᴇᴍ> <ᴘʟᴀʏᴇʀ>";

        List<DialogInput> inputs = List.of(
                boolInput("mg_energy",
                        "&6✦ &fᴜꜱᴇ ᴛʜᴇ ᴘʟᴀʏᴇʀ'ꜱ ᴏᴡɴ ᴇɴᴇʀɢʏ", useE),
                boolInput("mg_break",
                        "&6✦ &fᴄᴀɴ ʙʀᴇᴀᴋ ᴀᴛ 0 ᴇɴᴇʀɢʏ", brk),
                rangeInput("mg_default",
                        "&6✦ &fᴅᴇꜰᴀᴜʟᴛ ᴇɴᴇʀɢʏ &8(ɴᴏ ɢᴇᴍ / ᴏꜰꜰ)",
                        1f, 10f, 1f,
                        (float) bcfgClamp(mgDefaultEnergy(), 1, 10, 1), null),
                rangeInput("mg_reach",
                        "&6✦ &fᴀʙɪʟɪᴛʏ ʀᴇᴀᴄʜ &8(ʙʟᴏᴄᴋꜱ)",
                        2f, 12f, 1f,
                        (float) bcfgClamp(mgReach(), 2, 12, 1), null)
        );
        List<ActionButton> actions = List.of(
                dynButton("&a&l✔ ꜱᴀᴠᴇ", "&7ᴀᴘᴘʟʏ ᴍᴇʀɢᴇᴅ ɢᴇᴍ ꜱᴇᴛᴛɪɴɢꜱ",
                        "blissdev:merged_save"),
                dynButton("&7« ʙᴀᴄᴋ ᴛᴏ ᴍᴇɴᴜ", null,
                        "blissdev:hub_tab", "{tab:\"home\"}")
        );
        showMultiAction(p, bhubTitle("ᴍᴇʀɢᴇᴅ ɢᴇᴍꜱ"), 2,
                List.of(DialogBody.plainMessage(Text.mm(b))),
                inputs, actions);
    }

    public static void bcfgVowDialog(Player p) {
        boolean on = bvEnabled();
        int cd = (int) Math.round(bcfgClamp(
                asDouble(Vars.get("bliss::cfg::vow::cd"), 60), 5, 300, 5));
        int ch = (int) Math.round(bcfgClamp(
                asDouble(Vars.get("bliss::cfg::vow::charge"), 100), 25, 300, 25));
        int dm = (int) Math.round(bcfgClamp(
                asDouble(Vars.get("bliss::cfg::vow::dmg"), 100), 0, 300, 25));
        int bo = (int) Math.round(bcfgClamp(
                asDouble(Vars.get("bliss::cfg::vow::boom"), 100), 0, 200, 25));

        List<Player> hold = bvHolders();
        String holders;
        if (hold.isEmpty()) {
            holders = "&8ɴᴏʙᴏᴅʏ ᴏɴʟɪɴᴇ";
        } else {
            List<String> names = new ArrayList<>(hold.size());
            for (Player h : hold) {
                names.add(h.getName());
            }
            holders = "&f" + String.join(", ", names);
        }
        String info = "&6✦ &7ꜱᴛᴀᴛᴜꜱ  " + bcfgOnOff(on) + "\n"
                + "&6✦ &7ʜᴏʟᴅɪɴɢ ɪᴛ  " + holders + "\n"
                + LINE + "\n"
                + "&6✦ &7ᴄᴏᴏʟᴅᴏᴡɴ  &f" + cd + "ꜱ\n"
                + "&6✦ &7ᴄʜᴀʀɢᴇ  &f" + ch + "%  &8·  &6✦ &7ᴅᴀᴍᴀɢᴇ  &f" + dm + "%\n"
                + "&6✦ &7ʙᴏᴏᴍ  &f" + bo + "%";

        List<DialogBody> bodies = new ArrayList<>();
        ItemStack vowItem = tempItem("Bliss.Fire.Vow");
        if (vowItem != null) {
            bodies.add(DialogBody.item(vowItem)
                    .description(DialogBody.plainMessage(Text.mm(info)))
                    .build());
        } else {
            bodies.add(DialogBody.plainMessage(Text.mm(info)));
        }

        List<DialogInput> inputs = List.of(
                boolInput("vow_on", "&6✦ &c&lʙɪɴᴅɪɴɢ ᴠᴏᴡ ᴇɴᴀʙʟᴇᴅ", on),
                rangeInput("vow_cd", "&6✦ &fꜰɪʀᴇʙᴀʟʟ ᴄᴏᴏʟᴅᴏᴡɴ &7(ꜱᴇᴄᴏɴᴅꜱ)",
                        5f, 300f, 5f, (float) cd, null),
                rangeInput("vow_charge", "&6✦ &fᴄʜᴀʀɢᴇ ꜱᴘᴇᴇᴅ",
                        25f, 300f, 25f, (float) ch, "options.percent_value"),
                rangeInput("vow_dmg", "&6✦ &fꜰɪʀᴇʙᴀʟʟ ᴅᴀᴍᴀɢᴇ",
                        0f, 300f, 25f, (float) dm, "options.percent_value"),
                rangeInput("vow_boom", "&6✦ &fᴇxᴘʟᴏꜱɪᴏɴ ᴘᴏᴡᴇʀ",
                        0f, 200f, 25f, (float) bo, "options.percent_value"),
                DialogInput.text("vow_target", Text.mm("&6✦ &fᴛᴀʀɢᴇᴛ ᴘʟᴀʏᴇʀ"))
                        .initial(p.getName())
                        .maxLength(16)
                        .build()
        );
        List<ActionButton> actions = List.of(
                dynButton("&a✚ ɢɪᴠᴇ ᴠᴏᴡ",
                        "&7ɢɪᴠᴇꜱ ᴛʜᴇ ʙɪɴᴅɪɴɢ ᴠᴏᴡ ɢᴇᴍ ᴛᴏ\n&7ᴛʜᴇ ᴛᴀʀɢᴇᴛ ᴘʟᴀʏᴇʀ ᴀʙᴏᴠᴇ",
                        "blissdev:vow_give"),
                dynButton("&c✖ ᴛᴀᴋᴇ ᴠᴏᴡ",
                        "&7ʀᴇᴍᴏᴠᴇꜱ ᴇᴠᴇʀʏ ʙɪɴᴅɪɴɢ ᴠᴏᴡ ɢᴇᴍ\n&7ꜰʀᴏᴍ ᴛʜᴇ ᴛᴀʀɢᴇᴛ ᴘʟᴀʏᴇʀ ᴀʙᴏᴠᴇ",
                        "blissdev:vow_take"),
                dynButton("&a&l✔ ꜱᴀᴠᴇ", "&7ᴀᴘᴘʟʏ ʙɪɴᴅɪɴɢ ᴠᴏᴡ ꜱᴇᴛᴛɪɴɢꜱ",
                        "blissdev:vow_save"),
                dynButton("&e↺ ᴅᴇꜰᴀᴜʟᴛꜱ",
                        "&7ᴘᴜᴛ ᴇᴠᴇʀʏ ʙɪɴᴅɪɴɢ ᴠᴏᴡ ꜱᴇᴛᴛɪɴɢ\n&7ʙᴀᴄᴋ ᴛᴏ ᴅᴇꜰᴀᴜʟᴛ",
                        "blissdev:vow_default"),
                dynButton("&7« ʙᴀᴄᴋ ᴛᴏ ᴍʏᴛʜɪᴄꜱ", null,
                        "blissdev:hub_tab", "{tab:\"mythics\"}")
        );
        showMultiAction(p, bhubTitle("ꜰɪʀᴇʙᴀʟʟ ᴠᴏᴡ"), 2,
                bodies, inputs, actions);
    }

    // ==================================================================
    // Bliss Config hierarchy (bcHome / bcPage / bcSub / bcBladeDialog)
    // ==================================================================

    private static String bcCatName(String id) {
        return switch (id) {
            case "gems" -> "&d◆ &bɢᴇᴍꜱ";
            case "prog" -> "&b✦ &aᴘʀᴏɢʀᴇꜱꜱɪᴏɴ";
            case "events" -> "&c▮ &6ᴇᴠᴇɴᴛꜱ";
            case "jugg" -> "&4◆ &cᴊᴜɢɢᴇʀɴᴀᴜᴛꜱ";
            case "rules" -> "&5▤ &dʀᴜʟᴇꜱ";
            default -> "&e⚙ &fᴄᴏɴꜰɪɢ";
        };
    }

    private static String bcCatDesc(String id) {
        return switch (id) {
            case "gems" -> "Every gem, mythic and blade.";
            case "prog" -> "Phases, limits and kits.";
            case "events" -> "Every event and how to run it.";
            case "jugg" -> "Juggernaut rules and compasses.";
            case "rules" -> "Recipes, items, deaths and villagers.";
            default -> "Energy, damage, skies and defaults.";
        };
    }

    private static List<String> bcSubs(String cat) {
        return switch (cat) {
            case "gems" -> List.of("normalgems", "mythicgems", "pblade",
                    "goldgem", "vows");
            case "prog" -> List.of("advancing", "stagerules", "limits", "kits");
            case "events" -> List.of("energygames", "villager", "dragon",
                    "assessment", "dream");
            case "jugg" -> List.of("juggrules", "juggcompass");
            case "rules" -> List.of("crafting", "items", "deaths", "villagers",
                    "maces", "ognetherite", "itemtag");
            default -> List.of("general", "energy", "dmgmode", "dmgcap",
                    "skies", "pedestal", "gemdefaults");
        };
    }

    private static String bcSubName(String id) {
        return switch (id) {
            case "normalgems" -> "&c◆ &bɴᴏʀᴍᴀʟ ɢᴇᴍꜱ";
            case "mythicgems" -> "&4◆ &cᴍʏᴛʜɪᴄ ɢᴇᴍꜱ";
            case "pblade" -> "&7🗡 &dᴘʀɪꜱᴍᴀᴛɪᴄ ʙʟᴀᴅᴇ";
            case "goldgem" -> "&e◆ &6ɢᴏʟᴅ ɢᴇᴍ";
            case "vows" -> "&f✦ &eʙɪɴᴅɪɴɢ ᴠᴏᴡꜱ";
            case "advancing" -> "&e⚱ &aᴀᴅᴠᴀɴᴄɪɴɢ";
            case "stagerules" -> "&8▮ &aꜱᴛᴀɢᴇ ʀᴜʟᴇꜱ";
            case "limits" -> "&8▣ &aʟɪᴍɪᴛꜱ";
            case "kits" -> "&6▤ &aᴋɪᴛꜱ";
            case "energygames" -> "&b▯ &6ᴇɴᴇʀɢʏ ɢᴀᴍᴇꜱ";
            case "villager" -> "&a◉ &2ᴠɪʟʟᴀɢᴇʀ ᴇᴠᴇɴᴛ";
            case "dragon" -> "&8■ &5ᴅʀᴀɢᴏɴ ɢᴀᴍᴇꜱ";
            case "assessment" -> "&6☻ &eᴛʜᴇ ᴀꜱꜱᴇꜱꜱᴍᴇɴᴛ";
            case "dream" -> "&a◉ &fɢᴏʟᴅᴇɴ ᴅʀᴇᴀᴍ";
            case "juggrules" -> "&4◆ &cᴊᴜɢɢᴇʀɴᴀᴜᴛ ʀᴜʟᴇꜱ";
            case "juggcompass" -> "&c◈ &cᴊᴜɢɢᴇʀɴᴀᴜᴛ ᴄᴏᴍᴘᴀꜱꜱ";
            case "crafting" -> "&f▣ &dᴄʀᴀꜰᴛɪɴɢ";
            case "items" -> "&a◉ &dɪᴛᴇᴍꜱ";
            case "deaths" -> "&f🦴 &dᴅᴇᴀᴛʜꜱ";
            case "villagers" -> "&6◉ &dᴠɪʟʟᴀɢᴇʀꜱ";
            case "maces" -> "&8▬ &dᴍᴀᴄᴇꜱ";
            case "ognetherite" -> "&8▬ &dᴏɢ ɴᴇᴛʜᴇʀɪᴛᴇ";
            case "itemtag" -> "&b▬ &dɪᴛᴇᴍ ᴛᴀɢ";
            case "general" -> "&c◆ &fɢᴇɴᴇʀᴀʟ";
            case "energy" -> "&b▯ &fᴇɴᴇʀɢʏ";
            case "dmgmode" -> "&7⚔ &fᴅᴀᴍᴀɢᴇ ᴍᴏᴅᴇ";
            case "dmgcap" -> "&7⚔ &fᴅᴀᴍᴀɢᴇ ᴄᴀᴘ";
            case "skies" -> "&b☁ &fꜱᴋɪᴇꜱ ᴀɴᴅ ᴘᴏᴠ";
            case "pedestal" -> "&8▣ &fꜰɪxᴇᴅ ᴘᴇᴅᴇꜱᴛᴀʟ";
            default -> "&6▣ &fɢᴇᴍ ᴅᴇꜰᴀᴜʟᴛꜱ";
        };
    }

    private static String bcSubDesc(String id) {
        return switch (id) {
            case "normalgems" -> "Switch any ability off or change its cooldown.";
            case "mythicgems" -> "Hand out the one-of-a-kind gems and sets.";
            case "pblade" -> "Parry, dash, spin, reach and the ground carve.";
            case "goldgem" -> "The gold gem's six abilities.";
            case "vows" -> "Fireball vow, plus trading, link and hotbar.";
            case "advancing" -> "Move the season from one phase to the next.";
            case "stagerules" -> "What each phase turns on and off.";
            case "limits" -> "Caps that apply while a phase is running.";
            case "kits" -> "What players are handed at each phase.";
            case "energygames" -> "The energy event and its armour set.";
            case "villager" -> "Lost Souls: the three souls and their trades.";
            case "dragon" -> "Start, end, revive and the Blood Moon.";
            case "assessment" -> "Honored One, compasses and the control room.";
            case "dream" -> "The Golden Dream event.";
            case "juggrules" -> "Who counts as a juggernaut and what they get.";
            case "juggcompass" -> "The compass that tracks the Honored One.";
            case "crafting" -> "Which custom recipes are allowed.";
            case "items" -> "Where custom items may be stored.";
            case "deaths" -> "What happens when a player dies.";
            case "villagers" -> "Protection for normal villagers.";
            case "maces" -> "Crafting and storing the mace.";
            case "ognetherite" -> "The original netherite set.";
            case "itemtag" -> "The tag the scripts read off an item.";
            case "general" -> "Multiple gems and the merged gem rules.";
            case "energy" -> "Merged gem energy, break rule and reach.";
            case "dmgmode" -> "How damage is worked out.";
            case "dmgcap" -> "The most damage one hit can do.";
            case "skies" -> "Custom skyboxes and the point of view.";
            case "pedestal" -> "The pedestal's fixed position.";
            default -> "Global cooldown and the dragon egg bonus.";
        };
    }

    /** Skript {@code bcHome(p)} — called from {@code /blissdev config}. */
    public static void bcHome(Player p) {
        int gcd = (int) Math.round(asDouble(Vars.get("bliss::cfg::globalcd"), 100.0));
        String ev = "&8ɴᴏɴᴇ";
        if (Boolean.TRUE.equals(Vars.get("EnergyGames"))) {
            ev = "<##C8FFF5>ᴇɴᴇʀɢʏ ɢᴀᴍᴇꜱ";
        } else if (Boolean.TRUE.equals(Vars.get("DragonGames"))) {
            ev = "<##B36BFF>ᴅʀᴀɢᴏɴ ɢᴀᴍᴇꜱ";
        }
        String b = "&6&lʙʟɪꜱꜱ ᴄᴏɴꜰɪɢ\n&7ᴇᴠᴇʀʏ ꜱᴇᴛᴛɪɴɢ ᴏɴ ᴛʜᴇ ꜱᴇʀᴠᴇʀ, ꜱᴏʀᴛᴇᴅ.\n"
                + LINE + "\n"
                + bhubRow("ᴏɴʟɪɴᴇ", "&f" + Bukkit.getOnlinePlayers().size()) + "\n"
                + bhubRow("ɢʟᴏʙᴀʟ ᴄᴏᴏʟᴅᴏᴡɴ", "&f" + gcd + "%") + "\n"
                + bhubRow("ᴇᴅɪᴛᴇᴅ ɢᴇᴍꜱ", "&f" + bcfgEditedGems() + "&8/&f9") + "\n"
                + bhubRow("ᴇᴠᴇɴᴛ", ev) + "\n"
                + LINE + "\n&8ᴘɪᴄᴋ ᴀ ꜱᴇᴄᴛɪᴏɴ.";

        List<ActionButton> actions = new ArrayList<>();
        for (String c : BC_CATS) {
            StringBuilder tip = new StringBuilder(
                    bcCatName(c) + "\n" + LINE + "\n&7" + bcCatDesc(c) + "\n");
            for (String s : bcSubs(c)) {
                tip.append("\n&8  • &f").append(bcSubName(s));
            }
            tip.append("\n\n&6» ᴄʟɪᴄᴋ ᴛᴏ ᴏᴘᴇɴ");
            actions.add(dynButton(bcCatName(c), tip.toString(),
                    "bliss:cfg_page", "{page:\"" + c + "\"}"));
        }
        actions.add(dynButton("&7« ʙᴀᴄᴋ ᴛᴏ ᴍᴇɴᴜ", "&7ɢᴏ ʙᴀᴄᴋ ᴛᴏ &f/ʙᴍᴇɴᴜ",
                "blissdev:hub_tab", "{tab:\"home\"}"));

        showMultiAction(p, bcTitle("ʜᴏᴍᴇ"), 2,
                List.of(DialogBody.plainMessage(Text.mm(b))),
                List.of(), actions);
    }

    public static void bcPage(Player p, String cat) {
        if (!BC_CATS.contains(cat)) {
            bcHome(p);
            return;
        }
        StringBuilder b = new StringBuilder(
                bcCatName(cat) + "\n&7" + bcCatDesc(cat) + "\n" + LINE);
        List<ActionButton> actions = new ArrayList<>();
        for (String s : bcSubs(cat)) {
            b.append("\n&8  • &f").append(bcSubName(s))
                    .append("\n     &8").append(bcSubDesc(s));
            actions.add(dynButton(bcSubName(s),
                    bcSubName(s) + "\n" + LINE + "\n&7" + bcSubDesc(s)
                            + "\n\n&6» ᴄʟɪᴄᴋ ᴛᴏ ᴏᴘᴇɴ",
                    "bliss:cfg_sub", "{sub:\"" + s + "\"}"));
        }
        actions.add(dynButton("&7« ʙᴀᴄᴋ", null, "bliss:cfg_home"));

        showMultiAction(p, bcTitle(Text.strip(bcCatName(cat))), 2,
                List.of(DialogBody.plainMessage(Text.mm(b.toString()))),
                List.of(), actions);
    }

    public static void bcSub(Player p, String id) {
        switch (id) {
            case "normalgems" -> bcGemList(p);
            case "goldgem" -> bcfgGemDialog(p, "gold");
            case "vows" -> bcfgVowDialog(p);
            case "pblade" -> bcBladeDialog(p);
            case "energy" -> mergedDialog(p);
            case "gemdefaults" -> bcfgGlobalDialog(p);
            case "general" -> bcfgOptionsDialog(p, "general");
            case "villagers" -> bcfgOptionsDialog(p, "world");
            case "maces", "items" -> bcfgOptionsDialog(p, "items");
            case "itemtag" -> bcfgOptionsDialog(p, "gems");
            case "mythicgems" -> bhubOpen(p, "mythics");
            default -> bcStub(p, id);
        }
    }

    private static String bcCatOf(String sub) {
        for (String c : BC_CATS) {
            if (bcSubs(c).contains(sub)) {
                return c;
            }
        }
        return "config";
    }

    private static List<String> bcStubCmds(String id) {
        return switch (id) {
            case "advancing" -> List.of(
                    "blissdev prog 1;;&aᴘʜᴀꜱᴇ 1",
                    "blissdev prog 2;;&aᴘʜᴀꜱᴇ 2",
                    "blissdev prog 3;;&aᴘʜᴀꜱᴇ 3",
                    "blissdev prog 4;;&aᴘʜᴀꜱᴇ 4",
                    "blissdev progportal;;&bᴘᴏʀᴛᴀʟ");
            case "dragon" -> List.of(
                    "blissdev dragongames Start;;&aꜱᴛᴀʀᴛ",
                    "blissdev dragongames End;;&cᴇɴᴅ",
                    "blissdev bloodmoonstart;;&4ʙʟᴏᴏᴅ ᴍᴏᴏɴ",
                    "blissdev bloodmoonend;;&7ᴇɴᴅ ᴍᴏᴏɴ");
            case "villager" -> List.of(
                    "blissdev lostsouls info;;&aɪɴꜰᴏ",
                    "blissdev lostsouls start;;&aꜱᴛᴀʀᴛ",
                    "blissdev villagersoul;;&eꜱᴏᴜʟ ᴇɢɢꜱ",
                    "blissdev resetduke;;&7ʀᴇꜱᴇᴛ ᴅᴜᴋᴇ");
            case "assessment" -> List.of(
                    "blissdev assessment honoredone;;&6ʜᴏɴᴏʀᴇᴅ ᴏɴᴇ",
                    "blissdev assessment compass;;&eᴄᴏᴍᴘᴀꜱꜱ",
                    "blissdev assessment controlroom;;&bᴄᴏɴᴛʀᴏʟ ʀᴏᴏᴍ");
            case "juggcompass" -> List.of(
                    "assessment compass juggernaut;;&cɢɪᴠᴇ ᴄᴏᴍᴘᴀꜱꜱ",
                    "assessment compass clear;;&7ᴄʟᴇᴀʀ");
            case "kits" -> List.of(
                    "blissdev recipe upgrader;;&eᴜᴘɢʀᴀᴅᴇʀ",
                    "blissdev recipe restoration;;&eʀᴇꜱᴛᴏʀᴀᴛɪᴏɴ");
            case "pedestal" -> List.of(
                    "blissdev pedestal set;;&aꜱᴇᴛ",
                    "blissdev pedestal activate;;&aᴏɴ",
                    "blissdev pedestal deactivate;;&cᴏꜰꜰ");
            case "energygames" -> List.of("blissdev config;;&eᴏʟᴅ ᴄᴏɴꜰɪɢ");
            default -> List.of();
        };
    }

    private static void bcStub(Player p, String id) {
        StringBuilder b = new StringBuilder(
                bcSubName(id) + "\n&7" + bcSubDesc(id) + "\n" + LINE);
        List<String> cmds = bcStubCmds(id);
        if (!cmds.isEmpty()) {
            b.append("\n&7ᴛʜᴇ ʙᴜᴛᴛᴏɴꜱ ʙᴇʟᴏᴡ ʀᴜɴ ᴛʜᴇ ʀᴇᴀʟ ᴄᴏᴍᴍᴀɴᴅꜱ.\n");
        }
        b.append("\n&8ᴛʜɪꜱ ᴘᴀɢᴇ ʜᴀꜱ ɴᴏ ꜱᴇᴛᴛɪɴɢꜱ ᴡɪʀᴇᴅ ᴜᴘ ʏᴇᴛ.");
        b.append("\n&8ᴀᴅᴅ ᴛʜᴇᴍ ɪɴ &7bcSub&8 ɪɴ ʙʟɪꜱꜱᴄᴏɴꜰɪɢᴍᴇɴᴜ.ꜱᴋ");

        List<ActionButton> actions = new ArrayList<>();
        for (String entry : cmds) {
            String[] c = entry.split(";;", -1);
            if (c.length >= 2) {
                actions.add(dynButton(c[1], "&7ʀᴜɴꜱ &f/" + c[0],
                        "bliss:cfg_cmd", "{cmd:\"" + escSnbt(c[0]) + "\"}"));
            }
        }
        actions.add(dynButton("&7« ʙᴀᴄᴋ", null,
                "bliss:cfg_page", "{page:\"" + bcCatOf(id) + "\"}"));

        showMultiAction(p, bcTitle(Text.strip(bcSubName(id))), 2,
                List.of(DialogBody.plainMessage(Text.mm(b.toString()))),
                List.of(), actions);
    }

    private static void bcGemList(Player p) {
        StringBuilder b = new StringBuilder(
                bcSubName("normalgems")
                        + "\n&7ᴇᴠᴇʀʏ ɴᴏʀᴍᴀʟ ɢᴇᴍ ᴀɴᴅ ɪᴛꜱ ᴀʙɪʟɪᴛɪᴇꜱ.\n" + LINE);
        List<ActionButton> actions = new ArrayList<>();
        for (String gem : GEMS) {
            if ("gold".equals(gem)) {
                continue;
            }
            String st = Boolean.TRUE.equals(Vars.get("bliss::cfg::gemoff::" + gem))
                    ? "&cᴏꜰꜰ" : "&aᴏɴ";
            String gn = Text.strip(Vars.getTempString("-bcfg::gemname::" + gem, gem));
            String val = st + " &8· &7ᴇᴅɪᴛᴇᴅ &f" + bcfgGemChanged(gem)
                    + "&8/&f" + abilsOf(gem).size();
            b.append("\n").append(bhubRow(gn, val));
            actions.add(dynButton(
                    Vars.getTempString("-bcfg::gemname::" + gem, gem),
                    bcfgGemTip(gem),
                    "blissdev:cfg_gem", "{gem:\"" + gem + "\"}"));
        }
        actions.add(dynButton("&6▣ &fɢᴇᴍ ᴅᴇꜰᴀᴜʟᴛꜱ",
                "&7ᴛʜᴇ ɢʟᴏʙᴀʟ ᴄᴏᴏʟᴅᴏᴡɴ ꜱʟɪᴅᴇʀ", "blissdev:cfg_global"));
        actions.add(dynButton("&7« ʙᴀᴄᴋ", null,
                "bliss:cfg_page", "{page:\"gems\"}"));

        showMultiAction(p, bcTitle("ɴᴏʀᴍᴀʟ ɢᴇᴍꜱ"), 2,
                List.of(DialogBody.plainMessage(Text.mm(b.toString()))),
                List.of(), actions);
    }

    private static double bcPe(String key, double fallback) {
        return asDouble(Vars.get("bcfg::prismaticedge::" + key), fallback);
    }

    private static void pEdgeCfgDefaults() {
        Vars.set("bcfg::prismaticedge::parryItemCd", 60.0);
        Vars.set("bcfg::prismaticedge::parryPerfect", 8.0);
        Vars.set("bcfg::prismaticedge::parryWindow", 18.0);
        Vars.set("bcfg::prismaticedge::slashDamage", 6.0);
        Vars.set("bcfg::prismaticedge::slashRange", 16.0);
        Vars.set("bcfg::prismaticedge::longDamage", 3.5);
        Vars.set("bcfg::prismaticedge::longRadius", 7.0);
        Vars.set("bcfg::prismaticedge::dashesForSpin", 3.0);
        Vars.set("bcfg::prismaticedge::dashSpeed", 1.25);
        Vars.set("bcfg::prismaticedge::reachMax", 5.0);
        Vars.set("bcfg::prismaticedge::carvelen", 6.0);
        Vars.set("bcfg::prismaticedge::regen", 200.0);
        Vars.set("bcfg::prismaticedge::carve", true);
        Vars.set("bcfg::prismaticedge::reachEnabled", true);
    }

    public static void bcBladeDialog(Player p) {
        boolean carve = !Boolean.FALSE.equals(Vars.get("bcfg::prismaticedge::carve"));
        boolean reach = !Boolean.FALSE.equals(Vars.get("bcfg::prismaticedge::reachEnabled"));
        String b = bcSubName("pblade") + "\n&7ᴛʜᴇ ᴘʀɪꜱᴍᴀᴛɪᴄ ᴇᴅɢᴇ ʙʟᴀᴅᴇ.\n" + LINE + "\n"
                + bhubRow("ᴘᴀʀʀʏ ɪᴛᴇᴍ ᴄᴅ", "&f" + fmtNum(bcPe("parryItemCd", 60)) + "ꜱ") + "\n"
                + bhubRow("ᴘᴇʀꜰᴇᴄᴛ ᴡɪɴᴅᴏᴡ", "&f" + fmtNum(bcPe("parryPerfect", 8)) + " &7ᴛɪᴄᴋꜱ") + "\n"
                + bhubRow("ʀɪᴘᴏꜱᴛᴇ ᴅᴀᴍᴀɢᴇ", "&f" + fmtNum(bcPe("slashDamage", 6)) + " &7ʜᴘ") + "\n"
                + bhubRow("ᴅᴀꜱʜᴇꜱ ꜰᴏʀ ꜱᴘɪɴ", "&f" + fmtNum(bcPe("dashesForSpin", 3))) + "\n"
                + bhubRow("ɢʀᴏᴜɴᴅ ᴄᴀʀᴠᴇ", bcfgOnOff(carve)) + "\n"
                + LINE + "\n&8ᴅᴀᴍᴀɢᴇ ɪꜱ ɪɴ ʜᴘ &8(&f2&8 = ᴏɴᴇ ʜᴇᴀʀᴛ)";

        List<DialogInput> inputs = List.of(
                rangeInput("pe_parryItemCd", "&6✦ &fᴘᴀʀʀʏ ɪᴛᴇᴍ ᴄᴏᴏʟᴅᴏᴡɴ &7(ꜱᴇᴄᴏɴᴅꜱ)",
                        0f, 120f, 5f, (float) bcfgClamp(bcPe("parryItemCd", 60), 0, 120, 5), null),
                rangeInput("pe_parryPerfect", "&6✦ &fᴘᴇʀꜰᴇᴄᴛ ᴘᴀʀʀʏ ᴡɪɴᴅᴏᴡ &7(ᴛɪᴄᴋꜱ)",
                        2f, 20f, 1f, (float) bcfgClamp(bcPe("parryPerfect", 8), 2, 20, 1), null),
                rangeInput("pe_parryWindow", "&6✦ &fᴡᴇᴀᴋ ᴘᴀʀʀʏ ᴡɪɴᴅᴏᴡ &7(ᴛɪᴄᴋꜱ)",
                        4f, 40f, 1f, (float) bcfgClamp(bcPe("parryWindow", 18), 4, 40, 1), null),
                rangeInput("pe_slashDamage", "&6✦ &fʀɪᴘᴏꜱᴛᴇ ᴅᴀᴍᴀɢᴇ &7(ʜᴘ)",
                        0f, 20f, 0.5f, (float) bcfgClamp(bcPe("slashDamage", 6), 0, 20, 0.5), null),
                rangeInput("pe_slashRange", "&6✦ &fʀɪᴘᴏꜱᴛᴇ ʀᴀɴɢᴇ &7(ʙʟᴏᴄᴋꜱ)",
                        2f, 32f, 1f, (float) bcfgClamp(bcPe("slashRange", 16), 2, 32, 1), null),
                rangeInput("pe_longDamage", "&6✦ &fʀᴀɪɴʙᴏᴡ ꜱʟᴀꜱʜ ᴅᴀᴍᴀɢᴇ &7(ʜᴘ)",
                        0f, 20f, 0.5f, (float) bcfgClamp(bcPe("longDamage", 3.5), 0, 20, 0.5), null),
                rangeInput("pe_longRadius", "&6✦ &fʀᴀɪɴʙᴏᴡ ꜱʟᴀꜱʜ ʀᴀᴅɪᴜꜱ &7(ʙʟᴏᴄᴋꜱ)",
                        2f, 20f, 1f, (float) bcfgClamp(bcPe("longRadius", 7), 2, 20, 1), null),
                rangeInput("pe_dashesForSpin", "&6✦ &fᴅᴀꜱʜᴇꜱ ɴᴇᴇᴅᴇᴅ ꜰᴏʀ ᴛʜᴇ ꜱᴘɪɴ",
                        1f, 6f, 1f, (float) bcfgClamp(bcPe("dashesForSpin", 3), 1, 6, 1), null),
                rangeInput("pe_dashSpeed", "&6✦ &fᴅᴀꜱʜ ꜱᴘᴇᴇᴅ",
                        0.5f, 3f, 0.25f, (float) bcfgClamp(bcPe("dashSpeed", 1.25), 0.5, 3, 0.25), null),
                rangeInput("pe_reachMax", "&6✦ &fᴍᴀx ᴄᴏᴍʙᴏ ʀᴇᴀᴄʜ &7(ʙʟᴏᴄᴋꜱ)",
                        3f, 8f, 0.25f, (float) bcfgClamp(bcPe("reachMax", 5), 3, 8, 0.25), null),
                rangeInput("pe_carvelen", "&6✦ &fᴄᴀʀᴠᴇ ʟᴇɴɢᴛʜ &7(ʙʟᴏᴄᴋꜱ)",
                        0f, 16f, 1f, (float) bcfgClamp(bcPe("carvelen", 6), 0, 16, 1), null),
                rangeInput("pe_regen", "&6✦ &fʙʟᴏᴄᴋꜱ ᴄᴏᴍᴇ ʙᴀᴄᴋ &7(ᴛɪᴄᴋꜱ)",
                        0f, 600f, 20f, (float) bcfgClamp(bcPe("regen", 200), 0, 600, 20), null),
                boolInput("pe_carve", "&6✦ &fᴄᴜᴛ ᴛʜᴇ ɢʀᴏᴜɴᴅ", carve),
                boolInput("pe_reachEnabled", "&6✦ &fᴄᴏᴍʙᴏ ʀᴇᴀᴄʜ", reach)
        );
        List<ActionButton> actions = List.of(
                dynButton("&a&l✔ ꜱᴀᴠᴇ", "&7ᴀᴘᴘʟʏ ᴛʜᴇ ʙʟᴀᴅᴇ ꜱᴇᴛᴛɪɴɢꜱ",
                        "bliss:pe_save"),
                dynButton("&e↺ ᴅᴇꜰᴀᴜʟᴛꜱ",
                        "&7ᴘᴜᴛ ᴇᴠᴇʀʏ ʙʟᴀᴅᴇ ꜱᴇᴛᴛɪɴɢ ʙᴀᴄᴋ\n&7ᴛᴏ ᴛʜᴇ ꜱᴄʀɪᴘᴛ ᴅᴇꜰᴀᴜʟᴛ",
                        "bliss:pe_default"),
                dynButton("&b✚ ɢɪᴠᴇ ʙʟᴀᴅᴇ", "&7ʀᴜɴꜱ &f/ᴘᴇᴅɢᴇ ɢɪᴠᴇ",
                        "bliss:cfg_cmd", "{cmd:\"pedge give\"}"),
                dynButton("&7« ʙᴀᴄᴋ", null,
                        "bliss:cfg_page", "{page:\"gems\"}")
        );
        showMultiAction(p, bcTitle("ᴘʀɪꜱᴍᴀᴛɪᴄ ʙʟᴀᴅᴇ"), 3,
                List.of(DialogBody.plainMessage(Text.mm(b))),
                inputs, actions);
    }

    // ==================================================================
    // Admin Guide (/blissguide, /bguide, /adminguide)
    // ==================================================================

    private boolean guideCommand(CommandSender sender, String label,
                                 String[] args) {
        if (!Bliss.isOpOrAdmin(sender)) {
            Text.send(sender, "&cOnly operators can use this.");
            return true;
        }
        if (sender instanceof Player player) {
            bguideHome(player);
        } else {
            Text.send(sender, "&cOpen /blissguide in game.");
        }
        return true;
    }

    private static String bguideName(String id) {
        return switch (id) {
            case "setup" -> "&a✦ &fꜰɪʀꜱᴛ ꜱᴇᴛᴜᴘ";
            case "config" -> "&e⚙ &fᴄᴏɴꜰɪɢ";
            case "prog" -> "&b✦ &fᴘʀᴏɢʀᴇꜱꜱɪᴏɴ";
            case "villager" -> "&a◉ &fᴠɪʟʟᴀɢᴇʀ ᴇᴠᴇɴᴛ";
            case "dragon" -> "&5■ &fᴅʀᴀɢᴏɴ ɢᴀᴍᴇꜱ";
            case "assessment" -> "&6☻ &fᴛʜᴇ ᴀꜱꜱᴇꜱꜱᴍᴇɴᴛ";
            case "items" -> "&d■ &fɪᴛᴇᴍꜱ ᴀɴᴅ ᴘʟᴀʏᴇʀꜱ";
            case "mythic" -> "&c◆ &fᴍʏᴛʜɪᴄ ɢᴇᴍꜱ";
            case "gold" -> "&6◆ &fɢᴏʟᴅ ɢᴇᴍ";
            case "dream" -> "&a◉ &fɢᴏʟᴅᴇɴ ᴅʀᴇᴀᴍ";
            case "vows" -> "&e✦ &fʙɪɴᴅɪɴɢ ᴠᴏᴡꜱ";
            case "itemtag" -> "&b▬ &fɪᴛᴇᴍ ᴛᴀɢ";
            case "trouble" -> "&c◆ &fᴛʀᴏᴜʙʟᴇꜱʜᴏᴏᴛɪɴɢ";
            default -> "&6▤ &fꜰᴀQ";
        };
    }

    private static String bguideTip(String id) {
        return switch (id) {
            case "setup" -> "What to turn on the first time the server starts.";
            case "config" -> "Gem cooldowns, toggles and every server option.";
            case "prog" -> "Phases 1 to 4, the portal and the chain.";
            case "villager" -> "Lost Souls: the three soul villagers and their trades.";
            case "dragon" -> "Starting, ending and reviving. Blood Moon.";
            case "assessment" -> "Honored One, the compass and the control room.";
            case "items" -> "Energy, tiers, watts and giving custom items.";
            case "mythic" -> "Heretic, Auratus, Mega Mace and the Prismatic Edge.";
            case "gold" -> "The gold gem's abilities and how to hand it out.";
            case "dream" -> "The Golden Dream event.";
            case "vows" -> "Binding Vow, Trading, Link and Hotbar vows.";
            case "itemtag" -> "What the item tag does and what reads it.";
            case "trouble" -> "When something is stuck, start here.";
            default -> "Short answers to the questions that come up most.";
        };
    }

    private static String bguideBody(String id) {
        return switch (id) {
            case "setup" ->
                    "&7Run these once, in this order, on a fresh server.|"
                    + "|&61. &fWorlds and spawn|&8   &7The control room world is made for you on load. Set its"
                    + "|&8   &7spawn with &f/crspawn set&7 while standing where you want it."
                    + "|&62. &fProgression|&8   &7Start the season on phase 1 with &f/blissdev prog 1&7."
                    + "|&63. &fConfig|&8   &7Open &f/blissdev config&7 (or &f/blissdev bmenu&7) and set the gem"
                    + "|&8   &7cooldowns, the global percent and the server toggles."
                    + "|&64. &fPedestal|&8   &7Stand where the pedestal goes and run &f/blissdev pedestal set&7,"
                    + "|&8   &7then &f/blissdev pedestal activate&7 when the season opens."
                    + "|&65. &fRecipes|&8   &7Hand out the custom recipes with &f/blissdev recipe upgrader&7,"
                    + "|&8   &7&ftrader&7, &frepair&7 and &frestoration&7."
                    + "|&66. &fCheck it|&8   &7Give yourself a gem from &f/blissdev bmenu&7 → gems and test one ability.";
            case "config" ->
                    "&7Everything that changes numbers lives in one place.|"
                    + "|&6✦ &fOpen it|&8   &f/blissdev config&7  or  &f/blissdev bmenu&7 → config"
                    + "|&6✦ &fPer ability|&8   &7Each gem page has an on/off switch and a cooldown"
                    + "|&8   &7percent per ability. &f100%&7 is normal, &f50%&7 is half, &f0%&7 is none."
                    + "|&6✦ &fGlobal cooldown|&8   &7One slider that multiplies every gem cooldown on top"
                    + "|&8   &7of each ability's own percent. The dragon egg bonus is here too."
                    + "|&6✦ &fServer options|&8   &7The toggles from options.sk, sorted into general, gems,"
                    + "|&8   &7fireballs, items and world. They apply the moment you press save."
                    + "|&6✦ &fMerged gems|&8   &7Energy source, whether they break at 0, default energy"
                    + "|&8   &7and ability reach."
                    + "|&c⚠ &7Reset everything puts every gem, vow and option back to"
                    + "|&8   &7the defaults in the scripts. It asks first.";
            case "prog" ->
                    "&7The season runs in phases. Each one unlocks content.|"
                    + "|&6✦ &fSet the phase|&8   &f/blissdev prog 1&7 … &f4&7, or &f/blissdev prog reset&7"
                    + "|&6✦ &fPortal|&8   &f/blissdev progportal&7 builds or opens the phase portal."
                    + "|&6✦ &fChain|&8   &f/blissdev chain prog4&7 for the chain links, &fprog5&7 for the"
                    + "|&8   &7particle trail. &f/blissdev chaincancel&7 stops it."
                    + "|&8   &7Phase 3 removes blood thorns and phase 4 removes the meteor"
                    + "|&8   &7shower. Both are also toggles in the config.";
            case "villager" ->
                    "&7Lost Souls is the progression 4 villager event.|"
                    + "|&6✦ &fSummon the souls|&8   &f/blissdev villagersoul&7 gives you all three eggs, or name"
                    + "|&8   &7one: &fDukeDennis&7, &fDarrenWatkins&7, &fKaiCenat&7. Place them where"
                    + "|&8   &7you want them to stand."
                    + "|&6✦ &fSet the beacon|&8   &7Stand at the compass spot and run &f/blissdev lostsouls set&7."
                    + "|&6✦ &fStart it|&8   &f/blissdev lostsouls start&7. After the story ends the particle"
                    + "|&8   &7beacon tracks each summoned soul live."
                    + "|&6✦ &fTrades used up|&8   &f/blissdev resetduke&7, &fresetdarren&7, &fresetkai&7 clear that"
                    + "|&8   &7soul's one-time trades and remove its trader."
                    + "|&8   &f/blissdev lostsouls info&7 prints the same thing in chat.";
            case "dragon" ->
                    "&7A points event with a shrinking border.|"
                    + "|&6✦ &fStart|&8   &f/blissdev dragongames Start&7 - everyone online joins, points"
                    + "|&8   &7and hearts reset and the border closes to 1000."
                    + "|&6✦ &fEnd|&8   &f/blissdev dragongames End&7"
                    + "|&6✦ &fRevive|&8   &f/blissdev dragongames Revive <player>&7 puts someone back in"
                    + "|&8   &7at 5 hearts."
                    + "|&6✦ &fWorth|&8   &f/blissdev worth <player> [amount]&7 reads or sets their worth."
                    + "|&6✦ &fBlood Moon|&8   &f/blissdev bloodmoonstart&7 and &fbloodmoonend&7. Only while the"
                    + "|&8   &7games are running. It forces night and spawns the wave."
                    + "|&6✦ &fTimers|&8   &f/blissdev glowing&7 (5h), &fdouble-energy&7 (2h), ended with"
                    + "|&8   &f/blissdev glowing-end&7 and &f/blissdev endtimer&7.";
            case "assessment" ->
                    "&7The Honored One, the compass and the control room.|"
                    + "|&6✦ &fPick the Honored One|&8   &f/sethonored [player]&7, cleared with &f/delhonored&7."
                    + "|&8   &7The menus also have &f/blissdev assessment honoredone&7."
                    + "|&6✦ &fCompass|&8   &f/blissdev assessment compass&7 hands out the tracker. It"
                    + "|&8   &7points at the Honored One and updates by itself."
                    + "|&6✦ &fControl room|&8   &f/blissdev assessment controlroom&7, then &fbuild&7, &fclear&7,"
                    + "|&8   &7&ftp&7, &fspawn&7 and &fanchor&7 for the room itself."
                    + "|&8   &7Inside, the panels cover &fabilities&7, &farmor&7, &fenchants&7,"
                    + "|&8   &7&fpotions&7, &fborder&7, &fdimension&7, &fsky&7 and &fjuggernaut&7."
                    + "|&6✦ &fSpawn point|&8   &f/crspawn set&7 where you stand."
                    + "|&6✦ &fLoss screen|&8   &f/holoss&7 shows or tests the loss sequence."
                    + "|&8   &7Bans and percents set in the room apply to every player at once.";
            case "items" ->
                    "&7Energy, tiers and handing out the custom gear.|"
                    + "|&6✦ &fEnergy|&8   &f/blissdev set-energy <player> <n>&7, &faddenergy <player> <n>&7"
                    + "|&6✦ &fTier|&8   &f/blissdev set-tier <player> <n>&7"
                    + "|&6✦ &fWatts|&8   &f/blissdev watts <player> <n>&7"
                    + "|&6✦ &fItems|&8   &f/blissdev megamace&7, &fprismaticblade&7, &fgiveobsidian&7,"
                    + "|&8   &7&frestoraionitems&7. The &f/blissdev bmenu&7 mythics page gives the same"
                    + "|&8   &7things by clicking, plus both armour sets."
                    + "|&6✦ &fRecipes|&8   &f/blissdev recipe upgrader | trader | repair | restoration&7"
                    + "|&6✦ &fPedestal|&8   &f/blissdev pedestal set | activate | deactivate&7"
                    + "|&6✦ &fPlayers|&8   &f/blissdev bmenu&7 → players shows everyone's gem, tier, energy and"
                    + "|&8   &7health. Left click to teleport, right click to open their inventory."
                    + "|&6✦ &fCooldowns|&8   &f/cd&7 clears your own. &f/blissdev bmenu&7 → reset all cooldowns"
                    + "|&8   &7clears everyone online.";
            case "mythic" ->
                    "&7The one-of-a-kind gems and weapons.|"
                    + "|&6✦ &fGive them|&8   &f/blissdev bmenu&7 → mythics. Click any item to get it."
                    + "|&8   &7Heretic, Auratus, Gold, Awakened Gold, the Binding Vow"
                    + "|&8   &7and the Prismatic Edge are all on that page."
                    + "|&6✦ &fPrismatic Edge|&8   &f/pedge give [player]&7. Its own settings are the"
                    + "|&8   &7&fbcfg::prismaticedge&7 values: parry window, dash, spin,"
                    + "|&8   &7combo reach and the ground carve."
                    + "|&8   &f/pedge charge <n>&7, &f/pedge cd&7 and &f/pedge clear&7 are for testing."
                    + "|&6✦ &fMega Mace|&8   &f/blissdev megamace&7 - smash, mega smash and mega leap."
                    + "|&6✦ &fCancel|&8   &f/blissdev mythiccancel&7 stops a mythic animation that is"
                    + "|&8   &7still running.";
            case "gold" ->
                    "&7The gold gem and its awakened form.|"
                    + "|&6✦ &fAbilities|&8   &7Rayler, Triple Beam, Snap / Golden Drill, Gilded Wrath,"
                    + "|&8   &7Prophet's Ladder and Mark of the Beast."
                    + "|&6✦ &fTune them|&8   &f/blissdev config&7 → gems → gold. Each one has its own"
                    + "|&8   &7on/off switch and cooldown percent."
                    + "|&6✦ &fHarvest config|&8   &7&fGold: remove victim gem&7 (config.yml &fgold-gem.harvest.remove-victim-gem&7)"
                    + "|&8   &7OFF = copy/harvest power without deleting the victim's gem."
                    + "|&8   &7ON  = removes victim's gem (auto-returns on harvester death if enabled)."
                    + "|&8   &7Use &f/goldharvest status&7 or &f/goldharvest mode <copy|remove>&7 live."
                    + "|&6✦ &fGive it|&8   &f/blissdev bmenu&7 → mythics → gold, or the awakened one next to it.";
            case "dream" ->
                    "&7The Golden Dream event.|"
                    + "|&8   &7This section has not been filled in yet."
                    + "|&8   &7Open this script and write what the event does"
                    + "|&8   &7into the dream part of &fbguideBody&7.";
            case "vows" ->
                    "&7Four different vows. They are not the same thing.|"
                    + "|&6✦ &fBinding Vow &8(fireball)|&8   &f/blissdev bindingvows&7 opens the settings:"
                    + "|&8   &7on/off, cooldown in seconds, charge speed, damage and"
                    + "|&8   &7explosion power, plus give and take for one player."
                    + "|&8   &7Left click charges, left click again fires. Standing on"
                    + "|&8   &7netherrack, magma, lava or fire charges twice as fast."
                    + "|&6✦ &fTrading, Link, Hotbar|&8   &f/blissdev vows&7 is the settings menu for these three."
                    + "|&8   &7Give them with &f/blissdev bvtrade&7, &fbvlink&7, &fbvhotbar&7"
                    + "|&8   &7&f<player> [amount]&7."
                    + "|&6✦ &fCheck and clear|&8   &f/blissdev bvstatus [player]&7 and &f/blissdev bvreset <player>&7"
                    + "|&8   &7The &fannounce trading vows&7 toggle broadcasts every trade.";
            case "itemtag" ->
                    "&7A tag written onto an item so the scripts can recognise it.|"
                    + "|&6✦ &fWhat uses it|&8   &7Strength's Bounty Hunter can track a bounty by item tag"
                    + "|&8   &7instead of by head. That is the &fStrength: item-tag bounty&7"
                    + "|&8   &7toggle in the config under gems."
                    + "|&6✦ &fWhy it matters|&8   &7Tagged items keep working after a rename or a repair,"
                    + "|&8   &7where a name check would not."
                    + "|&8   &7If a custom item stops being recognised, it has probably"
                    + "|&8   &7lost its tag - give a fresh one from &f/blissdev bmenu&7.";
            case "trouble" ->
                    "&7First thing to try when something is stuck.|"
                    + "|&6✦ &fAn ability does nothing|&8   &7Check it is not switched off, and not at 0%, in"
                    + "|&8   &f/blissdev config&7. A whole gem can be disabled too."
                    + "|&6✦ &fStuck on cooldown|&8   &f/cd&7 for yourself, &f/blissdev bmenu&7 → reset all cooldowns for"
                    + "|&8   &7everyone. The Prismatic Edge has its own &f/pedge cd&7."
                    + "|&6✦ &fFloating particles left behind|&8   &f/pedge clear&7 removes every Prismatic Edge display."
                    + "|&6✦ &fA mythic animation is stuck|&8   &f/blissdev mythiccancel&7, or &f/blissdev chaincancel&7"
                    + "|&8   &7for the chain."
                    + "|&6✦ &fAn event will not start|&8   &7Dragon Games has to be running before Blood Moon."
                    + "|&8   &7Only one timer can run at a time."
                    + "|&6✦ &fSomeone kept extra reach|&8   &7Reach resets on join. Ask them to relog."
                    + "|&6✦ &fLast resort|&8   &7Reset everything in the config, then set your numbers again.";
            default ->
                    "&7The questions that come up the most.|"
                    + "|&6? &fCan a player hold two gems|&8   &7Only if &fHold multiple gems&7 is on in the config."
                    + "|&6? &fDo merged gems use their own energy|&8   &7By default they use the player's. It is a toggle,"
                    + "|&8   &7along with whether they break at 0 energy."
                    + "|&6? &fWhat does the dragon egg do|&8   &7Holding it halves cooldowns, if the bonus is on."
                    + "|&6? &fDoes 0% mean no cooldown or no ability|&8   &7No cooldown. Switch the ability off to remove it."
                    + "|&6? &fDo fireballs break terrain|&8   &7Only with &fFireballs break blocks&7 on."
                    + "|&6? &fWho can use these menus|&8   &7Operators only. Everything here is op-gated."
                    + "|&6? &fWhere do settings live|&8   &7In &f{bliss::cfg::...}&7 variables, so they survive a"
                    + "|&8   &7restart. The scripts hold the defaults.";
        };
    }

    private static List<String> bguideCmds(String id) {
        return switch (id) {
            case "config" -> List.of("blissdev config;;&e⚙ ᴏᴘᴇɴ ᴄᴏɴꜰɪɢ");
            case "assessment" -> List.of(
                    "blissdev assessment honoredone;;&6☻ ʜᴏɴᴏʀᴇᴅ ᴏɴᴇ",
                    "blissdev assessment compass;;&e◈ ᴄᴏᴍᴘᴀꜱꜱ");
            case "vows" -> List.of(
                    "blissdev bindingvows;;&c🔥 ʙɪɴᴅɪɴɢ ᴠᴏᴡ",
                    "blissdev vows;;&e✦ ᴏᴛʜᴇʀ ᴠᴏᴡꜱ");
            case "items" -> List.of("cd;;&a⟳ ʀᴇꜱᴇᴛ ᴍʏ ᴄᴅꜱ");
            case "trouble" -> List.of(
                    "cd;;&a⟳ ʀᴇꜱᴇᴛ ᴍʏ ᴄᴅꜱ",
                    "pedge clear;;&b✖ ᴄʟᴇᴀʀ ᴇᴅɢᴇ ꜰx");
            case "villager" -> List.of("blissdev lostsouls info;;&a◉ ʟᴏꜱᴛ ꜱᴏᴜʟꜱ ɪɴꜰᴏ");
            default -> List.of();
        };
    }

    /** Skript {@code bguideHome(p)} — called from {@code /blissguide} and {@code /blissdev guide}. */
    public static void bguideHome(Player p) {
        String b = "&6&lʙʟɪꜱꜱ ᴀᴅᴍɪɴ ɢᴜɪᴅᴇ\n"
                + "&7ꜱᴇᴛᴛɪɴɢ ᴛʜᴇ ꜱᴇʀᴠᴇʀ ᴜᴘ, ʀᴜɴɴɪɴɢ ᴇᴠᴇʀʏ ᴇᴠᴇɴᴛ,\n"
                + "&7ᴀɴᴅ ᴇᴠᴇʀʏ ᴀᴅᴍɪɴ ᴄᴏᴍᴍᴀɴᴅ.\n"
                + LINE + "\n&8ᴘɪᴄᴋ ᴀ ꜱᴇᴄᴛɪᴏɴ.";
        List<ActionButton> actions = new ArrayList<>();
        for (String s : GUIDE_SECS) {
            actions.add(dynButton(bguideName(s),
                    bguideName(s) + "\n" + LINE + "\n&7" + bguideTip(s)
                            + "\n\n&6» ᴄʟɪᴄᴋ ᴛᴏ ʀᴇᴀᴅ",
                    "blissdev:guide_sec", "{sec:\"" + s + "\"}"));
        }
        actions.add(dynButton("&7« ʙᴀᴄᴋ ᴛᴏ ᴍᴇɴᴜ", "&7ɢᴏ ʙᴀᴄᴋ ᴛᴏ &f/ʙᴍᴇɴᴜ",
                "blissdev:hub_tab", "{tab:\"home\"}"));

        showMultiAction(p, bhubTitle("ᴀᴅᴍɪɴ ɢᴜɪᴅᴇ"), 3,
                List.of(DialogBody.plainMessage(Text.mm(b))),
                List.of(), actions);
    }

    private static void bguideSection(Player p, String id) {
        StringBuilder b = new StringBuilder(bguideName(id) + "\n" + LINE);
        for (String line : bguideBody(id).split("\\|", -1)) {
            b.append("\n").append(line);
        }
        List<ActionButton> actions = new ArrayList<>();
        for (String entry : bguideCmds(id)) {
            String[] c = entry.split(";;", -1);
            if (c.length >= 2) {
                actions.add(dynButton(c[1], "&7ʀᴜɴꜱ &f/" + c[0],
                        "blissdev:guide_cmd",
                        "{cmd:\"" + escSnbt(c[0]) + "\"}"));
            }
        }
        actions.add(dynButton("&7« ʙᴀᴄᴋ", "&7ʙᴀᴄᴋ ᴛᴏ ᴛʜᴇ ꜱᴇᴄᴛɪᴏɴ ʟɪꜱᴛ",
                "blissdev:guide_home"));

        showMultiAction(p, bhubTitle(Text.strip(bguideName(id))), 2,
                List.of(DialogBody.plainMessage(Text.mm(b.toString()))),
                List.of(), actions);
    }

    // ==================================================================
    // Listeners (Chest GUI + Paper Dialog CustomClick)
    // ==================================================================

    private final class ConfigListener implements Listener {

        @EventHandler
        public void onInventoryClick(InventoryClickEvent event) {
            if (!(event.getWhoClicked() instanceof Player player)) {
                return;
            }
            String u = player.getUniqueId().toString();
            Object guiObj = Vars.getTemp("-bhub::gui::" + u);
            if (!(guiObj instanceof Inventory gui)
                    || !gui.equals(event.getView().getTopInventory())) {
                return;
            }
            event.setCancelled(true);
            if (!gui.equals(event.getClickedInventory())) {
                return;
            }
            if (!Bliss.isOpOrAdmin(player)) {
                player.closeInventory();
                return;
            }
            int slot = event.getSlot();
            String act = Vars.getTempString("-bhub::act::" + u + "::" + slot, null);
            ClickType ct = event.getClick();
            if (ct == ClickType.RIGHT || ct == ClickType.SHIFT_RIGHT) {
                String alt = Vars.getTempString(
                        "-bhub::alt::" + u + "::" + slot, null);
                if (alt != null) {
                    act = alt;
                }
            }
            if (act == null) {
                return;
            }
            player.playSound(player.getLocation(), "ui.button.click", 0.35f, 1.2f);
            bhubDo(player, act);
        }

        @EventHandler
        public void onInventoryDrag(org.bukkit.event.inventory.InventoryDragEvent event) {
            if (!(event.getWhoClicked() instanceof Player player)) {
                return;
            }
            Object guiObj = Vars.getTemp("-bhub::gui::" + player.getUniqueId());
            if (guiObj instanceof Inventory gui
                    && gui.equals(event.getView().getTopInventory())) {
                event.setCancelled(true);
            }
        }

        @EventHandler
        public void onInventoryClose(InventoryCloseEvent event) {
            if (!(event.getPlayer() instanceof Player player)) {
                return;
            }
            String u = player.getUniqueId().toString();
            Object guiObj = Vars.getTemp("-bhub::gui::" + u);
            if (guiObj instanceof Inventory gui
                    && gui.equals(event.getInventory())) {
                Vars.deleteTemp("-bhub::gui::" + u);
                Vars.deleteTemp("-bhub::act::" + u + "::*");
                Vars.deleteTemp("-bhub::alt::" + u + "::*");
            }
        }

        @EventHandler
        public void onQuit(PlayerQuitEvent event) {
            String u = event.getPlayer().getUniqueId().toString();
            Vars.deleteTemp("-bhub::gui::" + u);
            Vars.deleteTemp("-bhub::act::" + u + "::*");
            Vars.deleteTemp("-bhub::alt::" + u + "::*");
        }

        @EventHandler
        public void onCustomClick(PlayerCustomClickEvent event) {
            if (!(event.getCommonConnection() instanceof PlayerGameConnection conn)) {
                return;
            }
            Player p = conn.getPlayer();
            if (p == null || !Bliss.isOpOrAdmin(p)) {
                return;
            }
            String k = event.getIdentifier().asString();

            // Hub custom clicks
            if ("blissdev:hub_tab".equals(k)) {
                String tab = nbtString(event, "tab", "home");
                bhubOpen(p, tab);
                return;
            }
            if ("blissdev:hub_cmd".equals(k)) {
                String cmd = nbtString(event, "cmd", null);
                if (cmd != null && !cmd.isEmpty()) {
                    p.performCommand(cmd);
                }
                return;
            }

            // Admin guide custom clicks
            if ("blissdev:guide_home".equals(k)) {
                p.playSound(p.getLocation(), "ui.button.click", 0.35f, 1.2f);
                bguideHome(p);
                return;
            }
            if ("blissdev:guide_sec".equals(k)) {
                p.playSound(p.getLocation(), "ui.button.click", 0.35f, 1.2f);
                String sec = nbtString(event, "sec", "");
                if (!GUIDE_SECS.contains(sec)) {
                    bguideHome(p);
                } else {
                    bguideSection(p, sec);
                }
                return;
            }
            if ("blissdev:guide_cmd".equals(k)) {
                p.playSound(p.getLocation(), "ui.button.click", 0.35f, 1.2f);
                String cmd = nbtString(event, "cmd", null);
                if (cmd != null && !cmd.isEmpty()) {
                    p.performCommand(cmd);
                }
                return;
            }

            // blissdev:* config dialogs
            if (k.startsWith("blissdev:")) {
                p.playSound(p.getLocation(), "ui.button.click", 0.35f, 1.2f);
                handleBlissDevClick(p, k, event);
                return;
            }

            // bliss:cfg* & bliss:pe_* dialogs
            if (k.startsWith("bliss:cfg") || k.startsWith("bliss:pe_")) {
                p.playSound(p.getLocation(), "ui.button.click", 0.35f, 1.2f);
                handleBlissConfigClick(p, k, event);
            }
        }

        private void handleBlissDevClick(Player p, String k,
                                         PlayerCustomClickEvent event) {
            switch (k) {
                case "blissdev:cfg_main" -> bcfgMainDialog(p);
                case "blissdev:cfg_gem" -> bcfgGemDialog(p, nbtString(event, "gem", ""));
                case "blissdev:cfg_global" -> bcfgGlobalDialog(p);
                case "blissdev:cfg_options" -> {
                    String cat = nbtString(event, "cat", "");
                    if (OPT_CATS.contains(cat)) {
                        bcfgOptionsDialog(p, cat);
                    } else {
                        bcfgOptionsHome(p);
                    }
                }
                case "blissdev:cfg_vow" -> bcfgVowDialog(p);
                case "blissdev:save_gem" -> {
                    String gem = nbtString(event, "gem", "");
                    if (Boolean.FALSE.equals(nbtBool(event, "gem_on"))) {
                        Vars.set("bliss::cfg::gemoff::" + gem, true);
                    } else {
                        Vars.delete("bliss::cfg::gemoff::" + gem);
                    }
                    for (String a : abilsOf(gem)) {
                        if (Boolean.FALSE.equals(nbtBool(event, "on_" + a))) {
                            Vars.set("bliss::cfg::off::" + a, true);
                        } else {
                            Vars.delete("bliss::cfg::off::" + a);
                        }
                        Float v = nbtFloat(event, "cd_" + a);
                        if (v != null) {
                            double clamped = bcfgClamp(v, 0, 300, 5);
                            if (clamped == 100.0) {
                                Vars.delete("bliss::cfg::cd::" + a);
                            } else {
                                Vars.set("bliss::cfg::cd::" + a, clamped);
                            }
                        }
                    }
                    bcfgMsg(p, "&a✔ Saved "
                            + Vars.getTempString("-bcfg::gemname::" + gem, gem)
                            + "&a settings.");
                    bcfgGemDialog(p, gem);
                }
                case "blissdev:default_gem" -> {
                    String gem = nbtString(event, "gem", "");
                    Vars.delete("bliss::cfg::gemoff::" + gem);
                    for (String a : abilsOf(gem)) {
                        Vars.delete("bliss::cfg::off::" + a);
                        Vars.delete("bliss::cfg::cd::" + a);
                    }
                    bcfgMsg(p, "&e↺ "
                            + Vars.getTempString("-bcfg::gemname::" + gem, gem)
                            + " &ewas put back to default.", "warn");
                    bcfgGemDialog(p, gem);
                }
                case "blissdev:save_global" -> {
                    Float v = nbtFloat(event, "global_cd");
                    if (v != null) {
                        double clamped = bcfgClamp(v, 0, 300, 5);
                        if (clamped == 100.0) {
                            Vars.delete("bliss::cfg::globalcd");
                        } else {
                            Vars.set("bliss::cfg::globalcd", clamped);
                        }
                    }
                    if (Boolean.FALSE.equals(nbtBool(event, "dragonegg"))) {
                        Vars.set("bliss::cfg::dragonegg", false);
                    } else {
                        Vars.delete("bliss::cfg::dragonegg");
                    }
                    bcfgMsg(p, "&a✔ Saved global settings.");
                    bcfgGlobalDialog(p);
                }
                case "blissdev:reset_cds" -> {
                    for (Player pl : Bukkit.getOnlinePlayers()) {
                        Bliss.resetCooldown(pl);
                    }
                    bcfgMsg(p, "&b⟳ Reset every online player's cooldowns.");
                    bcfgGlobalDialog(p);
                }
                case "blissdev:reset_all_ask" -> bcfgConfirm(p,
                        "&c&l⚠ ʀᴇꜱᴇᴛ ᴇᴠᴇʀʏᴛʜɪɴɢ?",
                        "&7ᴘᴜᴛꜱ ᴇᴠᴇʀʏ ɢᴇᴍ, ᴀʙɪʟɪᴛʏ, ʙɪɴᴅɪɴɢ ᴠᴏᴡ\n&7ᴀɴᴅ ꜱᴇʀᴠᴇʀ ᴏᴘᴛɪᴏɴ ʙᴀᴄᴋ ᴛᴏ ᴅᴇꜰᴀᴜʟᴛꜱ.",
                        "&c&lʏᴇꜱ, ʀᴇꜱᴇᴛ", "blissdev:reset_all",
                        "blissdev:cfg_main", "");
                case "blissdev:reset_all" -> {
                    Vars.delete("bliss::cfg::*");
                    Vars.delete("bliss::cfg::cd::*");
                    Vars.delete("bliss::cfg::off::*");
                    Vars.delete("bliss::cfg::gemoff::*");
                    Vars.delete("bliss::cfg::opt::*");
                    Vars.delete("bliss::cfg::vow::*");
                    bcfgResetOptions("all");
                    bcfgMsg(p, "&c⚠ Everything was reset to defaults.", "warn");
                    bcfgMainDialog(p);
                }
                case "blissdev:save_options" -> {
                    String cat = nbtString(event, "cat", "general");
                    int c = 0;
                    for (String id : bcfgOptIdsOf(cat)) {
                        Boolean b = nbtBool(event, "opt_" + id);
                        if (b != null) {
                            if (b != bcfgOptGet(id)) {
                                c++;
                            }
                            Vars.set("bliss::cfg::opt::" + id, b);
                            bcfgOptSet(id, b);
                        }
                    }
                    bcfgMsg(p, "&a✔ Saved " + Text.strip(bcfgOptCatName(cat))
                            + " &7(" + c + " changed)");
                    bcfgOptionsDialog(p, cat);
                }
                case "blissdev:reset_opts_ask" -> {
                    String cat = nbtString(event, "cat", "general");
                    bcfgConfirm(p, "&c&l↺ ʀᴇꜱᴇᴛ ᴛʜɪꜱ ᴘᴀɢᴇ?",
                            "&7ᴘᴜᴛꜱ ᴇᴠᴇʀʏ ᴏᴘᴛɪᴏɴ ᴏɴ " + bcfgOptCatName(cat)
                                    + "\n&7ʙᴀᴄᴋ ᴛᴏ ɪᴛꜱ ᴏᴘᴛɪᴏɴꜱ.ꜱᴋ ᴠᴀʟᴜᴇ.",
                            "&c&lʏᴇꜱ, ʀᴇꜱᴇᴛ", "blissdev:reset_opts",
                            "blissdev:cfg_options", cat);
                }
                case "blissdev:reset_opts" -> {
                    String cat = nbtString(event, "cat", "general");
                    bcfgResetOptions(cat);
                    bcfgMsg(p, "&e↺ " + Text.strip(bcfgOptCatName(cat))
                            + " was put back to default.", "warn");
                    bcfgOptionsDialog(p, cat);
                }
                case "blissdev:merged_save" -> {
                    Boolean useE = nbtBool(event, "mg_energy");
                    if (useE != null) {
                        Vars.set("bliss::cfg::opt::mergedenergy", useE);
                        bcfgOptSet("mergedenergy", useE);
                    }
                    Boolean brk = nbtBool(event, "mg_break");
                    if (brk != null) {
                        Vars.set("bliss::cfg::opt::mergedbreak", brk);
                        bcfgOptSet("mergedbreak", brk);
                    }
                    Float def = nbtFloat(event, "mg_default");
                    if (def != null) {
                        Vars.set("bliss::cfg::mergeddefault",
                                bcfgClamp(def, 1, 10, 1));
                    }
                    Float reach = nbtFloat(event, "mg_reach");
                    if (reach != null) {
                        Vars.set("bliss::cfg::mergedreach",
                                bcfgClamp(reach, 2, 12, 1));
                    }
                    Vars.deleteTemp("-mg::energy::*");
                    bcfgMsg(p, "&a✔ Saved merged gem settings.");
                    mergedDialog(p);
                }
                case "blissdev:vow_save" -> {
                    if (Boolean.FALSE.equals(nbtBool(event, "vow_on"))) {
                        Vars.set("bliss::cfg::vow::off", true);
                        for (Player pl : Bukkit.getOnlinePlayers()) {
                            cancelChargingVow(pl);
                        }
                    } else {
                        Vars.delete("bliss::cfg::vow::off");
                    }
                    Float cd = nbtFloat(event, "vow_cd");
                    if (cd != null) {
                        Vars.set("bliss::cfg::vow::cd", bcfgClamp(cd, 5, 300, 5));
                    }
                    Float ch = nbtFloat(event, "vow_charge");
                    if (ch != null) {
                        Vars.set("bliss::cfg::vow::charge", bcfgClamp(ch, 25, 300, 25));
                    }
                    Float dm = nbtFloat(event, "vow_dmg");
                    if (dm != null) {
                        Vars.set("bliss::cfg::vow::dmg", bcfgClamp(dm, 0, 300, 25));
                    }
                    Float bo = nbtFloat(event, "vow_boom");
                    if (bo != null) {
                        Vars.set("bliss::cfg::vow::boom", bcfgClamp(bo, 0, 200, 25));
                    }
                    bcfgMsg(p, "&a✔ Saved Binding Vow settings.");
                    bcfgVowDialog(p);
                }
                case "blissdev:vow_default" -> {
                    Vars.delete("bliss::cfg::vow::*");
                    bcfgMsg(p, "&e↺ Binding Vow was put back to default.", "warn");
                    bcfgVowDialog(p);
                }
                case "blissdev:vow_give" -> {
                    Player t = resolveVowTarget(p, event);
                    if (t != null) {
                        ItemStack vow = tempItem("Bliss.Fire.Vow");
                        if (vow != null) {
                            ItemStack one = vow.clone();
                            one.setAmount(1);
                            t.getInventory().addItem(one);
                        }
                        bcfgMsg(p, "&a✚ Gave a Binding Vow to ", "ok",
                                "&f" + t.getName());
                    }
                    bcfgVowDialog(p);
                }
                case "blissdev:vow_take" -> {
                    Player t = resolveVowTarget(p, event);
                    if (t != null) {
                        int c = 0;
                        ItemStack[] contents = t.getInventory().getContents();
                        for (int i = 0; i < contents.length; i++) {
                            ItemStack it = contents[i];
                            if (it != null && "VowGem".equals(Bliss.getGem(it))) {
                                c += it.getAmount();
                                t.getInventory().setItem(i, null);
                            }
                        }
                        ItemStack off = t.getInventory().getItemInOffHand();
                        if (off != null && "VowGem".equals(Bliss.getGem(off))) {
                            c += off.getAmount();
                            t.getInventory().setItemInOffHand(null);
                        }
                        cancelChargingVow(t);
                        bcfgMsg(p, "&c✖ Took &f" + c
                                + " &cBinding Vow gem(s) from ",
                                "warn", "&f" + t.getName());
                    }
                    bcfgVowDialog(p);
                }
                default -> { }
            }
        }

        private void handleBlissConfigClick(Player p, String k,
                                            PlayerCustomClickEvent event) {
            switch (k) {
                case "bliss:cfg_home" -> bcHome(p);
                case "bliss:cfg_page" -> bcPage(p, nbtString(event, "page", "gems"));
                case "bliss:cfg_sub" -> bcSub(p, nbtString(event, "sub", "normalgems"));
                case "bliss:cfg_cmd" -> {
                    String cmd = nbtString(event, "cmd", null);
                    if (cmd != null && !cmd.isEmpty()) {
                        p.performCommand(cmd);
                    }
                }
                case "bliss:pe_save" -> {
                    savePeNum(event, "parryItemCd", 0, 120, 5);
                    savePeNum(event, "parryPerfect", 2, 20, 1);
                    savePeNum(event, "parryWindow", 4, 40, 1);
                    savePeNum(event, "slashDamage", 0, 20, 0.5);
                    savePeNum(event, "slashRange", 2, 32, 1);
                    savePeNum(event, "longDamage", 0, 20, 0.5);
                    savePeNum(event, "longRadius", 2, 20, 1);
                    savePeNum(event, "dashesForSpin", 1, 6, 1);
                    savePeNum(event, "dashSpeed", 0.5, 3, 0.25);
                    savePeNum(event, "reachMax", 3, 8, 0.25);
                    savePeNum(event, "carvelen", 0, 16, 1);
                    savePeNum(event, "regen", 0, 600, 20);
                    savePeBool(event, "carve");
                    savePeBool(event, "reachEnabled");
                    bcfgMsg(p, "&a✔ Saved Prismatic Blade settings.");
                    bcBladeDialog(p);
                }
                case "bliss:pe_default" -> {
                    Vars.delete("bcfg::prismaticedge::*");
                    pEdgeCfgDefaults();
                    bcfgMsg(p, "&e↺ Prismatic Blade was put back to default.",
                            "warn");
                    bcBladeDialog(p);
                }
                default -> { }
            }
        }

        private void savePeNum(PlayerCustomClickEvent event, String key,
                               double lo, double hi, double step) {
            Float v = nbtFloat(event, "pe_" + key);
            if (v != null) {
                Vars.set("bcfg::prismaticedge::" + key,
                        bcfgClamp(v, lo, hi, step));
            }
        }

        private void savePeBool(PlayerCustomClickEvent event, String key) {
            Boolean b = nbtBool(event, "pe_" + key);
            if (b != null) {
                Vars.set("bcfg::prismaticedge::" + key, b);
            }
        }

        private Player resolveVowTarget(Player admin,
                                        PlayerCustomClickEvent event) {
            String name = nbtString(event, "vow_target", "");
            Player t = name.isEmpty() ? null : Bukkit.getPlayerExact(name);
            if (t == null && !name.isEmpty()) {
                t = Bukkit.getPlayer(name);
            }
            if (t == null) {
                bcfgMsg(admin, "&cNo online player called ", "error",
                        "&f" + name);
            }
            return t;
        }

        private void cancelChargingVow(Player pl) {
            UUID uuid = pl.getUniqueId();
            if (Boolean.TRUE.equals(Vars.getTemp("-ChargingFireballVow::" + uuid))) {
                Vars.setTemp("-ChargingFireballVow::" + uuid, false);
                Object disp = Vars.getTemp("-fireDisplayVow::" + uuid);
                if (disp instanceof Entity e && !e.isDead()) {
                    e.remove();
                }
                Object barObj = Vars.getTemp("-Fireball::BarVow::" + uuid);
                if (barObj instanceof BossBar bar) {
                    pl.hideBossBar(bar);
                } else if (barObj instanceof org.bukkit.boss.BossBar bukkitBar) {
                    bukkitBar.removePlayer(pl);
                }
            }
        }
    }

    // ==================================================================
    // Response NBT / SNBT extraction & compatibility helpers
    // ==================================================================

    private static String nbtString(PlayerCustomClickEvent event, String key,
                                    String def) {
        DialogResponseView view = event.getDialogResponseView();
        if (view != null) {
            String v = view.getText(key);
            if (v != null) {
                return v;
            }
        }
        BinaryTagHolder tag = event.getTag();
        if (tag != null) {
            String snbt = tag.string();
            Pattern pat = Pattern.compile(
                    "(?:^|[,{\\s])\"?" + Pattern.quote(key)
                            + "\"?\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"");
            Matcher m = pat.matcher(snbt);
            if (m.find()) {
                return m.group(1).replace("\\\"", "\"").replace("\\\\", "\\");
            }
        }
        return def;
    }

    private static Boolean nbtBool(PlayerCustomClickEvent event, String key) {
        DialogResponseView view = event.getDialogResponseView();
        return view != null ? view.getBoolean(key) : null;
    }

    private static Float nbtFloat(PlayerCustomClickEvent event, String key) {
        DialogResponseView view = event.getDialogResponseView();
        return view != null ? view.getFloat(key) : null;
    }

    private static String escSnbt(String raw) {
        return raw.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static Object tempCompat(String key) {
        Object v = Vars.getTemp("-" + key);
        return v != null ? v : Vars.getTemp(key);
    }

    private static ItemStack tempItem(String key) {
        Object v = tempCompat(key);
        return v instanceof ItemStack stack ? stack : null;
    }

    private static double asDouble(Object v, double fallback) {
        return v instanceof Number n ? n.doubleValue() : fallback;
    }

    private static String fmtNum(double d) {
        if (d == Math.rint(d)) {
            return String.valueOf((long) d);
        }
        return String.valueOf(d);
    }

    // Fallback implementations for helpers defined in external add-on scripts
    private static int tvGemSlot(Player p) {
        ItemStack[] contents = p.getInventory().getContents();
        for (int i = 0; i < contents.length; i++) {
            ItemStack it = contents[i];
            if (it != null && Bliss.isGem(it)) {
                return i;
            }
        }
        return -1;
    }

    private static String mgTitle(String gem) {
        return bhubGemName(gem == null ? "" : gem.toLowerCase(Locale.ROOT));
    }

    private static int mgDefaultEnergy() {
        Object v = Vars.get("bliss::cfg::mergeddefault");
        if (v instanceof Number n) {
            return n.intValue();
        }
        Object opt = Vars.getTemp("-Options::Merged::Energy");
        return opt instanceof Number n ? n.intValue() : 5;
    }

    private static int mgReach() {
        Object v = Vars.get("bliss::cfg::mergedreach");
        if (v instanceof Number n) {
            return n.intValue();
        }
        Object opt = Vars.getTemp("-Options::Merged::Reach");
        return opt instanceof Number n ? n.intValue() : 5;
    }

    private static int mgEnergy(Player p) {
        if (!Boolean.FALSE.equals(
                Vars.getTemp("-Options::Merged::UsePlayerEnergy"))) {
            int slot = tvGemSlot(p);
            if (slot >= 0) {
                Integer e = Bliss.getEnergy(p.getInventory().getItem(slot));
                if (e != null) {
                    return e;
                }
            }
        }
        return mgDefaultEnergy();
    }

    private static ItemStack buildAwakenedGoldGem(String gem) {
        ItemStack awk = Vars.getItem("Bliss.AwakenedGoldGem");
        if (awk != null) {
            return awk.clone();
        }
        ItemStack full = tempItem("Bliss.Gold.Full.Gem");
        if (full != null) {
            return full.clone();
        }
        return tempItem("Bliss.Gold.Gem");
    }
}
