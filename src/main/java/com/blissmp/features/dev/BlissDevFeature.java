package com.blissmp.features.dev;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.commands.CommandManager;
import com.blissmp.features.vows.LinkVowFeature;
import com.blissmp.features.vows.TrackVowFeature;
import com.blissmp.features.vows.TradeVowFeature;
import com.blissmp.features.events.DragonGamesFeature;
import com.blissmp.features.events.ProgFeature;
import com.blissmp.features.events.ProgPortalFeature;
import com.blissmp.managers.ProgressionConfig;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Shulker;
import org.bukkit.entity.Villager;
import org.bukkit.entity.Wither;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;

/**
 * Conversion of {@code Dev/blissdev.sk} — installs {@link HonoredControlRoom}
 * and registers the {@code /blissdev} admin mega-command (48 subcommands +
 * full tab completion, progression phases, pedestal builder, portal scanner,
 * wither ritual, glowing / double-energy timers, flower VFX, Prophet Speech
 * dialogue sequence, and shortcuts to every Bliss SMP subsystem).
 */
public final class BlissDevFeature implements Feature {

    private static final List<String> SUBCOMMANDS = List.of(
            "help", "chain", "assessment", "dragongames", "worth",
            "bloodmoonstart", "bloodmoonend", "glowing", "double-energy",
            "glowing-end", "endtimer", "lostsouls", "lost-souls", "gems",
            "villagersoul", "giveobsidian", "prog", "set-wither", "wither",
            "resetduke", "resetdarren", "resetkai", "progportal",
            "restoraionitems", "restorationitems", "pedestal", "watts", "recipe", "set-tier",
            "addenergy", "set-energy", "mythiccancel", "chaincancel",
            "megamace", "prismaticblade", "testprophet", "flower", "config",
            "bmenu", "guide", "blade", "bindingvows", "vows", "bvtrade",
            "bvlink", "bvhotbar", "bvstatus", "bvreset", "reload", "awakening", "goldendream");

    private static final List<String> NORMAL_GEMS = List.of(
            "strength", "speed", "fire", "life", "puff", "wealth", "astra", "flux");

    private static Consumer<Player> auratusResetHook = p -> {};

    private BlissMP plugin;
    private HonoredControlRoom controlRoom;

    public static void setAuratusResetHook(Consumer<Player> hook) {
        auratusResetHook = hook != null ? hook : p -> {};
    }

    @Override
    public String name() {
        return "Dev/blissdev.sk";
    }

    @Override
    public void enable(BlissMP plugin) {
        this.plugin = plugin;
        this.controlRoom = new HonoredControlRoom(plugin);
        this.controlRoom.enable();
        SpecialWorldAutoLoad.restore(plugin);
        plugin.getCommands().register(new BlissDevCommand(), "blissdev");
    }

    @Override
    public void disable() {
        if (controlRoom != null) {
            controlRoom.disable();
        }
    }

    // ==================================================================
    // /blissdev command & tab completion
    // ==================================================================

    private final class BlissDevCommand implements CommandManager.CommandHandler {

