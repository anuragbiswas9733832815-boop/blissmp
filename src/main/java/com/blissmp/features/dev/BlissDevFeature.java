package com.blissmp.features.dev;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.commands.CommandManager;
import com.blissmp.features.events.DragonGamesFeature;
import com.blissmp.features.events.ProgFeature;
import com.blissmp.features.events.ProgPortalFeature;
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
import org.bukkit.block.data.BlockData;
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
            "restoraionitems", "pedestal", "watts", "recipe", "set-tier",
            "addenergy", "set-energy", "mythiccancel", "chaincancel",
            "megamace", "prismaticblade", "testprophet", "flower", "config",
            "bmenu", "guide", "blade", "bindingvows", "vows", "bvtrade",
            "bvlink", "bvhotbar", "bvstatus", "bvreset");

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
            if (!sender.isOp()) {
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
                    if (player != null) {
                        ItemStack mace = Vars.getItem("Mega::Mace");
                        if (mace != null) {
                            player.getInventory().addItem(mace.clone());
                        }
                    }
                }
                case "prismaticblade" -> {
                    if (player != null) {
                        ItemStack sword = new ItemStack(Material.DIAMOND_SWORD);
                        ItemMeta m = sword.getItemMeta();
                        m.displayName(Text.mm(
                                "&x&F&F&B&C&E&0ᴘ&x&F&4&C&1&E&1ʀ&x&E&8&C&5&E&2ɪ&x&D&D&C&A&E&3ꜱ&x&D&2&C&F&E&5ᴍ&x&C&7&D&4&E&6ᴀ&x&B&B&D&8&E&7ᴛ&x&B&0&D&D&E&8ɪ&x&A&E&E&2&E&6ᴄ &x&A&A&E&C&E&3ʙ&x&A&9&F&0&E&1ʟ&x&A&7&F&5&D&Fᴀ&x&A&5&F&A&D&Eᴅ&x&A&3&F&F&D&Cᴇ"));
                        m.setCustomModelData(14);
                        sword.setItemMeta(m);
                        player.getInventory().addItem(sword);
                    }
                }
                case "restoraionitems" -> handleRestorationItems(sender, player, a1);
                case "mythiccancel" -> handleMythicCancel(player);
                case "chain" -> handleChain(sender, a1);
                case "chaincancel" -> {
                    chainCancel();
                    Text.send(sender, "&aAll active Auratus chains have been cancelled and reset.");
                }
                case "prog" -> handleProg(sender, a1);
                case "progportal" -> handleProgPortal(player, a1);
                case "set-wither" -> handleSetWither(player);
                case "wither" -> handleWither();
                case "pedestal" -> handlePedestal(sender, player, a1);
                case "recipe" -> handleRecipe(sender, a1, a2);
                case "set-tier" -> handleSetTier(player, a1, a2);
                case "addenergy" -> handleAddEnergy(sender, a1, a2);
                case "set-energy" -> handleSetEnergy(sender, a1, a2);
                case "watts" -> handleWatts(player, a1, a2);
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
                    case "dragongames" -> HonoredControlRoom.filter(args[1], List.of("Start", "End", "Revive"));
                    case "lostsouls" -> HonoredControlRoom.filter(args[1], List.of("start", "set", "info"));
                    case "lost-souls" -> HonoredControlRoom.filter(args[1], List.of("beginning", "start", "set"));
                    case "villagersoul" -> HonoredControlRoom.filter(args[1],
                            List.of("DukeDennis", "DarrenWatkins", "KaiCenat"));
                    case "prog" -> HonoredControlRoom.filter(args[1], List.of("reset", "1", "2", "3", "4"));
                    case "bmenu", "menu" -> HonoredControlRoom.filter(args[1], List.of(
                            "home", "gems", "mythics", "events", "server", "players",
                            "quick", "config", "cooldowns", "merged", "guide"));
                    case "chain" -> HonoredControlRoom.filter(args[1], List.of("prog4", "prog5"));
                    case "progportal" -> HonoredControlRoom.filter(args[1], List.of(
                            "enable", "disable", "wand", "scan", "corner1", "corner2",
                            "slot", "undo", "clear", "unlight", "light", "info"));
                    case "restoraionitems" -> HonoredControlRoom.filter(args[1], List.of(
                            "RestoraionTomb0", "RestoraionTomb1", "RestoraionTomb2",
                            "RestoraionTomb3", "Repairkit", "GemFragment"));
                    case "pedestal" -> HonoredControlRoom.filter(args[1], List.of("set", "activate", "deactivate"));
                    case "watts" -> HonoredControlRoom.filter(args[1],
                            List.of("reset", "percent", "add", "remove", "set"));
                    case "recipe" -> HonoredControlRoom.filter(args[1],
                            List.of("upgrader", "trader", "repair", "restoration"));
                    case "set-tier" -> HonoredControlRoom.filter(args[1], List.of("1", "2"));
                    default -> List.of();
                };
            }
            if (args.length == 3) {
                return switch (a1) {
                    case "bvtrade", "bvlink", "bvhotbar" ->
                            HonoredControlRoom.filter(args[2], List.of("1", "2", "3", "5", "10"));
                    case "flower" -> HonoredControlRoom.filter(args[2], List.of("2", "3", "4"));
                    case "recipe" -> HonoredControlRoom.filter(args[2], List.of("ON", "OFF"));
                    case "set-tier" -> HonoredControlRoom.onlineNames(args[2]);
                    case "set-energy" -> HonoredControlRoom.filter(args[2],
                            List.of("0", "1", "2", "3", "4", "5", "6", "7", "8", "9", "10"));
                    default -> List.of();
                };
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
        Text.send(sender, "&e/blissdev prog &7phase 1 to 4 or reset");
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
        if (!Boolean.TRUE.equals(Vars.get("DragonGames")) || a1 == null) {
            return;
        }
        Player p = Bukkit.getPlayer(a1);
        if (p == null) {
            return;
        }
        if (a2 != null) {
            Integer val = parseInt(a2);
            if (val != null) {
                Vars.set("worth::" + p.getUniqueId(), val);
            }
        }
        Object pts = Vars.get("points::" + p.getUniqueId());
        Text.send(sender, "&a" + a1 + "'s Current Worth is &2" + (pts != null ? pts : 0) + "$");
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
            giveVarItem(player, "villager.soul.1");
            giveVarItem(player, "villager.soul.2");
            giveVarItem(player, "villager.soul.3");
        } else {
            if (a1.contains("DukeDennis")) {
                giveVarItem(player, "villager.soul.1");
            }
            if (a1.contains("DarrenWatkins")) {
                giveVarItem(player, "villager.soul.2");
            }
            if (a1.contains("KaiCenat")) {
                giveVarItem(player, "villager.soul.3");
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
            return;
        }
        String key = switch (a1 != null ? a1 : "") {
            case "RestoraionTomb0" -> "Bliss.Revive.0";
            case "RestoraionTomb1" -> "Bliss.Revive.1";
            case "RestoraionTomb2" -> "Bliss.Revive.2";
            case "RestoraionTomb3" -> "Bliss.Revive.3";
            case "Repairkit" -> "Bliss.Repair.4";
            case "GemFragment" -> "Bliss.Fragment";
            default -> null;
        };
        if (key == null) {
            Text.send(sender, "&cUsage: &7/blissdev restoraionitems <RestoraionTomb0-3|Repairkit|GemFragment>");
            return;
        }
        ItemStack it = HonoredControlRoom.tempItem(key);
        if (it != null) {
            ItemStack one = it.clone();
            one.setAmount(1);
            player.getInventory().addItem(one);
        }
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

    private static void handleProg(CommandSender sender, String a1) {
        if ("reset".equalsIgnoreCase(a1)) {
            for (int i = 1; i <= 5; i++) {
                Vars.set("Prog" + i, false);
            }
            Vars.set("SmpStarted", false);
            return;
        }
        Integer n = parseInt(a1);
        if (n == null || n < 1 || n > 4) {
            Text.send(sender, "&cUsage: &7/blissdev prog <1|2|3|4|reset>");
            return;
        }
        for (int i = 1; i <= 5; i++) {
            Vars.set("Prog" + i, false);
        }
        Vars.set("Prog" + n, true);
        Vars.set("SmpStarted", true);
        if (n <= 2) {
            giveGems(n == 1);
        } else {
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "blissdev recipe upgrader ON");
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "blissdev recipe trader ON");
        }
        String[] titles = {"", "&x&C&A&F&C&A&4&lPhase 1", "&c&lPhase 2", "&5&lPhase 3", "&a&lPhase 4"};
        String[] subs = {"", "&x&F&9&F&4&D&3The Creation of Everything", "&x&F&C&8&8&8&8Into the Fire",
                "&x&E&B&2&E&D&8The Next journey", "&x&7&C&D&A&A&0Village and Pillage"};
        String[] borders = {"", "2000 200", "5000 500", "6000 500", "16000 300"};
        Title title = Title.title(Text.mm(titles[n]), Text.mm(subs[n]),
                Title.Times.times(Duration.ofMillis(500), Duration.ofSeconds(3), Duration.ofSeconds(1)));
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.playSound(p.getLocation(), "minecraft:ui.toast.challenge_complete", 1.0f, 1.0f);
            p.showTitle(title);
        }
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "worldborder set " + borders[n]);
    }

    private static void giveGems(boolean grace) {
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        for (Player p : Bukkit.getOnlinePlayers()) {
            boolean has = false;
            for (ItemStack it : p.getInventory().getContents()) {
                if (it != null && Bliss.isGem(it)) {
                    has = true;
                    break;
                }
            }
            if (!has) {
                String gem = NORMAL_GEMS.get(rng.nextInt(NORMAL_GEMS.size()));
                ItemStack g = HonoredControlRoom.tempItem("gem::" + gem + "::1::5");
                if (g != null) {
                    p.getInventory().addItem(g.clone());
                }
                if (grace) {
                    Vars.set("joined::" + p.getUniqueId(), true);
                    Vars.set("grace::" + p.getUniqueId(), 300);
                }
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
        if (!(w1Obj instanceof Location w1) || !(w2Obj instanceof Location w2) || w1.getWorld() == null) {
            Text.send(p, "&cSelect both frame corners with the Portal Wand first.");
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
            }
            w.setHealth(800.0);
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
        if ("set".equalsIgnoreCase(a1) && player != null) {
            Location ped = player.getLocation().clone().subtract(0, 1, 0);
            Vars.set("PedestalLoc", ped);
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                Location above = ped.clone().add(0, 1, 0);
                Vars.set("ParticleLoc", above);
                Vars.set("PedestalLoc1", above);
                Vars.set("Gems", ped.clone().subtract(0, 4, 0));
                Vars.set("DebrisLoc", ped.clone().subtract(0, 1, 0));
                Vars.deleteTemp("-rt");
                pedestalReset();
            }, 10L);
        } else if ("activate".equalsIgnoreCase(a1)) {
            Vars.deleteTemp("-rt");
            Vars.set("PedestalBreakTimer", 0);
            Vars.set("PedestalDura", 0);
            Vars.set("PedestalActive", true);
            Location ped = Vars.getLocation("PedestalLoc");
            Location deb = Vars.getLocation("DebrisLoc");
            if (ped != null && ped.getWorld() != null) {
                ped.getWorld().playSound(ped, "block.beacon.ambient", 40f, 1.6f);
                ped.getBlock().setType(Material.AIR);
            }
            if (deb != null && deb.getWorld() != null) {
                deb.getBlock().setType(Material.AIR);
                deb.clone().subtract(0, 1, 0).getBlock().setType(Material.BEDROCK);
            }
            pedestalBuild(true);
            pedestalReset();
            Vars.set("RevivalProgress", false);
            Vars.set("PedestalBusy", false);
            for (Player p : Bukkit.getOnlinePlayers()) {
                Vars.set("RevivalLocked." + p.getName(), false);
                Vars.setTemp("-attempts." + p.getUniqueId(), 0);
            }
            HonoredControlRoom.broadcast("&x&5&E&D&7&F&F&lPedestal has Opened");
        } else if ("deactivate".equalsIgnoreCase(a1)) {
            Vars.deleteTemp("-rt");
            Vars.set("PedestalActive", false);
            Location ped = Vars.getLocation("PedestalLoc");
            Location deb = Vars.getLocation("DebrisLoc");
            if (ped != null && ped.getWorld() != null) {
                ped.getBlock().setType(Material.BEDROCK);
            }
            if (deb != null && deb.getWorld() != null) {
                deb.getBlock().setType(Material.AIR);
            }
            pedestalBuild(false);
            pedestalReset();
            HonoredControlRoom.broadcast("&x&6&1&6&0&5&F&lPedestal has Closed");
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "weather clear");
            for (Player p : Bukkit.getOnlinePlayers()) {
                Vars.setTemp("-attempts." + p.getUniqueId(), 0);
            }
        } else {
            Text.send(sender, "&cUsage: &7/blissdev pedestal <set|activate|deactivate>");
        }
    }

    private static void pedestalReset() {
        Vars.set("Beacon", false);
        Vars.set("Debris", false);
        Vars.set("PedestalRepair", false);
        Vars.set("PedestalCount", 0);
        Vars.set("PedestalTimer", 0);
        Vars.set("PedestalRevive", false);
        Vars.setTemp("-Reviving", false);
        Vars.set("RevivalProgress", false);
    }

    private static void pedestalBuild(boolean on) {
        Location ped = Vars.getLocation("PedestalLoc");
        if (ped == null || ped.getWorld() == null) {
            return;
        }
        String[] rows = {
                "0,-1 0,1 1,0 -1,0|gilded_blackstone|blackstone",
                "1,-1 1,1 -1,-1 -1,1|gold_block|netherite_block",
                "-1,-2 1,-2 -2,1 -2,-1 2,-1 2,1|raw_gold_block|basalt[axis=x]",
                "1,2 -1,2|raw_gold_block|basalt[axis=z]",
                "2,0 -2,0|cherry_log[axis=x]|polished_basalt[axis=x]",
                "0,-2 0,2|cherry_log[axis=z]|polished_basalt[axis=z]",
                "3,0 -3,0 0,-3 0,3 3,-2 3,2 -3,-2 -3,2 2,-3 -2,-3 2,3 -2,3|cherry_planks|polished_deepslate",
                "3,-1 3,1 -3,-1 -3,1 2,-2 2,2 -2,-2 -2,2|stripped_cherry_log[axis=x]|deepslate_tiles",
                "1,-3 -1,-3 1,3 -1,3|stripped_cherry_log[axis=z]|deepslate_tiles",
                "4,0 -4,0 0,-4 0,4 4,-1 4,-2 4,1 4,2 -4,-1 -4,-2 -4,1 -4,2 1,-4 2,-4 -1,-4 -2,-4 1,4 2,4 -1,4 -2,4 3,-3 3,3 -3,-3 -3,3|quartz_bricks|polished_blackstone_bricks",
                "5,0 5,-1 5,1|smooth_quartz_stairs[facing=west]|blackstone_stairs[facing=west]",
                "-5,0 -5,-1 -5,1|smooth_quartz_stairs[facing=east]|blackstone_stairs[facing=east]",
                "0,-5 1,-5 -1,-5|smooth_quartz_stairs[facing=south]|blackstone_stairs[facing=south]",
                "0,5 1,5 -1,5|smooth_quartz_stairs[facing=north]|blackstone_stairs[facing=north]"
        };
        for (String row : rows) {
            String[] parts = row.split("\\|");
            BlockData bd = Bukkit.createBlockData("minecraft:" + (on ? parts[1] : parts[2]));
            for (String coord : parts[0].split(" ")) {
                String[] xz = coord.split(",");
                int dx = Integer.parseInt(xz[0]);
                int dz = Integer.parseInt(xz[1]);
                ped.clone().add(dx, 0, dz).getBlock().setBlockData(bd);
            }
        }
    }

    private static void handleRecipe(CommandSender sender, String a1, String a2) {
        if (a1 == null || a2 == null || (!"ON".equalsIgnoreCase(a2) && !"OFF".equalsIgnoreCase(a2))) {
            Text.send(sender, "&cUsage: &7/blissdev recipe <upgrader|trader|repair|restoration> <ON|OFF>");
            return;
        }
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(),
                "recipe " + a1.toLowerCase(Locale.ROOT) + " " + a2.toUpperCase(Locale.ROOT));
    }

    private static void handleSetTier(Player player, String a1, String a2) {
        Integer tier = parseInt(a1);
        if (tier == null) {
            return;
        }
        Player target = a2 != null ? Bukkit.getPlayer(a2) : player;
        if (target != null) {
            Bliss.setTier(target, tier);
        }
    }

    private static void handleAddEnergy(CommandSender sender, String a1, String a2) {
        Player p = a1 != null ? Bukkit.getPlayer(a1) : null;
        Double n = parseDouble(a2);
        if (p == null || n == null) {
            Text.send(sender, "&cUsage: &7/blissdev addenergy <player> <number>");
            return;
        }
        Bliss.addEnergy(p, n);
    }

    private static void handleSetEnergy(CommandSender sender, String a1, String a2) {
        Player p = a1 != null ? Bukkit.getPlayer(a1) : null;
        Integer n = parseInt(a2);
        if (p == null || n == null) {
            Text.send(sender, "&cUsage: &7/blissdev set-energy <player> <number>");
            return;
        }
        Bliss.setEnergy(p, n);
    }

    private static void handleWatts(Player player, String a1, String a2) {
        if (player == null) {
            return;
        }
        String key = "fluxcharge::" + player.getUniqueId();
        double cur = Vars.get(key) instanceof Number n ? n.doubleValue() : 0.0;
        if ("reset".equalsIgnoreCase(a1)) {
            Vars.set(key, 0.0);
            cur = 0.0;
            Text.send(player, "&cYour watts have been reset!");
        } else if ("add".equalsIgnoreCase(a1) || "remove".equalsIgnoreCase(a1) || "set".equalsIgnoreCase(a1)) {
            Double amt = parseDouble(a2);
            if (amt == null) {
                Text.send(player, "&cYou need to specify an amount of watts to " + a1 + "!");
                return;
            }
            if ("add".equalsIgnoreCase(a1)) {
                cur += amt;
            } else if ("remove".equalsIgnoreCase(a1)) {
                cur -= amt;
            } else {
                cur = amt;
            }
            Vars.set(key, cur);
        }
        double pct = cur / 20000.0;
        Vars.set("fluxchargepercent::" + player.getUniqueId(), pct);
        Text.send(player, "&f🔮 You now have " + cur + " watts, up to " + Bliss.Format(pct) + "% charge.");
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