        @Override
        public boolean execute(CommandSender sender, String label, String[] args) {
            if (!Bliss.isOpOrAdmin(sender)) {
                Text.send(sender, "&cOnly operators can use /blissdev.");
                return true;
            }
            String sub = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "help";
            String a1 = args.length > 1 ? args[1] : null;
            String a2 = args.length > 2 ? args[2] : null;
            String a3 = args.length > 3 ? args[3] : null;
            Player player = sender instanceof Player p ? p : null;

            switch (sub) {
                case "help" -> sendHelp(sender);
                case "dragongames" -> handleDragonGames(sender, a1, a2);
                case "worth" -> handleWorth(sender, a1, a2);
                case "bloodmoonstart" -> handleBloodMoonStart(sender);
                case "bloodmoonend" -> handleBloodMoonEnd(sender);
                case "glowing" -> startGlowingTimer(sender);
                case "glowing-end" -> stopGlowingTimer(sender);
                case "double-energy" -> startDoubleEnergyTimer(sender, player);
                case "endtimer" -> stopDoubleEnergyTimer(sender);
                case "lostsouls", "lost-souls" -> handleLostSouls(sender, player, sub, a1);
                case "villagersoul" -> handleVillagerSoul(player, a1);
                case "resetduke" -> {
                    Vars.delete("duke_helmet_used");
                    Vars.delete("duke_leggings_used");
                    Vars.delete("duke_mace_used");
                    killTraders("duke_dennis");
                    Text.send(sender, "&aDukeDennis trades reset!");
                }
                case "resetdarren" -> {
                    Vars.delete("darren_chest_used");
                    Vars.delete("darren_boots_used");
                    Vars.delete("darren_mace_used");
                    killTraders("darren_watkins");
                    Text.send(sender, "&aDarrenWatkins trades reset!");
                }
                case "resetkai" -> {
                    Vars.delete("kai_sword_used");
                    Vars.delete("kai_axe_used");
                    Vars.delete("kai_mace_used");
                    killTraders("kaicenat");
                    Text.send(sender, "&aKaiCenat trades reset!");
                }
                case "gems" -> {
                    if (player != null) {
                        MenuFeature.gemGui(player);
                    }
                }
                case "config" -> {
                    if (player == null) {
                        Text.send(sender, "&cOpen this in game.");
                        return true;
                    }
                    BlissConfigFeature.bcHome(player);
                }
                case "bmenu", "menu" -> {
                    if (player == null) {
                        Text.send(sender, "&cOpen this in game.");
                        return true;
                    }
                    BlissConfigFeature.bhubOpen(player, a1 != null ? a1 : "home");
                }
                case "guide", "help2", "adminguide" -> {
                    if (player == null) {
                        Text.send(sender, "&cOpen this in game.");
                        return true;
                    }
                    BlissConfigFeature.bguideHome(player);
                }
                case "blade", "pedge" -> {
                    if (player == null) {
                        Text.send(sender, "&cOpen this in game.");
                        return true;
                    }
                    BlissConfigFeature.bcBladeDialog(player);
                }
                case "bindingvows", "bindingvow" -> {
                    if ("merged".equalsIgnoreCase(a1) || "link".equalsIgnoreCase(a1)) {
                        Player first = a2 == null ? player : Bukkit.getPlayerExact(a2);
                        Player second = a3 == null ? null : Bukkit.getPlayerExact(a3);
                        if (first == null || second == null) {
                            Text.send(sender, "&cUsage: /blissdev bindingvow merged <player> <partner>");
                            return true;
                        }
                        if (!LinkVowFeature.link(first, second)) {
                            Text.send(sender, "&cChoose different players without existing vows.");
                            return true;
                        }
                        Text.send(sender, "&aLinked " + first.getName() + " and " + second.getName() + ".");
                        return true;
                    }
                    if ("custom".equalsIgnoreCase(a1) || "give".equalsIgnoreCase(a1)) {
                        if (!"pinity".equalsIgnoreCase(a2) && !"track".equalsIgnoreCase(a2)
                                && !"trade".equalsIgnoreCase(a2)) {
                            Text.send(sender, "&cAvailable custom vows: pinity, track, trade.");
                            return true;
                        }
                        Player target = a3 == null ? player : Bukkit.getPlayerExact(a3);
                        if (target == null) {
                            Text.send(sender, "&cThat player isn't online; specify a player if using console.");
                            return true;
                        }
                        String key = "vow::of::" + target.getUniqueId();
                        String existing = Vars.getString(key, "");
                        if (!existing.isEmpty() && !a2.equalsIgnoreCase(existing)) {
                            Text.send(sender, "&cThat player already has a vow; remove it before assigning another.");
                            return true;
                        }
                        String vow = a2.toLowerCase(Locale.ROOT);
                        Vars.set(key, vow);
                        Vars.set("vow::name::" + target.getUniqueId(), target.getName());
                        Text.send(sender, "&a" + vow + " vow assigned to " + target.getName() + ".");
                        Text.send(target, "&aYour " + vow + " binding vow is active.");
                        return true;
                    }
                    if ("remove".equalsIgnoreCase(a1)) {
                        Player target = a2 == null ? player : Bukkit.getPlayerExact(a2);
                        if (target == null) {
                            Text.send(sender, "&cThat player isn't online; specify a player if using console.");
                            return true;
                        }
                        String key = "vow::of::" + target.getUniqueId();
                        if (LinkVowFeature.hasLink(target.getUniqueId())) {
                            LinkVowFeature.unlink(target);
                            Text.send(sender, "&aLinked vow removed from " + target.getName() + ".");
                            return true;
                        }
                        String existing = Vars.getString(key, "");
                        if (!"pinity".equalsIgnoreCase(existing) && !"track".equalsIgnoreCase(existing)
                                && !"trade".equalsIgnoreCase(existing)) {
                            Text.send(sender, "&cThat player does not have a supported vow.");
                            return true;
                        }
                        if ("track".equalsIgnoreCase(existing)) TrackVowFeature.clearPlayer(target);
                        if ("trade".equalsIgnoreCase(existing)) TradeVowFeature.cancelSession(target.getUniqueId());
                        Vars.delete(key);
                        Vars.delete("vow::name::" + target.getUniqueId());
                        Text.send(sender, "&a" + existing + " vow removed from " + target.getName() + ".");
                        Text.send(target, "&7Your " + existing + " binding vow was removed.");
                        return true;
                    }
                    if (player == null) {
                        Text.send(sender, "&cOpen this in game.");
                        return true;
                    }
                    BlissConfigFeature.bcfgVowDialog(player);
                }
                case "vows" -> {
                    if (player == null) {
                        Text.send(sender, "&cOpen this in game.");
                        return true;
                    }
                    BlissConfigFeature.vowsDialog(player);
                }
                case "bvtrade", "bvlink", "bvhotbar" -> handleBvGive(sender, player, sub, a1, a2);
                case "bvstatus" -> handleBvStatus(sender, player, a1);
                case "bvreset" -> handleBvReset(sender, a1);
                case "giveobsidian" -> {
                    if (player != null) {
                        ItemStack obi = HonoredControlRoom.tempItem("enchobi");
                        if (obi != null) {
                            ItemStack one = obi.clone();
                            one.setAmount(1);
                            player.getInventory().addItem(one);
                        }
                        ProgFeature.refreshEnchantedObsidianGlow(player);
                    }
                }
                case "megamace" -> {
                    if (player == null) {
                        Text.send(sender, "&cRun this in game.");
                        return true;
                    }
                    ItemStack mace = Vars.getItem("Mega::Mace");
                    if (mace == null && Vars.getTemp("Mega::Mace") instanceof ItemStack tmp) {
                        mace = tmp;
                    }
                    if (mace != null) {
                        player.getInventory().addItem(mace.clone());
                        Text.send(player, "&aGave you the Mega Mace.");
                    } else {
                        Text.send(player, "&cMega Mace item is not configured yet (variable &fMega::Mace &cis empty).");
                    }
                }
                case "prismaticblade" -> {
                    if (player == null) {
                        Text.send(sender, "&cRun this in game.");
                        return true;
                    }
                    player.getInventory().addItem(
                            com.blissmp.features.mythical.PrismaticFeature.buildBladeItem());
                    Text.send(player, "<##A3FFDC>Gave you the &fPrismatic Blade<##A3FFDC>.");
                }
                case "restoraionitems", "restorationitems" ->
                        handleRestorationItems(sender, player, a1);
                case "mythiccancel" -> handleMythicCancel(player);
                case "chain" -> handleChain(sender, a1);
                case "chaincancel" -> {
                    chainCancel();
                    Text.send(sender, "&aAll active Auratus chains have been cancelled and reset.");
                }
                case "goldendream" -> GoldenDreamWorld.command(sender, args);
                case "awakening" -> {
                    if (player == null) {
                        Text.send(sender, "&cRun this in game.");
                    } else {
                        String rest = args.length <= 1 ? "tp" : String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length));
                        Bukkit.dispatchCommand(player, "blissmp:awakening " + rest);
                    }
                }
                case "prog" -> handleProg(sender, args);
                case "reload" -> ProgressionConfig.reloadAll(sender);
                case "progportal" -> handleProgPortal(player, a1);
                case "set-wither" -> handleSetWither(player);
                case "wither" -> handleWither();
                case "pedestal" -> handlePedestal(sender, player, a1);
                case "recipe" -> handleRecipe(sender, a1, a2);
                case "set-tier" -> handleSetTier(sender, player, a1, a2);
                case "addenergy" -> handleAddEnergy(sender, a1, a2);
                case "set-energy" -> handleSetEnergy(sender, a1, a2);
                case "watts" -> handleWatts(sender, player, a1, a2, a3);
                case "flower" -> handleFlower(player, a1, a2);
                case "testprophet" -> runProphetSpeech();
                case "assessment" -> {
                    if (player != null) {
                        controlRoom.handleAssessment(player,
                                a1 != null ? a1.toLowerCase(Locale.ROOT) : "",
                                a2 != null ? a2 : "",
                                a3 != null ? a3 : "",
                                args.length > 4 ? args[4] : "",
                                args.length > 5 ? args[5] : "",
                                args.length > 6 ? args[6] : "",
                                args.length > 7 ? args[7] : "");
                    }
                }
                default -> Text.send(sender, "&cUnknown subcommand &7" + sub + "&c. Run &e/blissdev help&c.");
            }
            return true;
        }

        @Override
        public List<String> tabComplete(CommandSender sender, String label, String[] args) {
            if (args.length == 1) {
                return HonoredControlRoom.filter(args[0], SUBCOMMANDS);
            }
            String a1 = args[0].toLowerCase(Locale.ROOT);
            if ("assessment".equals(a1)) {
                return HonoredControlRoom.tabCompleteAssessment(args, 1);
            }
            if (args.length == 2) {
                return switch (a1) {
                    case "bvtrade", "bvlink", "bvhotbar", "bvstatus", "bvreset",
                         "flower", "worth", "set-energy", "addenergy" ->
                            HonoredControlRoom.onlineNames(args[1]);
                    case "bindingvow", "bindingvows" ->
                            HonoredControlRoom.filter(args[1], List.of("custom", "give", "remove", "merged", "link"));
                    case "dragongames" -> HonoredControlRoom.filter(args[1], List.of("Start", "End", "Revive"));
                    case "lostsouls" -> HonoredControlRoom.filter(args[1], List.of("start", "set", "info"));
                    case "lost-souls" -> HonoredControlRoom.filter(args[1], List.of("beginning", "start", "set"));
                    case "villagersoul" -> HonoredControlRoom.filter(args[1],
                            List.of("DukeDennis", "DarrenWatkins", "KaiCenat"));
                    case "prog" -> HonoredControlRoom.filter(args[1],
                            List.of("1", "2", "3", "4", "5", "reset", "status", "border", "reload"));
                    case "bmenu", "menu" -> HonoredControlRoom.filter(args[1], List.of(
                            "home", "gems", "mythics", "events", "server", "players",
                            "quick", "config", "cooldowns", "merged", "guide"));
                    case "awakening" -> HonoredControlRoom.filter(args[1], List.of("create", "build", "tp", "leave", "set", "status", "sky", "shrines"));
                    case "goldendream" -> HonoredControlRoom.filter(args[1], List.of("world"));
                    case "chain" -> HonoredControlRoom.filter(args[1], List.of("prog4", "prog5"));
                    case "progportal" -> HonoredControlRoom.filter(args[1], List.of(
                            "enable", "disable", "wand", "scan", "corner1", "corner2",
                            "slot", "undo", "clear", "unlight", "light", "info"));
                    case "restoraionitems", "restorationitems" -> HonoredControlRoom.filter(args[1], List.of(
                            "RestorationTomb3", "RestorationTomb2", "RestorationTomb1",
                            "RestorationTomb0", "RepairKit", "GemFragment", "RestorationCore",
                            "Energy", "Trader", "Upgrader"));
                    case "pedestal" -> HonoredControlRoom.filter(args[1],
                            List.of("set", "activate", "deactivate", "status"));
                    case "watts" -> HonoredControlRoom.filter(args[1],
                            List.of("reset", "percent", "add", "remove", "set"));
                    case "recipe" -> HonoredControlRoom.filter(args[1],
                            List.of("upgrader", "trader", "repair", "restoration", "all", "status"));
                    case "set-tier" -> {
                        List<String> opts = new ArrayList<>(List.of("1", "2"));
                        opts.addAll(HonoredControlRoom.onlineNames(""));
                        yield HonoredControlRoom.filter(args[1], opts);
                    }
                    default -> List.of();
                };
            }
            if ("prog".equals(a1) && args.length >= 3 && "border".equalsIgnoreCase(args[1])) {
                return ProgressionConfig.tabCompleteBorder(args, 2);
            }
            if (args.length == 3) {
                return switch (a1) {
                    case "bvtrade", "bvlink", "bvhotbar" ->
                            HonoredControlRoom.filter(args[2], List.of("1", "2", "3", "5", "10"));
                    case "bindingvow", "bindingvows" -> ("remove".equalsIgnoreCase(args[1])
                            || "merged".equalsIgnoreCase(args[1]) || "link".equalsIgnoreCase(args[1]))
                            ? HonoredControlRoom.onlineNames(args[2])
                            : HonoredControlRoom.filter(args[2], List.of("pinity", "track", "trade"));
                    case "goldendream" -> "world".equalsIgnoreCase(args[1])
                            ? HonoredControlRoom.filter(args[2], List.of("create", "status", "tp", "leave")) : List.of();
                    case "awakening" -> "build".equalsIgnoreCase(args[1])
                            ? HonoredControlRoom.filter(args[2], List.of("awakening.schem")) : List.of();
                    case "flower" -> HonoredControlRoom.filter(args[2], List.of("2", "3", "4"));
                    case "recipe" -> HonoredControlRoom.filter(args[2], List.of("ON", "OFF"));
                    case "set-tier" -> HonoredControlRoom.onlineNames(args[2]);
                    case "set-energy" -> HonoredControlRoom.filter(args[2],
                            List.of("0", "1", "2", "3", "4", "5", "6", "7", "8", "9", "10"));
                    default -> List.of();
                };
            }
            if ("goldendream".equals(a1) && args.length == 4 && "world".equalsIgnoreCase(args[1])
                    && ("tp".equalsIgnoreCase(args[2]) || "leave".equalsIgnoreCase(args[2]))) {
                return HonoredControlRoom.onlineNames(args[3]);
            }
            if (("bindingvow".equals(a1) || "bindingvows".equals(a1)) && args.length == 4
                    && ("custom".equalsIgnoreCase(args[1]) || "give".equalsIgnoreCase(args[1])
                    || "merged".equalsIgnoreCase(args[1]) || "link".equalsIgnoreCase(args[1]))) {
                return HonoredControlRoom.onlineNames(args[3]);
            }
            return List.of();
        }
    }

    // ==================================================================
    // Subcommand handlers
    // ==================================================================

    private static void sendHelp(CommandSender sender) {
        Text.send(sender, "");
        Text.send(sender, "&6&lBlissDev &8- &7admin tools");
        Text.send(sender, "&8Press tab after /blissdev to see every subcommand.");
        Text.send(sender, "");
        Text.send(sender, "&e/blissdev assessment &7honoredone, compass, controlroom");
        Text.send(sender, "&e/blissdev prog &7phase 1-5, reset, status, border, or reload");
        Text.send(sender, "&e/blissdev reload &7reload config.yml & messages.yml");
        Text.send(sender, "&e/blissdev pedestal &7set, activate, deactivate");
        Text.send(sender, "&e/blissdev recipe &7upgrader, trader, repair, restoration");
        Text.send(sender, "&e/blissdev set-energy, addenergy, set-tier, watts");
        Text.send(sender, "&e/blissdev flower &7[player] [radius] &8- end rod flower effect");
        Text.send(sender, "&e/blissdev config &7the Bliss Config menu - gems, events, rules");
        Text.send(sender, "&e/blissdev bmenu &7[tab] &8- &7the chest menu: gems, mythics, players");
        Text.send(sender, "&e/blissdev guide &7the admin guide, every command explained");
        Text.send(sender, "&e/blissdev blade &7Prismatic Blade settings");
        Text.send(sender, "&e/blissdev bindingvows &7Binding Vow (fireball) settings, give and take");
        Text.send(sender, "&e/blissdev vows &7Trading / Link / Hotbar vow settings menu");
        Text.send(sender, "&e/blissdev bvtrade &7[player] [amount] &8- &7give a Trading Vow &8(/tradingvow)");
        Text.send(sender, "&e/blissdev bvlink &7[player] [amount] &8- &7give a Link Vow &8(/linkvow)");
        Text.send(sender, "&e/blissdev bvhotbar &7[player] [amount] &8- &7give a Hotbar Vow &8(/hotbarvow)");
        Text.send(sender, "&e/blissdev bvstatus &7[player] &8/ &ebvreset &7<player> &8- &7check or clear vows");
        Text.send(sender, "&e/blissdev chain &7prog4 (chain links) or prog5 (particle trail good)");
        Text.send(sender, "&e/cd &7reset cooldowns");
        Text.send(sender, "");
    }

    private static void handleDragonGames(CommandSender sender, String a1, String a2) {
        if ("Start".equalsIgnoreCase(a1)) {
            Vars.set("DragonGames", true);
            for (Player p : Bukkit.getOnlinePlayers()) {
                String u = p.getUniqueId().toString();
                Vars.set("dragongames::" + u, true);
                Vars.set("points::" + u, 0);
                Vars.set("hearts::" + u, 0);
                DragonGamesFeature.dragonGamesBorder(p, 1000);
                DragonGamesFeature.dragonGamesUpdateTab(p);
            }
        } else if ("End".equalsIgnoreCase(a1)) {
            DragonGamesFeature.dragonGamesEnd();
        } else if ("Revive".equalsIgnoreCase(a1)) {
            if (a2 == null) {
                Text.send(sender, "&fUsage: /blissdev dragongames Revive <player>");
                return;
            }
            Player p = Bukkit.getPlayer(a2);
            if (p != null && !Vars.isSet("dragongames::" + p.getUniqueId())) {
                Vars.set("dragongames::" + p.getUniqueId(), true);
                var attr = p.getAttribute(Attribute.MAX_HEALTH);
                if (attr != null) {
                    attr.setBaseValue(20.0); // Skript max health 10 hearts = 20 HP
                }
                DragonGamesFeature.dragonGamesBorder(p, 1000);
            }
        } else {
            Text.send(sender, "&fUsage: /blissdev dragongames <Start|End|Revive>");
        }
    }

    private static void handleWorth(CommandSender sender, String a1, String a2) {
        if (!Boolean.TRUE.equals(Vars.get("DragonGames"))) {
            Text.send(sender, "&cDragon Games is not currently running.");
            return;
        }
        if (a1 == null) {
            Text.send(sender, "&cUsage: &7/blissdev worth <player> [amount]");
            return;
        }
        Player p = Bliss.resolveOnlinePlayer(a1);
        if (p == null) {
            Text.send(sender, "&cPlayer &f" + a1 + " &cis not online.");
            return;
        }
        if (a2 != null) {
            Integer val = parseInt(a2);
            if (val != null) {
                Vars.set("worth::" + p.getUniqueId(), val);
            } else {
                Text.send(sender, "&cAmount must be a whole number.");
                return;
            }
        }
        Object w = Vars.get("worth::" + p.getUniqueId());
        Text.send(sender, "&a" + p.getName() + "'s Current Worth is &2" + (w != null ? w : 0) + "$");
    }

    private static void handleBloodMoonStart(CommandSender sender) {
        if (!Boolean.TRUE.equals(Vars.get("DragonGames"))) {
            Text.send(sender, "&cDragon Games isn't running.");
        } else if (Boolean.TRUE.equals(Vars.get("BloodMoon"))) {
            Text.send(sender, "&cA Blood Moon is already active.");
        } else {
            Vars.set("BloodMoon", true);
            Vars.set("BloodMoonMobCount", 0);
            for (World w : Bukkit.getWorlds()) {
                w.setTime(18000L); // 0:00
            }
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (Boolean.TRUE.equals(Vars.get("dragongames::" + p.getUniqueId()))) {
                    DragonGamesFeature.startBloodMoonBar(p);
                }
            }
        }
    }

    private static void handleBloodMoonEnd(CommandSender sender) {
        if (!Boolean.TRUE.equals(Vars.get("DragonGames"))) {
            Text.send(sender, "&cDragon Games isn't running.");
        } else if (!Boolean.TRUE.equals(Vars.get("BloodMoon"))) {
            Text.send(sender, "&cThere is no active Blood Moon.");
        } else {
            Vars.set("BloodMoon", false);
            Vars.delete("BloodMoonMobCount");
            for (World w : Bukkit.getWorlds()) {
                w.setTime(1000L); // 7:00
            }
            HonoredControlRoom.broadcast("&e&lThe Blood Moon has ended.");
        }
    }

    private void startGlowingTimer(CommandSender sender) {
        if (Boolean.TRUE.equals(Vars.get("timer.running1"))) {
            Text.send(sender, "&cA timer is already running.");
            return;
        }
        Vars.set("timer.running1", true);
        long[] remTicks = {5L * 3600L * 20L};
        BukkitTask[] holder = new BukkitTask[1];
        holder[0] = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (!Boolean.TRUE.equals(Vars.get("timer.running1"))) {
                holder[0].cancel();
                return;
            }
            if (remTicks[0] <= 0) {
                for (Player pl : Bukkit.getOnlinePlayers()) {
                    pl.setGlowing(false);
                }
                Vars.delete("timer.running1");
                Vars.delete("timer.remaining1");
                holder[0].cancel();
                return;
            }
            String clock = bdClockSeconds((long) Math.ceil(remTicks[0] / 20.0));
            for (Player pl : Bukkit.getOnlinePlayers()) {
                pl.sendActionBar(Text.mm("&6Glowing: &e&l" + clock));
                if (!busyHand(pl)) {
                    pl.setGlowing(true);
                }
            }
            remTicks[0]--;
        }, 0L, 1L);
    }

    private static void stopGlowingTimer(CommandSender sender) {
        if (!Boolean.TRUE.equals(Vars.get("timer.running1"))) {
            Text.send(sender, "&cNo timer is running.");
            return;
        }
        Vars.set("timer.running1", false);
        for (Player pl : Bukkit.getOnlinePlayers()) {
            pl.sendActionBar(net.kyori.adventure.text.Component.empty());
            pl.setGlowing(false);
        }
        Text.send(sender, "&aTimer ended.");
    }

    private void startDoubleEnergyTimer(CommandSender sender, Player initiator) {
        if (Boolean.TRUE.equals(Vars.get("timer.running"))) {
            Text.send(sender, "&cA timer is already running.");
            return;
        }
        Vars.set("timer.running", true);
        long[] remTicks = {2L * 3600L * 20L};
        BukkitTask[] holder = new BukkitTask[1];
        holder[0] = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (!Boolean.TRUE.equals(Vars.get("timer.running"))) {
                holder[0].cancel();
                return;
            }
            if (remTicks[0] <= 0) {
                Vars.set("timer.running", false);
                holder[0].cancel();
                return;
            }
            if (remTicks[0] >= 3600L * 20L && (initiator == null || !busyHand(initiator))) {
                String clock = bdClockSeconds((long) Math.ceil(remTicks[0] / 20.0));
                for (Player pl : Bukkit.getOnlinePlayers()) {
                    pl.sendActionBar(Text.mm("&x&4&5&F&5&C&CDouble Energy: &e&l" + clock));
                }
            }
            remTicks[0]--;
        }, 0L, 1L);
    }

    private static void stopDoubleEnergyTimer(CommandSender sender) {
        if (!Boolean.TRUE.equals(Vars.get("timer.running"))) {
            Text.send(sender, "&cNo timer is running.");
            return;
        }
        Vars.set("timer.running", false);
        for (Player pl : Bukkit.getOnlinePlayers()) {
            pl.sendActionBar(net.kyori.adventure.text.Component.empty());
        }
        Text.send(sender, "&aTimer ended.");
    }

    private static boolean busyHand(Player p) {
        return Bliss.isGem(p.getInventory().getItemInMainHand())
                || Bliss.isGem(p.getInventory().getItemInOffHand())
                || Bliss.isMythical(p.getInventory().getItemInMainHand())
                || Bliss.isMythical(p.getInventory().getItemInOffHand());
    }

    private static void handleLostSouls(CommandSender sender, Player player,
                                        String sub, String a1) {
        if ("start".equalsIgnoreCase(a1)) {
            LostSoulsFeature.startLostSoulsSession();
        } else if ("set".equalsIgnoreCase(a1) && player != null) {
            Location l = player.getLocation().clone();
            l.setX(Math.floor(l.getX()) + 0.5);
            l.setZ(Math.floor(l.getZ()) + 0.5);
            Vars.setTemp("-lostsouls::beacon", l);
            Vars.setTemp("-lostsouls::markerActive", true);
            Vars.setTemp("-lostsouls::markerCenter", l);
            Text.send(player, "&aCompass location set to your position.");
        } else if ("beginning".equalsIgnoreCase(a1) && "lost-souls".equals(sub) && player != null) {
            LostSoulsFeature.startLostSoulsBeginning(player);
        } else if ("info".equalsIgnoreCase(a1)) {
            Text.send(sender, "&6Lost Souls&7 - Progression 4 event. Set the compass's location with /blissdev lostsouls set and summon the three souls with /blissdev villagersoul DukeDennis|DarrenWatkins|KaiCenat, then run /blissdev lostsouls start. Once the story ends, the particle compass beacon appears tracking each summoned soul's live location.");
        } else {
            Text.send(sender, "&6/blissdev lostsouls &7<start|set|info|beginning>");
        }
    }

    private static void handleVillagerSoul(Player player, String a1) {
        if (player == null) {
            return;
        }
        if (a1 == null) {
            giveVarItem(player, "Villager.Soul.1");
            giveVarItem(player, "Villager.Soul.2");
            giveVarItem(player, "Villager.Soul.3");
            Text.send(player, "&aGave all 3 Villager Soul items.");
        } else {
            String low = a1.toLowerCase(Locale.ROOT);
            boolean gave = false;
            if (low.contains("dukedennis") || low.contains("duke") || low.equals("1")) {
                giveVarItem(player, "Villager.Soul.1");
                gave = true;
            }
            if (low.contains("darrenwatkins") || low.contains("darren") || low.equals("2")) {
                giveVarItem(player, "Villager.Soul.2");
                gave = true;
            }
            if (low.contains("kaicenat") || low.contains("kai") || low.equals("3")) {
                giveVarItem(player, "Villager.Soul.3");
                gave = true;
            }
            if (gave) {
                Text.send(player, "&aGave Villager Soul (&f" + a1 + "&a).");
            } else {
                Text.send(player, "&cUnknown soul &f" + a1
                        + "&c. Use: DukeDennis, DarrenWatkins, or KaiCenat");
            }
        }
    }

    private static void giveVarItem(Player p, String key) {
        ItemStack it = Vars.getItem(key);
        if (it != null) {
            p.getInventory().addItem(it.clone());
        }
    }

    private static void killTraders(String prefix) {
        for (World w : Bukkit.getWorlds()) {
            for (Villager v : w.getEntitiesByClass(Villager.class)) {
                String key = prefix + "::" + v.getUniqueId();
                if (Vars.isSet(key)) {
                    Vars.delete(key);
                    v.remove();
                }
            }
        }
    }

    private static void handleBvGive(CommandSender sender, Player player,
                                     String sub, String a1, String a2) {
        String kind = "bvlink".equals(sub) ? "link"
                : ("bvhotbar".equals(sub) ? "hotbar" : "trade");
        Player t = a1 != null ? Bukkit.getPlayer(a1) : player;
        if (t == null) {
            Text.send(sender, "&cUsage: &7/blissdev " + sub + " <player> [amount]");
            return;
        }
        int amt = 1;
        Integer parsed = parseInt(a2);
        if (parsed != null && parsed >= 1) {
            amt = parsed;
        }
        String name = switch (kind) {
            case "link" -> "&5&lLink Vow";
            case "hotbar" -> "&b&lHotbar Vow";
            default -> "&e&lTrading Vow";
        };
        ItemStack token = new ItemStack(Material.PAPER, amt);
        ItemMeta meta = token.getItemMeta();
        meta.displayName(Text.mm(name));
        token.setItemMeta(meta);
        t.getInventory().addItem(token);
        Text.send(sender, "&a✚ Gave &f" + amt + "x " + name + " &ato &f" + t.getName() + "&a.");
        if (Boolean.FALSE.equals(Vars.getTemp("-Vows::" + kind + "::enabled"))) {
            Text.send(sender, "&e⚠ That vow is turned off right now &7(/blissdev vows)");
        }
    }

    private static void handleBvStatus(CommandSender sender, Player player, String a1) {
        Player t = a1 != null ? Bukkit.getPlayer(a1) : player;
        if (t == null) {
            Text.send(sender, "&cUsage: &7/blissdev bvstatus <player>");
            return;
        }
        String u = t.getUniqueId().toString();
        String link = Vars.isSet("VowLink::" + u) ? "&5Linked" : "&7None";
        String hb = Vars.isSet("VowHotbar::" + u) ? "&bActive" : "&7None";
        Text.send(sender, "&6Vows of &f" + t.getName() + "&6: &7Link: " + link + " &8| &7Hotbar: " + hb);
    }

    private static void handleBvReset(CommandSender sender, String a1) {
        Player t = a1 != null ? Bukkit.getPlayer(a1) : null;
        if (t == null) {
            Text.send(sender, "&cUsage: &7/blissdev bvreset <player>");
            return;
        }
        String u = t.getUniqueId().toString();
        Vars.delete("VowLink::" + u);
        Vars.delete("VowHotbar::" + u);
        Text.send(sender, "&eCleared the active link / hotbar vow of &f" + t.getName() + "&e.");
    }

    private static void handleRestorationItems(CommandSender sender, Player player, String a1) {
        if (player == null) {
            Text.send(sender, "&cRun this in game or use &f/restorationitems <item> <player>");
            return;
        }
        String key = com.blissmp.features.events.RevivalFeature.resolveRitualItemKey(a1);
        if (key == null) {
            Text.send(sender, "&cUsage: &7/blissdev restorationitems <RestorationTomb0-3|RepairKit|GemFragment|RestorationCore|Energy|Trader|Upgrader>");
            return;
        }
        ItemStack it;
        if ("energy".equals(key)) {
            it = HonoredControlRoom.tempItem("energyitem::" + player.getUniqueId() + "::60");
            if (it == null) {
                it = HonoredControlRoom.tempItem("energyitem::none::60");
            }
            if (it == null) {
                it = com.blissmp.features.EnergyBottleFeature.createEnergyBottle(player.getName(), 60);
            }
        } else {
            it = HonoredControlRoom.tempItem(key);
        }
        if (it == null) {
            Text.send(sender, "&cItem template &f" + key + " &cis not loaded.");
            return;
        }
        ItemStack one = it.clone();
        one.setAmount(1);
        player.getInventory().addItem(one);
        Text.send(sender, "<##96FFD9>Gave &e" + a1 + " <##96FFD9>to &f" + player.getName() + "<##96FFD9>.");
    }

    private static void handleMythicCancel(Player player) {
        if (player == null) {
            return;
        }
        boolean found = false;
        ItemStack[] contents = player.getInventory().getContents();
        for (int i = 0; i < contents.length; i++) {
            ItemStack it = contents[i];
            if (it == null || it.getType().isAir()) {
                continue;
            }
            if (Bliss.isMythical(it) || Bliss.isAuratusGem(it)) {
                ItemStack drop = it.clone();
                player.getInventory().setItem(i, null);
                player.getWorld().dropItemNaturally(player.getLocation(), drop);
                found = true;
                break;
            }
        }
        Vars.delete("MythicOwned::" + player.getUniqueId());
        if (found) {
            Text.send(player, "&aMythic Gem released. You are no longer its owner.");
        } else {
            Text.send(player, "&cYou don't have a Mythic Gem in your inventory.");
        }
    }

    private static void handleChain(CommandSender sender, String a1) {
        String style = a1 != null ? a1.toLowerCase(Locale.ROOT) : "";
        if ("prog5".equals(style)) {
            Vars.set("bcfg::auratus::chain-style", "prog5");
            chainCancel();
            Text.send(sender, "&x&F&F&F&F&C&2✿ &fAuratus chain set to &x&F&F&F&F&C&2&lParticle Trail &7(prog 5) &8- trail particles #FFFFC2");
        } else if ("prog4".equals(style)) {
            Vars.set("bcfg::auratus::chain-style", "prog4");
            chainCancel();
            Text.send(sender, "&6⛓ &fAuratus chain set to &6&lChain Links &7(prog 4)");
        } else {
            Object now = Vars.get("bcfg::auratus::chain-style");
            Text.send(sender, "&7Auratus chain style: &f" + (now != null ? now : "prog4"));
            Text.send(sender, "&cUsage: &7/blissdev chain <prog4|prog5>");
        }
    }

    public static void chainCancel() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            auratusResetHook.accept(p);
        }
        for (World w : Bukkit.getWorlds()) {
            for (Entity e : w.getEntities()) {
                if (e.getScoreboardTags().contains("blissauratus")
                        || e.getScoreboardTags().contains("pedge")) {
                    e.remove();
                }
            }
        }
    }

    private static void handleProg(CommandSender sender, String[] args) {
        String a1 = args.length > 1 ? args[1] : null;
        if (a1 == null) {
            ProgressionConfig.sendStatus(sender);
            return;
        }
        String lower = a1.toLowerCase(Locale.ROOT);
        switch (lower) {
            case "reset" -> {
                ProgressionConfig.resetProgression();
                Text.send(sender, "<##FFD773>🔮 &eProgression has been reset.");
            }
            case "status", "info" -> ProgressionConfig.sendStatus(sender);
            case "reload" -> ProgressionConfig.reloadAll(sender);
            case "border" -> ProgressionConfig.handleBorderCommand(sender, args, 2);
            default -> {
                int n = ProgressionConfig.parsePhaseNumber(lower);
                if (n < 0) {
                    Text.send(sender, "&cUsage: &7/blissdev prog <1|2|3|4|5|reset|status|border|reload>");
                    return;
                }
                ProgressionConfig.activatePhase(n, false);
            }
        }
    }

    private static void handleProgPortal(Player player, String a1) {
        if (player == null) {
            return;
        }
        switch (a1 != null ? a1.toLowerCase(Locale.ROOT) : "") {
            case "enable" -> {
                Vars.setTemp("-progportal::active", true);
                Text.send(player, "&aProg portal event &lENABLED&a - sockets now accept Enchanted Obsidian.");
            }
            case "disable" -> {
                Vars.deleteTemp("-progportal::active");
                Text.send(player, "&cProg portal event &lDISABLED&c.");
            }
            case "wand" -> {
                ItemStack wand = new ItemStack(Material.BLAZE_ROD);
                ItemMeta m = wand.getItemMeta();
                m.displayName(Text.mm("&5Portal Wand"));
                m.lore(List.of(
                        Text.mm("&7Left-click: frame corner 1"),
                        Text.mm("&7Right-click: frame corner 2"),
                        Text.mm("&7Then run &d/progportal scan")));
                wand.setItemMeta(m);
                player.getInventory().addItem(wand);
                Text.send(player, "&aPortal Wand given. Select the frame's two opposite outer corners, then run &d/progportal scan");
            }
            case "scan" -> portalScan(player);
            case "corner1" -> {
                Block tb = player.getTargetBlockExact(8);
                if (tb != null) {
                    Vars.setTemp("-progportal::c1", tb.getLocation());
                    Vars.deleteTemp("-progportal::autoBounds");
                    Text.send(player, "&aPortal corner 1 set to &e" + tb.getLocation());
                }
            }
            case "corner2" -> {
                Block tb = player.getTargetBlockExact(8);
                if (tb != null) {
                    Vars.setTemp("-progportal::c2", tb.getLocation());
                    Vars.deleteTemp("-progportal::autoBounds");
                    Text.send(player, "&aPortal corner 2 set to &e" + tb.getLocation());
                }
            }
            case "slot" -> {
                Block tb = player.getTargetBlockExact(8);
                if (tb == null) {
                    return;
                }
                Location l = tb.getLocation();
                String k = ProgPortalFeature.ppKey(l);
                if (Vars.isTempSet("-progportal::slot::" + k)) {
                    Text.send(player, "&cThat block is already a slot.");
                    return;
                }
                Vars.setTemp("-progportal::slot::" + k, l);
                List<Object> order = new ArrayList<>(nonNullList(Vars.getTempList("-progportal::order::*")));
                order.add(k);
                Vars.setTemp("-progportal::order::*", order);
                Text.send(player, "&aSlot &e" + order.size() + "&a added at &e" + l);
            }
            case "undo" -> {
                List<Object> order = new ArrayList<>(nonNullList(Vars.getTempList("-progportal::order::*")));
                if (order.isEmpty()) {
                    Text.send(player, "&cNo slots to remove.");
                    return;
                }
                String k = String.valueOf(order.remove(order.size() - 1));
                Vars.deleteTemp("-progportal::slot::" + k);
                Vars.deleteTemp("-progportal::filled::" + k);
                Vars.setTemp("-progportal::order::*", order);
                Text.send(player, "&aRemoved slot &e" + k + "&a. &7(" + order.size() + " left)");
            }
            case "clear" -> {
                Vars.deleteTemp("-progportal::c1");
                Vars.deleteTemp("-progportal::c2");
                Vars.deleteTemp("-progportal::autoBounds");
                Vars.deleteTemp("-progportal::lit");
                Vars.deleteTemp("-progportal::slot::*");
                Vars.deleteTemp("-progportal::filled::*");
                Vars.deleteTemp("-progportal::order::*");
                for (World w : Bukkit.getWorlds()) {
                    for (Shulker sh : w.getEntitiesByClass(Shulker.class)) {
                        if (sh.getScoreboardTags().contains("ppglow")) {
                            sh.remove();
                        }
                    }
                }
                Text.send(player, "&aPortal setup wiped.");
            }
            case "unlight" -> {
                ProgPortalFeature.ppUnlight();
                Text.send(player, "&aPortal blocks removed and slots re-armed.");
            }
            case "light" -> ProgPortalFeature.ppLight();
            case "info" -> {
                int slots = Vars.tempChildKeys("-progportal::slot::").size();
                int filled = Vars.tempChildKeys("-progportal::filled::").size();
                Text.send(player, "&7Corner 1: &e" + Vars.getTemp("-progportal::c1"));
                Text.send(player, "&7Corner 2: &e" + Vars.getTemp("-progportal::c2"));
                Text.send(player, "&7Slots: &e" + slots + " &7(filled: &e" + filled + "&7)");
                Text.send(player, "&7Event: " + (Vars.isTempSet("-progportal::active") ? "&aenabled" : "&cdisabled"));
                Text.send(player, "&7Lit: &e" + Vars.isTempSet("-progportal::lit"));
            }
            default -> Text.send(player, "&7/blissdev progportal enable|disable|wand|scan|corner1|corner2|slot|undo|clear|unlight|light|info");
        }
    }

    private static void portalScan(Player p) {
        Object w1Obj = Vars.getTemp("-progportal::w1");
        Object w2Obj = Vars.getTemp("-progportal::w2");
        if (!(w1Obj instanceof Location) || !(w2Obj instanceof Location)) {
            w1Obj = Vars.getTemp("-progportal::c1");
            w2Obj = Vars.getTemp("-progportal::c2");
        }
        if (!(w1Obj instanceof Location w1) || !(w2Obj instanceof Location w2) || w1.getWorld() == null) {
            Text.send(p, "&cSelect both frame corners with the Portal Wand (or corner1/corner2) first.");
            return;
        }
        Vars.deleteTemp("-progportal::slot::*");
        Vars.deleteTemp("-progportal::filled::*");
        Vars.deleteTemp("-progportal::order::*");
        Vars.deleteTemp("-progportal::lit");

        int x1 = Math.min(w1.getBlockX(), w2.getBlockX());
        int x2 = Math.max(w1.getBlockX(), w2.getBlockX());
        int y1 = Math.min(w1.getBlockY(), w2.getBlockY());
        int y2 = Math.max(w1.getBlockY(), w2.getBlockY());
        int z1 = Math.min(w1.getBlockZ(), w2.getBlockZ());
        int z2 = Math.max(w1.getBlockZ(), w2.getBlockZ());
        World w = w1.getWorld();

        List<Location> found = new ArrayList<>();
        List<Object> order = new ArrayList<>();
        for (int x = x1; x <= x2; x++) {
            for (int y = y1; y <= y2; y++) {
                for (int z = z1; z <= z2; z++) {
                    Block b = w.getBlockAt(x, y, z);
                    if (b.getType() == Material.REDSTONE_BLOCK) {
                        Location l = b.getLocation();
                        String k = ProgPortalFeature.ppKey(l);
                        Vars.setTemp("-progportal::slot::" + k, l);
                        order.add(k);
                        found.add(l);
                        b.setType(Material.AIR);
                    }
                }
            }
        }
        Vars.setTemp("-progportal::order::*", order);
        if (found.isEmpty()) {
            Text.send(p, "&cNo redstone markers found in the selection. Place a redstone block on each socket spot, then scan again.");
            return;
        }
        Vars.setTemp("-progportal::c1", new Location(w, x1, y1, z1));
        Vars.setTemp("-progportal::c2", new Location(w, x2, y2, z2));
        Vars.setTemp("-progportal::autoBounds", true);
        boolean alongX = (x2 - x1) >= (z2 - z1);
        for (Location slot : found) {
            int sy = slot.getBlockY();
            int sa = alongX ? slot.getBlockX() : slot.getBlockZ();
            int lo = alongX ? x1 : z1;
            int hi = alongX ? x2 : z2;
            int dBot = sy - y1, dTop = y2 - sy, dMin = sa - lo, dMax = hi - sa;
            int m = Math.min(Math.min(dBot, dTop), Math.min(dMin, dMax));
            int kx = 0, ky = 0, kz = 0;
            if (m == dBot) {
                ky = 1;
            } else if (m == dTop) {
                ky = -1;
            } else if (alongX) {
                kx = (m == dMin) ? 1 : -1;
            } else {
                kz = (m == dMin) ? 1 : -1;
            }
            ProgPortalFeature.ppDress(slot, kx, ky, kz);
        }
        Text.send(p, "&aScan complete: &e" + found.size() + " &aslot(s) registered.");
        if (found.size() != 8) {
            Text.send(p, "&eHeads up: the reference frame uses 8 slots - you have " + found.size() + ".");
        }
        Text.send(p, "&aThe portal will light inside the frame opening when all slots are filled.");
    }

    private void handleSetWither(Player player) {
        if (player == null) {
            return;
        }
        Location soul1 = player.getLocation().clone();
        Location jigsaw = soul1.clone().add(0, 1, 0);
        Location soul2 = jigsaw.clone().add(0, 0, -1);
        Location skull = jigsaw.clone().add(0, 1, 0);
        Location soul3 = jigsaw.clone().add(0, 0, 1);
        Vars.set("Jigsaw", jigsaw);
        Vars.set("Skull", skull);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            soul1.getBlock().setType(Material.SOUL_SAND);
            soul2.getBlock().setType(Material.SOUL_SAND);
            soul3.getBlock().setType(Material.SOUL_SAND);
        }, 5L);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            soul2.clone().add(0, 1, 0).getBlock().setType(Material.WITHER_SKELETON_SKULL);
            soul3.clone().add(0, 1, 0).getBlock().setType(Material.WITHER_SKELETON_SKULL);
            jigsaw.getBlock().setBlockData(Bukkit.createBlockData("minecraft:jigsaw[orientation=up_south]"));
        }, 15L);
    }

    private void handleWither() {
        Location l = Vars.getLocation("Jigsaw");
        if (l == null || l.getWorld() == null) {
            return;
        }
        ProgFeature.witherVFX(l, 12, () -> {
            l.getBlock().setType(Material.AIR);
            Vars.delete("Jigsaw");
            l.getWorld().createExplosion(l, 1.4f);
            Wither w = l.getWorld().spawn(l, Wither.class);
            var attr = w.getAttribute(Attribute.MAX_HEALTH);
            if (attr != null) {
                attr.setBaseValue(800.0); // Skript max health 400 hearts = 800 HP
                w.setHealth(attr.getValue());
            }
            w.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, 30 * 60 * 20, 1));
            HonoredControlRoom.broadcast("&4The Wither Appeared");
            int[] step = {0};
            BukkitTask[] holder = new BukkitTask[1];
            holder[0] = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
                if (step[0]++ >= 70 || w.isDead() || !w.isValid()) {
                    holder[0].cancel();
                    return;
                }
                w.teleport(l);
            }, 0L, 2L);
        });
    }

    private void handlePedestal(CommandSender sender, Player player, String a1) {
        if ("set".equalsIgnoreCase(a1)) {
            if (player == null) {
                Text.send(sender, "&cOnly players can set the pedestal location.");
                return;
            }
            com.blissmp.features.events.RevivalFeature.setPedestal(player);
        } else if ("activate".equalsIgnoreCase(a1)) {
            com.blissmp.features.events.RevivalFeature.activatePedestal(sender, true);
        } else if ("deactivate".equalsIgnoreCase(a1)) {
            com.blissmp.features.events.RevivalFeature.deactivatePedestal(sender);
        } else if ("status".equalsIgnoreCase(a1)) {
            com.blissmp.features.events.RevivalFeature.sendPedestalStatus(sender);
        } else {
            Text.send(sender, "&cUsage: &7/blissdev pedestal <set|activate|deactivate|status>");
        }
    }

    private static void handleRecipe(CommandSender sender, String a1, String a2) {
        if (a1 == null || "status".equalsIgnoreCase(a1) || "list".equalsIgnoreCase(a1)) {
            com.blissmp.features.RecipesFeature.executeCommand(sender);
            return;
        }
        if (a2 == null) {
            com.blissmp.features.RecipesFeature.executeCommand(sender, a1);
            return;
        }
        com.blissmp.features.RecipesFeature.executeCommand(sender, a1, a2);
    }

    private static void handleSetTier(CommandSender sender, Player player, String a1, String a2) {
        if (a1 == null) {
            Text.send(sender, "&cUsage: &7/blissdev set-tier <1|2> [player] &8or &7/blissdev set-tier <player> <1|2>");
            return;
        }
        Integer tier = parseInt(a1);
        Player target;
        if (tier != null) {
            target = a2 != null ? Bliss.resolveOnlinePlayer(a2) : player;
            if (a2 != null && target == null) {
                Text.send(sender, "&cPlayer &f" + a2 + " &cis not online.");
                return;
            }
        } else {
            target = Bliss.resolveOnlinePlayer(a1);
            if (target == null) {
                Text.send(sender, "&cUsage: &7/blissdev set-tier <1|2> [player] &8or &7/blissdev set-tier <player> <1|2>");
                return;
            }
            tier = parseInt(a2);
        }
        if (target == null) {
            Text.send(sender, "&cSpecify a target player from console.");
            return;
        }
        if (tier == null || (tier != 1 && tier != 2)) {
            Text.send(sender, "&cTier must be 1 or 2.");
            return;
        }
        Bliss.setTier(target, tier);
        Text.send(sender, "&aSet &f" + target.getName() + "&a's gem tier to &b" + tier + "&a.");
    }

    private static void handleAddEnergy(CommandSender sender, String a1, String a2) {
        Player p = a1 != null ? Bliss.resolveOnlinePlayer(a1) : null;
        Double n = parseDouble(a2);
        if (p == null || n == null) {
            Text.send(sender, "&cUsage: &7/blissdev addenergy <player> <number>");
            return;
        }
        Bliss.addEnergy(p, n);
        Text.send(sender, "&aUpdated &f" + p.getName() + "&a's gem energy to &b"
                + Bliss.currentEnergy(p) + "&a.");
    }

    private static void handleSetEnergy(CommandSender sender, String a1, String a2) {
        Player p = a1 != null ? Bliss.resolveOnlinePlayer(a1) : null;
        Integer n = parseInt(a2);
        if (p == null || n == null) {
            Text.send(sender, "&cUsage: &7/blissdev set-energy <player> <0-10>");
            return;
        }
        int clamped = Math.max(0, Math.min(Bliss.MAX_ENERGY, n));
        Bliss.setEnergy(p, clamped);
        Text.send(sender, "&aSet &f" + p.getName() + "&a's gem energy to &b" + clamped + "&a.");
    }

    private static void handleWatts(CommandSender sender, Player player,
                                    String a1, String a2, String a3) {
        Player target = player;
        if ("reset".equalsIgnoreCase(a1) || "percent".equalsIgnoreCase(a1)) {
            if (a2 != null) {
                Player resolved = Bliss.resolveOnlinePlayer(a2);
                if (resolved != null) target = resolved;
            }
        } else if (a3 != null) {
            Player resolved = Bliss.resolveOnlinePlayer(a3);
            if (resolved != null) target = resolved;
        }
        if (target == null) {
            Text.send(sender, "&cUsage: &7/blissdev watts <reset|percent|add|remove|set> [amount] [player]");
            return;
        }
        String key = "fluxcharge::" + target.getUniqueId();
        double cur = Vars.get(key) instanceof Number n ? n.doubleValue() : 0.0;
        if ("reset".equalsIgnoreCase(a1)) {
            Vars.set(key, 0.0);
            cur = 0.0;
            Text.send(sender, "&cReset &f" + target.getName() + "&c's watts to 0.");
        } else if ("add".equalsIgnoreCase(a1) || "remove".equalsIgnoreCase(a1) || "set".equalsIgnoreCase(a1)) {
            Double amt = parseDouble(a2);
            if (amt == null) {
                Text.send(sender, "&cYou need to specify an amount of watts to " + a1 + "!");
                return;
            }
            if ("add".equalsIgnoreCase(a1)) {
                cur += amt;
            } else if ("remove".equalsIgnoreCase(a1)) {
                cur = Math.max(0.0, cur - amt);
            } else {
                cur = Math.max(0.0, amt);
            }
            Vars.set(key, cur);
        }
        double pct = cur / 20000.0;
        Vars.set("fluxchargepercent::" + target.getUniqueId(), pct);
        Text.send(sender, "&f🔮 &e" + target.getName() + " &fnow has " + cur
                + " watts (" + Bliss.Format(pct) + "% charge).");
    }

    private void handleFlower(Player player, String a1, String a2) {
        Player t = a1 != null ? Bukkit.getPlayer(a1) : player;
        if (t == null) {
            t = player;
        }
        if (t == null) {
            return;
        }
        Double parsed = parseDouble(a2);
        double radius = parsed != null ? parsed : 2.5;
        Location c = t.getLocation().clone().add(0, 0.15, 0);
        double pr = radius * 0.92;
        int[] step = {0};
        BukkitTask[] holder = new BukkitTask[1];
        holder[0] = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            int i = step[0]++;
            if (i >= 30 || c.getWorld() == null) {
                holder[0].cancel();
                return;
            }
            World w = c.getWorld();
            for (int k = 0; k < 2; k++) {
                double u = -90.0 + i * 6.0 + k * 3.0;
                double rho = pr * Math.cos(Math.toRadians(u));
                for (int j = 0; j < 6; j++) {
                    double th = Math.toRadians(j * 60.0 + u + 40.0 * Math.cos(Math.toRadians(u)));
                    w.spawnParticle(Particle.END_ROD,
                            c.getX() + rho * Math.cos(th), c.getY(), c.getZ() + rho * Math.sin(th),
                            2, 0.04, 0.04, 0.04, 0);
                }
            }
            for (int m = 0; m < 3; m++) {
                double rad = Math.toRadians(i * 12.0 + m * 4.0);
                w.spawnParticle(Particle.END_ROD,
                        c.getX() + radius * Math.cos(rad), c.getY(), c.getZ() + radius * Math.sin(rad),
                        1, 0.03, 0.03, 0.03, 0);
            }
        }, 0L, 1L);
    }

    private void runProphetSpeech() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.playSound(p.getLocation(), "sabor:minecraft.custom.prophetspeech", 1.0f, 1.0f);
        }
        String[] lines = (
                "It has been a long silence...|Has it not?|Once again, we stand at the edge of yet another end.|"
                + "So now...|I offer a second test.|This time, one among you has received something far greater.|"
                + "THE HONORED ONE|walks among you already...|But this title they will not hold for long.|"
                + "For what they possess is not strength,|But access.|Deep Beneath the surface|"
                + "Lies the power to shape all.|The world, the gems|Some may call it...|The Control Room|"
                + "Even the server's final fate.|But such power is not given|It is claimed.|"
                + "For the next 10 days, the title of Honored One will drift|"
                + "Passed through Ambush, Betrayal, and Despair.|You will be seen as a threat|"
                + "to others' vision of what this world should be|And they will try to manipulate you|"
                + "Kill you|And destroy you.|But know this:|"
                + "When my timer ends, the one who holds the title shall ascend|"
                + "And all others will face the consequences of their decisions.|"
                + "But, to ensure he who rises is worthy...|I've set my own measures in motion.|"
                + "They are already watching.|If you believe divinity|could be held so easily...|"
                + "Then you understand nothing at all.|The Assessment has begun.").split("\\|");

        long delay = 5L; // 0.25s initial wait
        for (int idx = 0; idx < lines.length; idx++) {
            final int n = idx + 1;
            final String text = lines[idx];
            final int dur = (int) Math.ceil((text.length() / 15.0) * 20.0);
            final boolean bold = (n == 7);
            Bukkit.getScheduler().runTaskLater(plugin,
                    () -> animateDialogueLine(text, dur, bold), delay);
            int pause = (n == 1) ? 0 : (n == 7 ? 10 : (n == 13 ? -9 : 0));
            delay += Math.max(1, dur + 12 + pause);
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) {
                p.sendActionBar(net.kyori.adventure.text.Component.empty());
            }
        }, delay + 40L);
    }

    private void animateDialogueLine(String text, int durationTicks, boolean bold) {
        int len = text.length();
        int[] tick = {0};
        BukkitTask[] holder = new BukkitTask[1];
        holder[0] = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            int t = tick[0]++;
            if (t > durationTicks) {
                holder[0].cancel();
                return;
            }
            int show = durationTicks <= 0 ? len
                    : Math.min(len, (int) Math.ceil((double) len * t / durationTicks));
            String prefix = "<##FFD360>" + (bold ? "&l" : "");
            String sub = text.substring(0, show);
            var comp = Text.mm(prefix + sub);
            for (Player p : Bukkit.getOnlinePlayers()) {
                p.sendActionBar(comp);
            }
        }, 0L, 1L);
    }

    // ==================================================================
    // Helpers
    // ==================================================================

    private static String bdClockSeconds(long s) {
        long h = s / 3600L;
        long m = (s % 3600L) / 60L;
        long sec = s % 60L;
        return h + "h " + m + "m " + sec + "s";
    }

    private static List<Object> nonNullList(List<Object> list) {
        return list != null ? list : List.of();
    }

    private static Integer parseInt(String s) {
        if (s == null) {
            return null;
        }
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static Double parseDouble(String s) {
        if (s == null) {
            return null;
        }
        try {
            return Double.parseDouble(s);
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
