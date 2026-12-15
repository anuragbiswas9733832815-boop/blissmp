package com.blissmp.features;

import com.blissmp.commands.CommandManager;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.profile.PlayerProfile;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Commands converted from {@code Main system/bliss.sk}: the {@code /bliss}
 * mega-command (help, toggle, set-curse, info, spawn-disable, gem, item,
 * set-energy, set-charge, withdraw, progression, config, point, pedestal,
 * particles/performance), plus {@code /swapgem}, {@code /Set-Tier},
 * {@code /addenergy}, {@code /withdraw}, {@code /set-energy}, {@code /cooldown}
 * and {@code /trust}.
 *
 * <p>Skript's {@code player is console or player has permission "op"} gates map
 * to {@link #op(CommandSender)}. Bare {@code stop} statements are early
 * returns. Delays ({@code wait}) are re-scheduled as tasks. Known quirks kept
 * verbatim: {@code /bliss gem} re-checks its arguments, {@code /bliss withdraw}
 * loops every gem without stopping, {@code /bliss item energy} looks up the
 * energy-bottle template under the executor's <em>name</em> (the join handler
 * stores it under the UUID, so the template misses and nothing is given), and
 * {@code /swapgem} ends in dead assignments that never perform a swap.</p>
 */
public final class BlissCommands implements CommandManager.CommandHandler {

    private BlissCommands() {
    }

    /** Shared singleton used by {@link BlissCoreFeature}. */
    static final BlissCommands INSTANCE = new BlissCommands();

    // ------------------------------------------------------------------
    // routing
    // ------------------------------------------------------------------

    public static String normalizeLabel(String label) {
        if (label == null) {
            return "";
        }
        String lower = label.toLowerCase(Locale.ROOT);
        int colon = lower.indexOf(':');
        if (colon >= 0) {
            lower = lower.substring(colon + 1);
        }
        return lower;
    }

    @Override
    public boolean execute(CommandSender sender, String label, String[] args) {
        switch (normalizeLabel(label)) {
            case "bliss":
            case "blissgems":
                return bliss(sender, args);
            case "swapgem":
                return swapgem(sender, args);
            case "set-tier":
                return setTier(sender, args);
            case "addenergy":
                return addEnergy(sender, args);
            case "withdraw":
                return withdrawCommand(sender, args);
            case "set-energy":
                return setEnergyCommand(sender, args);
            case "cooldown":
            case "cd":
                return cooldownCommand(sender, args);
            case "trust":
                return trustCommand(sender, args);
            default:
                return false;
        }
    }

    @Override
    public List<String> tabComplete(CommandSender sender, String label, String[] args) {
        String lower = normalizeLabel(label);
        int pos = args.length; // 1-based position being completed
        String arg1 = args.length > 0 ? args[0] : "";
        switch (lower) {
            case "swapgem":
                return pos == 1 ? playerNames() : List.of();
            case "set-tier":
                if (pos == 1) {
                    return List.of("1", "2");
                }
                return pos == 2 ? playerNames() : List.of();
            case "addenergy":
                if (pos == 1) {
                    return playerNames();
                }
                if (pos == 2) {
                    return List.of("0", "1", "2", "3", "4", "5", "6", "7", "8", "9", "10");
                }
                return List.of();
            case "withdraw":
                return pos == 1
                        ? List.of("0", "1", "2", "3", "4", "5", "6", "7", "8", "9", "10")
                        : List.of();
            case "set-energy":
                if (pos == 1) {
                    return playerNames();
                }
                if (pos == 2) {
                    return List.of("0", "1", "2", "3", "4", "5", "6", "7", "8", "9", "10");
                }
                return List.of();
            case "cooldown":
            case "cd":
                return pos == 1 ? playerNames() : List.of();
            case "trust":
                if (pos == 1) {
                    return List.of("add", "remove", "list");
                }
                return pos == 2 ? playerNames() : List.of();
            case "bliss":
            case "blissgems":
                return blissTab(sender, arg1, pos);
            default:
                return List.of();
        }
    }

    private static List<String> playerNames() {
        List<String> names = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            names.add(p.getName());
        }
        return names;
    }

    private static boolean op(CommandSender sender) {
        // Skript: player has permission "op" or sender is console
        return !(sender instanceof Player p) || p.hasPermission("op");
    }

    private static void send(CommandSender target, String message) {
        Text.send(target, message);
    }

    private static String arg(String[] args, int i) {
        return args.length > i ? args[i] : null;
    }

    // ------------------------------------------------------------------
    // /bliss tab completion
    // ------------------------------------------------------------------

    private List<String> blissTab(CommandSender sender, String arg1, int pos) {
        List<String> out = new ArrayList<>();
        if (pos == 1) {
            if (op(sender)) {
                out.addAll(List.of("gem", "item", "particles", "revive", "set-energy",
                        "set-charge", "withdraw", "progression", "pedestal", "config",
                        "help", "spawn-disable", "info", "set-curse", "toggle", "point"));
            } else {
                out.addAll(List.of("particles", "withdraw", "help", "info"));
            }
            return out;
        }
        // Skript: `if tab arg-1 = tab arg-1` — always true → position 3 is players.
        if (pos == 3) {
            out.addAll(playerNames());
        }
        switch (arg1.toLowerCase(Locale.ROOT)) {
            case "point" -> {
                if (pos == 2 && op(sender)) {
                    out.addAll(List.of("activate", "deactivate"));
                }
            }
            case "set-energy" -> {
                if (pos == 2) {
                    out.addAll(playerNames());
                }
                if (pos == 3) {
                    out.addAll(List.of("0", "1", "2", "3", "4", "5", "6", "7", "8", "9", "10"));
                }
            }
            case "set-charge" -> {
                if (pos == 2) {
                    out.addAll(playerNames());
                }
                if (pos == 3) {
                    out.add("<number>");
                }
            }
            case "config" -> {
                if (pos == 2) {
                    out.addAll(List.of("GoldenApples", "Pearls", "Villagers"));
                }
                if (pos == 3) {
                    out.addAll(List.of("Enable", "Disable"));
                }
            }
            case "withdraw" -> {
                if (pos == 2) {
                    out.addAll(List.of("0", "1", "2", "3", "4", "5", "6", "7", "8", "9", "10"));
                }
            }
            case "gem" -> {
                if (pos == 2) {
                    out.addAll(playerNames());
                }
                if (pos == 3) {
                    out.addAll(List.of("astra", "fire", "life", "puff", "random", "speed",
                            "strength", "flux", "wealth"));
                }
                if (pos == 4) {
                    out.addAll(List.of("1", "2"));
                }
            }
            case "item" -> {
                if (pos == 2) {
                    out.addAll(List.of("energy", "repairkit", "RestoraionTomb0", "trader",
                            "upgrader", "RestoraionTomb1", "RestoraionTomb2",
                            "RestoraionTomb3", "remote", "gemfragment", "RestorationCore"));
                }
            }
            case "particles", "performance" -> {
                if (pos == 2) {
                    out.addAll(List.of("default", "less", "none"));
                }
            }
            case "progression" -> {
                if (pos == 2) {
                    out.addAll(List.of("reset", "1", "2", "3", "4"));
                }
            }
            case "pedestal" -> {
                if (pos == 2) {
                    out.addAll(List.of("set", "activate", "deactivate"));
                }
            }
            case "set-curse" -> {
                if (pos == 2) {
                    out.addAll(List.of("No-Gem", "No-Trader", "No-Upgrader", "Astra-Curse"));
                }
                if (pos == 3) {
                    out.addAll(playerNames());
                }
            }
            case "toggle", "spawn-disable" -> {
                if (pos == 2) {
                    out.addAll(List.of("on", "off"));
                }
            }
            default -> {
            }
        }
        return out;
    }

    // ------------------------------------------------------------------
    // /bliss
    // ------------------------------------------------------------------

    private boolean bliss(CommandSender sender, String[] args) {
        String a1 = arg(args, 0);
        if (a1 == null) {
            return true;
        }
        Player player = sender instanceof Player p ? p : null;
        String lower = a1.toLowerCase(Locale.ROOT);

        switch (lower) {
            case "point": {
                if (!op(sender)) {
                    return true;
                }
                String a2 = arg(args, 1);
                if ("activate".equalsIgnoreCase(a2)) {
                    if (!Vars.isSet("PedestalLoc")) {
                        return true;
                    }
                    BlissOrbSystem.activate();
                } else if ("deactivate".equalsIgnoreCase(a2)) {
                    BlissOrbSystem.deactivate();
                }
                return true;
            }
            case "particles":
            case "performance": {
                String a2 = arg(args, 1);
                if (a2 == null) {
                    send(sender, "<##FFE188>🔮&cUsage: /bliss particles (level)");
                } else if ("default".equalsIgnoreCase(a2)) {
                    if (player != null) {
                        Vars.set("particlelvl::" + player.getUniqueId(), "default");
                    }
                    send(sender, "<##FFE188>🔮 &aParticle Level changed to &eDEFAULT");
                } else if ("less".equalsIgnoreCase(a2)) {
                    if (player != null) {
                        Vars.set("particlelvl::" + player.getUniqueId(), "less");
                    }
                    send(sender, "<##FFE188>🔮 &aParticle Level changed to &eLESS");
                } else if ("none".equalsIgnoreCase(a2)) {
                    if (player != null) {
                        Vars.set("particlelvl::" + player.getUniqueId(), "none");
                    }
                    send(sender, "<##FFE188>🔮 &aParticle Level changed to &eNONE");
                } else {
                    send(sender, "<##FFE188>🔮&cUsage: /bliss particles (level)");
                }
                return true;
            }
            case "help": {
                send(sender, "<##FFD773>🔮 &f&lBliss Help Menu");
                send(sender, "<##FFD773>🔮 &f&l/bliss gem (player) (type) (tier)");
                send(sender, "<##FFD773>🔮 &f&l/bliss item (type) (player) (quantity)");
                send(sender, "<##FFD773>🔮 &f&l/bliss set-energy (player) [amount]");
                send(sender, "<##FFD773>🔮 &f&l/bliss set-charge (player) [charge]");
                send(sender, "<##FFD773>🔮 &f&l/bliss withdraw [amount]");
                send(sender, "<##FFD773>🔮 &f&l/bliss progression [reset/1/2/3/4/5]");
                send(sender, "<##FFD773>🔮 &f&l/bliss particles [default/less/none]");
                send(sender, "<##FFD773>🔮 &f&l/bliss Spawn-Disable [On/Off]");
                send(sender, "<##FFD773>🔮 &f&l/bliss toggle [On/Off]");
                send(sender, "<##FFD773>🔮 &f&l/bliss set-curse (Curse) <player>");
                return true;
            }
            case "toggle": {
                if (!op(sender)) {
                    return true;
                }
                String a2 = arg(args, 1);
                if (a2 == null) {
                    send(sender, "<##FFD773>🔮 &cUsage: /bliss toggle [on/off]");
                } else if ("on".equalsIgnoreCase(a2)) {
                    send(sender, "<##FFD773>🔮 &bPlayers can now get gems on join");
                    Vars.set("SmpStarted", true);
                } else if ("off".equalsIgnoreCase(a2)) {
                    Vars.set("SmpStarted", false);
                    send(sender, "<##FFD773>🔮 &cPlayers won't get gems on join");
                } else {
                    send(sender, "<##FFD773>🔮 &cUsage: /bliss toggle [on/off]");
                }
                return true;
            }
            case "set-curse": {
                if (!op(sender)) {
                    return true;
                }
                return setCurse(sender, player, arg(args, 1), arg(args, 2));
            }
            case "info": {
                send(sender, "<##FFD773>🔮 &f&lBliss Info Menu");
                send(sender, "<##FFD773>🔮 &f&lVersion: <##B8FFFB>1.21.11");
                send(sender, "<##FFD773>🔮 &f&lAuthor: <##B8FFFB>Syntax Studios and Smp Remakers");
                send(sender, "<##FFD773>🔮 &f&lDiscord: <##B8FFFB>discord.gg/syntaxstudios");
                send(sender, "<##FFD773>🔮 &f&lImportant Info: <##B8FFFB>Smp Remakers &7Closed "
                        + "<##B8FFFB>continued by EvokerCord");
                send(sender, "<##FFD773>🔮 &f&lInfo: <##B8FFFB>Initial Version by:Hyperdondon , "
                        + "BountyBear, Targent , Axolotl , Suprr");
                return true;
            }
            case "spawn-disable": {
                if (!op(sender)) {
                    return true;
                }
                String a2 = arg(args, 1);
                if (a2 == null) {
                    send(sender, "<##FFD773>🔮 &cUsage: /bliss Spawn-Disable [On/Off]");
                } else if ("on".equalsIgnoreCase(a2)) {
                    Vars.set("spawnDisable", true);
                    send(sender, "<##FFD773>🔮 &aSpawn Disable has been turned &eON");
                } else if ("off".equalsIgnoreCase(a2)) {
                    Vars.set("spawnDisable", false);
                    send(sender, "<##FFD773>🔮 &aSpawn Disable has been turned &eOFF");
                } else {
                    send(sender, "<##FFD773>🔮 &cUsage: /bliss Spawn-Disable [On/Off]");
                }
                return true;
            }
            case "gem": {
                if (!op(sender)) {
                    return true;
                }
                return blissGem(sender, args);
            }
            case "item": {
                if (player == null || !player.hasPermission("op")) {
                    return true;
                }
                return blissItem(sender, player, args);
            }
            case "set-energy": {
                if (player == null || !player.hasPermission("op")) {
                    return true;
                }
                String a2 = arg(args, 1);
                if (a2 == null) {
                    send(sender, "&cUsage: /bliss set-energy (player) [amount]");
                    return true;
                }
                Player target = Bukkit.getPlayerExact(a2);
                String a3 = arg(args, 2);
                if (target != null && a3 != null) {
                    try {
                        Bliss.setEnergy(target, Integer.parseInt(a3));
                    } catch (NumberFormatException ignored) {
                        // Skript: arg-3 parsed as integer unset → no call
                    }
                }
                return true;
            }
            case "set-charge": {
                if (player == null || !player.hasPermission("op")) {
                    return true;
                }
                String a2 = arg(args, 1);
                String a3 = arg(args, 2);
                if (a2 == null) {
                    send(sender, "&fCorrect Usage /bliss set-charge [player] [charge]");
                    return true;
                }
                Player target = Bukkit.getPlayerExact(a2);
                if (target == null) {
                    return true;
                }
                if (a3 == null) {
                    send(sender, "&fCorrect Usage /bliss set-charge [player] [charge]");
                    return true;
                }
                try {
                    Vars.set("fluxKinetic::" + target.getUniqueId(), Integer.parseInt(a3));
                } catch (NumberFormatException ignored) {
                    // Skript: parse failure → {_charge} unset → no set
                }
                return true;
            }
            case "withdraw": {
                if (player == null) {
                    return true;
                }
                if (BlissGemOps.blissHasRestrictedMythic(player)) {
                    send(player, "You own a mythic gem, you can't withdraw");
                    return true;
                }
                String a2 = arg(args, 1);
                if (a2 == null) {
                    send(sender, "&cYou must specify a Number");
                    return true;
                }
                double amount;
                try {
                    amount = Double.parseDouble(a2);
                } catch (NumberFormatException ex) {
                    return true;
                }
                if (!Double.isFinite(amount) || amount < 1.0 || amount > 10000.0) {
                    send(sender, "&cAmount must be a positive whole number.");
                    return true;
                }
                int wholeAmount = (int) amount;
                for (ItemStack it : player.getInventory().getContents()) {
                    if (it == null || !Bliss.isGem(it)) {
                        continue;
                    }
                    Integer energy = Bliss.getEnergy(it);
                    if (energy == null) {
                        continue;
                    }
                    int num = energy - wholeAmount;
                    if (num < 1) {
                        send(player, "&cYou Are Not &b&lOverflowing");
                    } else {
                        ItemStack template = (ItemStack) Vars.getTemp(
                                "energyitem::" + player.getUniqueId() + "::60");
                        if (template != null) {
                            Bliss.giveStacks(player, template, wholeAmount);
                        }
                        Bliss.setEnergy(player, num);
                        send(player, "<##FFD773>🔮 Bottled &f&l" + wholeAmount
                                + " <##96FFD9>ᴇɴᴇʀɢʏ");
                        return true;
                    }
                }
                return true;
            }
            case "progression": {
                if (player == null || !player.hasPermission("op")) {
                    return true;
                }
                return progression(sender, arg(args, 1));
            }
            case "config": {
                if (player == null || !player.hasPermission("op")) {
                    return true;
                }
                String a2 = arg(args, 1);
                String a3 = arg(args, 2);
                if (a2 == null) {
                    send(sender, "&rCorrect Usage &c[GoldenApples/Pearl/Villager]");
                    return true;
                }
                switch (a2.toLowerCase(Locale.ROOT)) {
                    case "goldenapples" -> {
                        if (a3 == null) {
                            send(sender, "&rCorrect Usage &cEnable/Disable");
                        } else if ("enable".equalsIgnoreCase(a3)) {
                            Vars.set("Gaps", true);
                            send(sender, "&rGolden Apples have been &aenabled &ron the server");
                        } else if ("disable".equalsIgnoreCase(a3)) {
                            Vars.set("Gaps", false);
                            send(sender, "&rGolden Apples have been &cdisabled &ron the server");
                        }
                    }
                    case "pearls" -> {
                        if (a3 == null) {
                            send(sender, "&rCorrect Usage &cEnable/Disable");
                        } else if ("enable".equalsIgnoreCase(a3)) {
                            send(sender, "&rEnder Pearls have been &aenabled &ron the server");
                            Vars.set("Pearls", true);
                        } else if ("disable".equalsIgnoreCase(a3)) {
                            send(sender, "&rEnder Pearls have been &cdisabled &ron the server");
                            Vars.set("Pearls", false);
                        }
                    }
                    case "villagers" -> {
                        if (a3 == null) {
                            send(sender, "&rCorrect Usage &cEnable/Disable");
                        } else if ("enable".equalsIgnoreCase(a3)) {
                            send(sender, "&rVillagers have been &aenabled &ron the server");
                            Vars.set("Villagers", true);
                        } else if ("disable".equalsIgnoreCase(a3)) {
                            send(sender, "&rVillagers have been &cdisabled &ron the server");
                            Vars.set("Villagers", false);
                        }
                    }
                    default -> {
                    }
                }
                return true;
            }
            case "pedestal": {
                if (player == null || !player.hasPermission("op")) {
                    return true;
                }
                return pedestal(sender, player, arg(args, 1));
            }
            default:
                return true;
        }
    }

    // ---- /bliss set-curse ------------------------------------------------

    private boolean setCurse(CommandSender sender, Player player, String curse, String targetArg) {
        if (curse == null) {
            send(sender, "<##FFD773>🔮 &cUsage: /bliss set-curse "
                    + "[No-Gem/No-Trader/No-Upgrader] <player>");
            return true;
        }
        Player target;
        boolean self = targetArg == null;
        if (self) {
            target = player;
        } else {
            target = Bukkit.getPlayerExact(targetArg);
            if (target == null) {
                return true;
            }
        }
        if (target == null) {
            return true;
        }
        UUID uuid = target.getUniqueId();
        String key = switch (curse.toLowerCase(Locale.ROOT)) {
            case "no-gem" -> "NoGem::" + uuid;
            case "no-trader" -> "NoTrader::" + uuid;
            case "no-upgrader" -> "NoUpgrader::" + uuid;
            default -> null;
        };
        if (key != null) {
            if (!Vars.isSet(key)) {
                Vars.set(key, true);
                if (key.startsWith("NoGem::")) {
                    BlissGemOps.clearGems(target);
                }
                String curseText = key.startsWith("NoGem::")
                        ? "<##FFD773>🔮 &cYou have been cursed and cannot have any gems"
                        : key.startsWith("NoTrader::")
                        ? "<##FFD773>🔮 &cYou have been cursed and cannot use any traders"
                        : "<##FFD773>🔮 &cYou have been cursed and cannot use any upgraders";
                send(target, curseText);
                if (!self) {
                    send(sender, "<##FFD773>🔮 &e" + target.getName() + " &chas been cursed");
                }
                target.playSound(net.kyori.adventure.sound.Sound.sound(
                        net.kyori.adventure.key.Key.key("entity.wither.spawn"),
                        net.kyori.adventure.sound.Sound.Source.MASTER, 1f, 1f));
            } else {
                Vars.delete(key);
                if (key.startsWith("NoGem::")) {
                    send(target, "<##FFD773>🔮 &bYou have broken your curse of no gems");
                    send(target, "<##FFD773>🔮 &bRejoin to get a random gem");
                } else if (key.startsWith("NoTrader::")) {
                    send(target, "<##FFD773>🔮 &bYou have broken your curse of no traders");
                } else {
                    send(target, "<##FFD773>🔮 &bYou have broken your curse of no upgraders");
                }
                target.playSound(net.kyori.adventure.sound.Sound.sound(
                        net.kyori.adventure.key.Key.key("entity.wither.spawn"),
                        net.kyori.adventure.sound.Sound.Source.MASTER, 1f, 1f));
                if (!self) {
                    send(sender, "<##FFD773>🔮 &e" + target.getName() + " &bhas been set free");
                }
            }
            return true;
        }
        if ("astra-curse".equalsIgnoreCase(curse)) {
            if (!Boolean.TRUE.equals(Vars.get("AstraNemGem::" + uuid))) {
                Vars.set("AstraNemGem::" + uuid, true);
                Vars.set("NoGem::" + uuid, true);
                Vars.setTemp("-TrimItem", "amethyst_material");
                Bliss.setTrim(target);
                if (self) {
                    BlissGemOps.clearGems(target);
                } else {
                    BlissGemOps.clearGems(target);
                }
                send(target, "<##FFD773>🔮 &cYou have been cursed");
                send(target, "<##FFD773>🔮 &bYou now possess the powers of "
                        + "<##A01FFF>&lᴀsᴛʀᴀ ɢᴇᴍ");
                if (!self) {
                    send(sender, "<##FFD773>🔮 &e" + target.getName() + " &chas been cursed");
                }
                target.playSound(net.kyori.adventure.sound.Sound.sound(
                        net.kyori.adventure.key.Key.key("entity.wither.spawn"),
                        net.kyori.adventure.sound.Sound.Source.MASTER, 1f, 1f));
            } else {
                BlissGemOps.astraCurseFree(target);
                send(target, "<##FFD773>🔮 &bYou have broken your curse");
                send(target, "<##FFD773>🔮 &cYou no longer possess the powers of "
                        + "<##A01FFF>&lᴀsᴛʀᴀ ɢᴇᴍ");
                if (!self) {
                    send(sender, "<##FFD773>🔮 &e" + target.getName() + " &bhas been set free");
                }
                target.playSound(net.kyori.adventure.sound.Sound.sound(
                        net.kyori.adventure.key.Key.key("entity.wither.spawn"),
                        net.kyori.adventure.sound.Sound.Source.MASTER, 1f, 1f));
            }
        }
        return true;
    }

    // ---- /bliss gem ------------------------------------------------------

    private boolean blissGem(CommandSender sender, String[] args) {
        String usage = "&cUsage: /bliss gem (player) (type) (tier)";
        String a2 = arg(args, 1);
        String a3 = arg(args, 2);
        String a4 = arg(args, 3);
        if (a3 == null || !List.of("astra", "fire", "life", "puff", "random", "speed",
                "strength", "flux", "wealth").contains(a3.toLowerCase(Locale.ROOT))) {
            send(sender, usage);
            return true;
        }
        if (a4 == null) {
            send(sender, usage);
            return true;
        }
        int tier;
        try {
            tier = Integer.parseInt(a4);
        } catch (NumberFormatException ex) {
            send(sender, "<##FFD773>🔮 <##FC8888>Argument must be an integer/number");
            return true;
        }
        if (a2 == null) {
            send(sender, usage);
            return true;
        }
        Player target = Bukkit.getPlayerExact(a2);
        if (target == null) {
            send(sender, "<##FFD773>🔮 <##FC8888>Cannot find that player!");
            return true;
        }
        if (tier != 1 && tier != 2) {
            tier = 1;
        }
        boolean loop = false;
        Integer energy = null;
        for (ItemStack it : target.getInventory().getContents()) {
            if (!loop && it != null && Bliss.isGem(it)) {
                loop = true;
                energy = Bliss.getEnergy(it);
            }
        }
        if (energy == null) {
            energy = 5;
        }
        if (Boolean.FALSE.equals(Vars.getTemp("-Options::MultipleGems"))) {
            BlissGemOps.clearGems(target);
        }
        if (!"random".equalsIgnoreCase(a3)) {
            ItemStack template = (ItemStack) Vars.getTemp(
                    "gem::" + a3.toLowerCase(Locale.ROOT) + "::" + tier + "::" + energy);
            if (template != null) {
                target.getInventory().addItem(template.clone());
            }
        } else {
            String[] pool = {"fire", "puff", "flux", "strength", "speed", "wealth",
                    "life", "astra"};
            String pick = pool[ThreadLocalRandom.current().nextInt(pool.length)];
            ItemStack template = (ItemStack) Vars.getTemp("gem::" + pick + "::" + tier + "::5");
            if (template != null) {
                target.getInventory().addItem(template.clone());
            }
        }
        return true;
    }

    // ---- /bliss item -----------------------------------------------------

    private boolean blissItem(CommandSender sender, Player player, String[] args) {
        String a2 = arg(args, 1);
        if (a2 == null) {
            send(sender, "&cUsage: /bliss item (!type) (player) (quantity)");
            return true;
        }
        if (!List.of("energy", "repairkit", "trader", "upgrader", "RestoraionTomb0",
                "RestoraionTomb1", "RestoraionTomb2", "RestoraionTomb3", "remote",
                "RestorationCore").contains(a2)) {
            send(sender, "&cUsage: /bliss item (type!) (player) (quantity)");
            return true;
        }
        String a4 = arg(args, 3);
        if (a4 == null) {
            send(sender, "&cUsage: /bliss item (type) (player) (!quantity)");
            return true;
        }
        int quantity;
        try {
            quantity = Integer.parseInt(a4);
        } catch (NumberFormatException ex) {
            send(sender, "<##FFD773>🔮 <##FC8888>Argument must be an integer/number");
            return true;
        }
        String a3 = arg(args, 2);
        if (a3 == null) {
            send(sender, "<##FFD773>🔮 <##FC8888>Cannot find that player!");
            return true;
        }
        Player target = Bukkit.getPlayerExact(a3);
        if (target == null) {
            send(sender, "<##FFD773>🔮 <##FC8888>Cannot find that player!");
            return true;
        }
        for (int i = 0; i < quantity; i++) {
            String templateKey = switch (a2) {
                case "trader" -> "trader";
                case "upgrader" -> "upgrader";
                // Source keys the bottle by the EXECUTOR's name (join stores UUIDs).
                case "energy" -> "energyitem::" + player.getName() + "::60";
                case "repairkit" -> "Bliss.Repair.4";
                case "RestoraionTomb0" -> "Bliss.Revive.0";
                case "RestoraionTomb1" -> "Bliss.Revive.1";
                case "RestoraionTomb2" -> "Bliss.Revive.2";
                case "RestoraionTomb3" -> "Bliss.Revive.3";
                case "remote" -> "menu";
                case "gemfragment" -> "Bliss.Fragment";
                case "RestorationCore" -> "Bliss.Restoration.Core";
                default -> null;
            };
            if (templateKey == null) {
                continue;
            }
            ItemStack template = (ItemStack) Vars.getTemp(templateKey);
            if (template != null) {
                target.getInventory().addItem(template.clone());
            }
        }
        return true;
    }

    // ---- /bliss progression ---------------------------------------------

    private boolean progression(CommandSender sender, String a2) {
        if (a2 == null) {
            send(sender, "&cYou must specify a Number");
            return true;
        }
        String lower = a2.toLowerCase(Locale.ROOT);
        if ("reset".equals(lower)) {
            Vars.set("Prog1", false);
            Vars.set("Prog2", false);
            Vars.set("Prog3", false);
            Vars.set("Prog4", false);
            Vars.set("Prog5", false);
            Vars.set("SmpStarted", false);
            return true;
        }
        switch (lower) {
            case "1" -> {
                for (Player lp : Bukkit.getOnlinePlayers()) {
                    BlissGemOps.clearGems(lp);
                    BlissGemOps.tradeGem(lp, 1, 5);
                    Vars.set("joined::" + lp.getUniqueId(), true);
                    Vars.set("grace::" + lp.getUniqueId(), 300);
                    Vars.set("Prog1", true);
                    Vars.set("Prog2", false);
                    Vars.set("Prog3", false);
                    Vars.set("Prog4", false);
                    Vars.set("Prog5", false);
                    Vars.set("Gaps", false);
                    Vars.set("Villagers", false);
                    Vars.set("Pearls", false);
                    Vars.set("SmpStarted", true);
                    phaseCeremony("<##cafca4>&lPhase 1", "<##f9f4d3>The Creation of Everything",
                            "worldborder set 2000 200");
                }
            }
            case "2" -> {
                Vars.set("Prog1", false);
                Vars.set("Prog2", true);
                Vars.set("Prog3", false);
                Vars.set("Prog4", false);
                Vars.set("Prog5", false);
                Vars.set("Gaps", true);
                Vars.set("Villagers", false);
                Vars.set("Pearls", false);
                Vars.set("SmpStarted", true);
                phaseCeremony("&c&lPhase 2", "<##FC8888>Into the Fire",
                        "worldborder set 6000 200");
            }
            case "3" -> {
                Vars.set("Prog1", false);
                Vars.set("Prog2", false);
                Vars.set("Prog3", true);
                Vars.set("Prog4", false);
                Vars.set("Prog5", false);
                Vars.set("Gaps", true);
                Vars.set("Villagers", false);
                Vars.set("Pearls", false);
                Vars.set("SmpStarted", true);
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "recipe upgrader ON");
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "recipe trader ON");
                phaseCeremony("&5&lPhase 3", "<##EB2ED8>The Next Level",
                        "worldborder set 12000 300");
            }
            case "4" -> {
                Vars.set("Prog1", false);
                Vars.set("Prog2", false);
                Vars.set("Prog3", false);
                Vars.set("Prog4", true);
                Vars.set("Prog5", false);
                Vars.set("SmpStarted", true);
                Vars.set("Gaps", true);
                Vars.set("Villagers", true);
                Vars.set("Pearls", false);
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "recipe upgrader ON");
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "recipe trader ON");
                phaseCeremony("&a&lPhase 4", "<##7cdaa0>Village and Pillage",
                        "worldborder set 16000 300");
            }
            default -> {
            }
        }
        return true;
    }

    private void phaseCeremony(String title, String subtitle, String consoleCommand) {
        var sound = net.kyori.adventure.sound.Sound.sound(
                net.kyori.adventure.key.Key.key("minecraft:ui.toast.challenge_complete"),
                net.kyori.adventure.sound.Sound.Source.MASTER, 1f, 1f);
        var times = net.kyori.adventure.title.Title.Times.times(
                java.time.Duration.ofMillis(500), java.time.Duration.ofSeconds(3),
                java.time.Duration.ofSeconds(1));
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.playSound(sound);
            p.showTitle(net.kyori.adventure.title.Title.title(
                    Text.mm(title), Text.mm(subtitle), times));
        }
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), consoleCommand);
    }

    // ---- /bliss pedestal -------------------------------------------------

    private boolean pedestal(CommandSender sender, Player player, String a2) {
        if (a2 == null) {
            send(sender, "&cUse activate/deactivate/set");
            return true;
        }
        switch (a2.toLowerCase(Locale.ROOT)) {
            case "set" -> {
                if (player == null) {
                    send(sender, "&cOnly players can set the pedestal location.");
                    return true;
                }
                Location below = player.getLocation().clone().subtract(0, 1, 0);
                Vars.set("PedestalLoc", below);
                // Skript: wait 10 ticks, then derive the layout.
                Bukkit.getScheduler().runTaskLater(Bukkit.getPluginManager()
                        .getPlugin("BlissMP"), () -> setPedestalLayout(below), 10L);
            }
            case "activate" -> {
                EmbedFeature.pedestalActiveEmbed();
                Vars.set("PedestalBreakTimer", 0);
                Vars.set("PedestalDura", 0);
                Vars.set("PedestalActive", true);
                Location loc = Vars.getLocation("PedestalLoc");
                if (loc != null) {
                    playAt(loc, "block.beacon.ambient", 80f, 1.6f);
                    place(loc, BlissPedestalData.ACTIVATE_PEDESTAL);
                    Location debris = Vars.getLocation("DebrisLoc");
                    if (debris != null) {
                        place(debris, BlissPedestalData.ACTIVATE_DEBRIS);
                        place(debris.clone().subtract(0, 1, 0),
                                BlissPedestalData.ACTIVATE_DEBRIS_BELOW);
                    }
                    for (var entry : BlissPedestalData.ACTIVATE.entrySet()) {
                        int[] off = BlissPedestalData.OFFSETS.get(entry.getKey());
                        if (off == null) {
                            continue;
                        }
                        place(loc.clone().add(off[0], off[1], off[2]), entry.getValue());
                    }
                }
                Vars.set("PedestalRepair", false);
                Vars.set("PedestalCount", 0);
                Vars.set("PedestalTimer", 0);
                Vars.set("PedestalRevive", false);
                Vars.set("RevivalProgress", false);
                Vars.setTemp("-Reviving", false);
                for (Player p : Bukkit.getOnlinePlayers()) {
                    Text.send(p, "<##FE8120>Pedestal has &2 Opened");
                }
            }
            case "deactivate" -> {
                EmbedFeature.pedestalDeactiveEmbed();
                Vars.set("PedestalActive", false);
                Location loc = Vars.getLocation("PedestalLoc");
                if (loc != null) {
                    place(loc, BlissPedestalData.DEACTIVATE_PEDESTAL);
                    Location debris = Vars.getLocation("DebrisLoc");
                    if (debris != null) {
                        place(debris, BlissPedestalData.DEACTIVATE_DEBRIS);
                    }
                    for (var entry : BlissPedestalData.DEACTIVATE.entrySet()) {
                        int[] off = BlissPedestalData.OFFSETS.get(entry.getKey());
                        if (off == null) {
                            continue;
                        }
                        place(loc.clone().add(off[0], off[1], off[2]), entry.getValue());
                    }
                }
                Vars.set("PedestalRepair", false);
                Vars.set("PedestalCount", 0);
                Vars.set("PedestalTimer", 0);
                Vars.set("PedestalRevive", false);
                Vars.setTemp("-Reviving", false);
                for (Player p : Bukkit.getOnlinePlayers()) {
                    Text.send(p, "<##FE8120>Pedestal has &cClosed");
                }
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "weather clear");
                Vars.set("Beacon", false);
                Vars.set("Debris", false);
                for (Player p : Bukkit.getOnlinePlayers()) {
                    Vars.setTemp("-attempts." + p.getUniqueId(), 0);
                }
            }
            default -> {
            }
        }
        return true;
    }

    /** Skript: the {@code pedestal set} layout (after the 10-tick wait). */
    private void setPedestalLayout(Location pedestalLoc) {
        Vars.set("ParticleLoc", pedestalLoc.clone().add(0, 1, 0));
        // Original: "2 blocks below player"; the player stood at PedestalLoc + 1.
        Vars.set("DebrisLoc", pedestalLoc.clone().subtract(0, 1, 0));
        Vars.set("PedestalLoc1", pedestalLoc.clone().add(0, 1, 0));
        for (var entry : BlissPedestalData.OFFSETS.entrySet()) {
            int[] off = entry.getValue();
            Vars.set(entry.getKey(), pedestalLoc.clone().add(off[0], off[1], off[2]));
        }
        Vars.set("Beacon", false);
        Vars.set("Debris", false);
        Vars.set("PedestalRepair", false);
        Vars.set("PedestalCount", 0);
        Vars.set("PedestalTimer", 0);
        Vars.set("PedestalRevive", false);
        Vars.set("RevivalProgress", false);
        Vars.setTemp("-Reviving", false);
    }

    private static void place(Location loc, String blockData) {
        World world = loc.getWorld();
        if (world == null || blockData == null) {
            return;
        }
        Block block = loc.getBlock();
        try {
            block.setBlockData(Bukkit.createBlockData(blockData));
        } catch (IllegalArgumentException ex) {
            // Unknown block state string — skip (logged by caller if needed)
        }
    }

    private static void playAt(Location loc, String key, float volume, float pitch) {
        var sound = net.kyori.adventure.sound.Sound.sound(
                net.kyori.adventure.key.Key.key(key),
                net.kyori.adventure.sound.Sound.Source.MASTER, volume, pitch);
        World world = loc.getWorld();
        if (world != null) {
            for (Player p : world.getPlayers()) {
                p.playSound(sound, loc.getX(), loc.getY(), loc.getZ());
            }
        }
    }

    // ------------------------------------------------------------------
    // /swapgem
    // ------------------------------------------------------------------

    private boolean swapgem(CommandSender sender, String[] args) {
        if (!(sender instanceof Player self)) {
            return true;
        }
        String a1 = arg(args, 0);
        if (a1 == null) {
            return true;
        }
        if ("decline".equalsIgnoreCase(a1)) {
            String requesterName = arg(args, 1);
            Player requester = requesterName != null ? Bukkit.getPlayerExact(requesterName) : null;
            if (requester != null) {
                String offerKey = "-swapOffer::" + self.getUniqueId() + "::" + requester.getUniqueId();
                if (Boolean.TRUE.equals(Vars.getTemp(offerKey))) {
                    Vars.deleteTemp(offerKey);
                    send(self, "<##FFE188>🔮 &cYou declined the gem swap offer from &e" + requester.getName());
                    send(requester, "<##FFE188>🔮 &e" + self.getName() + " &cdeclined your gem swap offer");
                    return true;
                }
            }
            send(self, "<##FFE188>🔮 &cNo active gem swap offer to decline.");
            return true;
        }
        Player other = Bukkit.getPlayerExact(a1);
        if (BlissGemOps.blissHasRestrictedMythic(self)) {
            send(self, "You have a mythic gem, you can't trade it");
            return true;
        }
        if (other == null || !other.isOnline() || other.equals(self)) {
            send(self, "<##FFE188>🔮 &cThat player is no longer online.");
            return true;
        }
        if (BlissGemOps.blissHasRestrictedMythic(other)) {
            send(self, "That player has a mythic gem, they can't trade it");
            return true;
        }
        String offerKey = "-swapOffer::" + self.getUniqueId() + "::" + other.getUniqueId();
        if (!Boolean.TRUE.equals(Vars.getTemp(offerKey))) {
            send(self, "<##FFE188>🔮 &cNo active gem swap offer from &e" + other.getName());
            return true;
        }
        Vars.deleteTemp(offerKey);

        int slot1 = -1;
        ItemStack gemStack1 = null;
        if (Bliss.isGem(other.getInventory().getItemInOffHand())) {
            gemStack1 = other.getInventory().getItemInOffHand();
            slot1 = 40;
        } else {
            for (int i = 0; i < other.getInventory().getSize(); i++) {
                ItemStack it = other.getInventory().getItem(i);
                if (it != null && Bliss.isGem(it)) {
                    gemStack1 = it;
                    slot1 = i;
                    break;
                }
            }
        }
        int slot2 = -1;
        ItemStack gemStack2 = null;
        if (Bliss.isGem(self.getInventory().getItemInOffHand())) {
            gemStack2 = self.getInventory().getItemInOffHand();
            slot2 = 40;
        } else {
            for (int i = 0; i < self.getInventory().getSize(); i++) {
                ItemStack it = self.getInventory().getItem(i);
                if (it != null && Bliss.isGem(it)) {
                    gemStack2 = it;
                    slot2 = i;
                    break;
                }
            }
        }
        if (gemStack1 == null || gemStack2 == null) {
            send(self, "<##FFE188>🔮 &cBoth players must have a gem to complete the swap.");
            send(other, "<##FFE188>🔮 &cBoth players must have a gem to complete the swap.");
            return true;
        }
        // Consume one Trader item from the requester (other)
        int traderSlot = -1;
        String traderPlain = Text.plain(Text.mm("<##E9C2FF>&lᴛʀᴀᴅᴇʀ"));
        for (int i = 0; i < other.getInventory().getSize(); i++) {
            ItemStack it = other.getInventory().getItem(i);
            if (it != null && !it.getType().isAir()
                    && Text.plain(Bliss.itemName(it)).contains(traderPlain)) {
                traderSlot = i;
                break;
            }
        }
        if (traderSlot < 0) {
            send(self, "<##FFE188>🔮 &c" + other.getName() + " no longer has a Trader item.");
            send(other, "<##FFE188>🔮 &cYou need a Trader item to complete the swap.");
            return true;
        }
        ItemStack traderStack = other.getInventory().getItem(traderSlot);
        if (traderStack != null) {
            if (traderStack.getAmount() <= 1) {
                other.getInventory().setItem(traderSlot, new ItemStack(Material.AIR));
            } else {
                traderStack.setAmount(traderStack.getAmount() - 1);
                other.getInventory().setItem(traderSlot, traderStack);
            }
        }
        ItemStack giveToSelf = gemStack1.clone();
        ItemStack giveToOther = gemStack2.clone();
        if (slot1 == 40) {
            other.getInventory().setItemInOffHand(giveToOther);
        } else {
            other.getInventory().setItem(slot1, giveToOther);
        }
        if (slot2 == 40) {
            self.getInventory().setItemInOffHand(giveToSelf);
        } else {
            self.getInventory().setItem(slot2, giveToSelf);
        }
        Bliss.resetCooldown(self);
        Bliss.resetCooldown(other);
        send(self, "<##FFE188>🔮 &aGem swap completed with &e" + other.getName() + "&a!");
        send(other, "<##FFE188>🔮 &aGem swap completed with &e" + self.getName() + "&a!");
        return true;
    }

    // ------------------------------------------------------------------
    // simple commands
    // ------------------------------------------------------------------

    private boolean setTier(CommandSender sender, String[] args) {
        String a1 = arg(args, 0);
        if (a1 == null) {
            return true;
        }
        int tier;
        try {
            tier = Integer.parseInt(a1);
        } catch (NumberFormatException ex) {
            return true;
        }
        String a2 = arg(args, 1);
        Player target = a2 != null ? Bukkit.getPlayerExact(a2)
                : (sender instanceof Player p ? p : null);
        if (target != null) {
            Bliss.setTier(target, tier);
        }
        return true;
    }

    private boolean addEnergy(CommandSender sender, String[] args) {
        String a1 = arg(args, 0);
        String a2 = arg(args, 1);
        if (a1 == null || a2 == null) {
            return true;
        }
        Player target = Bukkit.getPlayerExact(a1);
        if (target == null) {
            return true;
        }
        try {
            Bliss.addEnergy(target, Double.parseDouble(a2));
        } catch (NumberFormatException ignored) {
            // Skript: parse failure → no call
        }
        return true;
    }

    private boolean withdrawCommand(CommandSender sender, String[] args) {
        Player player = sender instanceof Player p ? p : null;
        if (player == null) {
            return true;
        }
        if (BlissGemOps.blissHasRestrictedMythic(player)) {
            send(player, "You own a mythic gem, you can't withdraw");
            return true;
        }
        if (Boolean.TRUE.equals(Vars.getTemp("-trading::" + player.getUniqueId()))) {
            send(player, "&cYou cannot withdraw energy while trading.");
            return true;
        }
        if (Boolean.TRUE.equals(Vars.getTemp("-attempts." + player.getUniqueId()))) {
            send(player, "&cYou cannot withdraw energy right now.");
            return true;
        }
        String a1 = arg(args, 0);
        if (a1 == null) {
            return true;
        }
        int amount;
        try {
            amount = Integer.parseInt(a1);
        } catch (NumberFormatException ex) {
            return true;
        }
        if (amount <= 0) {
            return true;
        }
        for (ItemStack it : player.getInventory().getContents()) {
            if (it == null || !Bliss.isGem(it)) {
                continue;
            }
            Integer energy = Bliss.getEnergy(it);
            if (energy == null) {
                continue;
            }
            int num = energy - amount;
            if (num < 1) {
                send(player, "&cYou Are Not &b&lOverflowing");
            } else {
                Object bank = Vars.get("Energy::" + player.getUniqueId());
                double bankValue = bank instanceof Number n ? n.doubleValue() : 0;
                Vars.set("Energy::" + player.getUniqueId(), bankValue - amount);
                Bliss.setEnergy(player, num);
                ItemStack template = (ItemStack) Vars.getTemp(
                        "energyitem::" + player.getUniqueId() + "::60");
                if (template != null) {
                    Bliss.giveStacks(player, template, amount);
                }
                send(player, "<##FFD773>🔮 Bottled &f&l" + a1 + " <##96FFD9>ᴇɴᴇʀɢʏ");
                return true;
            }
        }
        return true;
    }

    private boolean setEnergyCommand(CommandSender sender, String[] args) {
        String a1 = arg(args, 0);
        String a2 = arg(args, 1);
        if (a1 == null || a2 == null) {
            return true;
        }
        Player target = Bukkit.getPlayerExact(a1);
        if (target == null) {
            return true;
        }
        try {
            Bliss.setEnergy(target, Integer.parseInt(a2));
        } catch (NumberFormatException ignored) {
            // Skript: parse failure → no call
        }
        return true;
    }

    private boolean cooldownCommand(CommandSender sender, String[] args) {
        String a1 = arg(args, 0);
        if (a1 != null) {
            Player target = Bukkit.getPlayerExact(a1);
            if (target != null) {
                Bliss.resetCooldown(target);
                Vars.deleteTemp("-trading::" + target.getUniqueId());
            }
            send(sender, "<##FFD773>🔮 <##B8FFFB>Cooldowns have been reset for "
                    + "<##FFD773>" + a1 + "<##B8FFFB>!");
            if (target != null && sender instanceof Player self
                    && !target.getUniqueId().equals(self.getUniqueId())) {
                send(target, "<##FFD773>🔮 <##B8FFFB>Your cooldowns have been reset!");
            }
        } else if (sender instanceof Player self) {
            Bliss.resetCooldown(self);
            Vars.deleteTemp("-trading::" + self.getUniqueId());
            send(self, "<##FFD773>🔮 <##B8FFFB>Your cooldowns have been reset!");
        }
        return true;
    }

    // ------------------------------------------------------------------
    // /trust
    // ------------------------------------------------------------------

    private boolean trustCommand(CommandSender sender, String[] args) {
        Player player = sender instanceof Player p ? p : null;
        if (player == null) {
            return true;
        }
        String a1 = arg(args, 0);
        String a2 = arg(args, 1);
        if ("list".equalsIgnoreCase(a1)) {
            int slot = 0;
            Inventory gui = Bukkit.createInventory(null, 27,
                    Text.mm("<##FFE4AB>ᴛʀᴜsᴛᴇᴅ ᴘʟᴀʏᴇʀs"));
            for (Object o : tempTrustedList(player)) {
                if (slot >= 27) {
                    break;
                }
                String name = String.valueOf(o);
                OfflineEntry entry = offlineProfile(name);
                ItemStack head = new ItemStack(Material.PLAYER_HEAD);
                SkullMeta meta = (SkullMeta) head.getItemMeta();
                if (meta != null) {
                    if (entry.profile() != null) {
                        meta.setOwnerProfile(entry.profile());
                    }
                    meta.displayName(Text.mm("<##B8FFFB>" + entry.displayName()));
                    meta.lore(List.of(Text.mm(""), Text.mm("&fClick to &cuntrust")));
                    head.setItemMeta(meta);
                }
                gui.setItem(slot, head);
                slot++;
            }
            player.openInventory(gui);
            return true;
        }
        if (a1 == null || a2 == null) {
            return true;
        }
        if ("add".equalsIgnoreCase(a1)) {
            if (a2.equals(player.getName())) {
                send(player, "<##FFD773>🔮 <##FC8888>You cannot trust yourself!");
                return true;
            }
            UUID argUuid = offlineUuid(a2);
            if (tempTrustedList(player).stream()
                    .anyMatch(v -> String.valueOf(v).equals(argUuid.toString()))) {
                send(player, "<##FFD773>🔮 <##B8FFFB>" + a2 + " &cis already trusted!");
            } else {
                List<Object> list = tempTrustedList(player);
                list.add(argUuid.toString());
                Vars.setTemp("-Trusted::" + player.getUniqueId() + "::*", list);
                send(player, "<##FFD773>🔮 &aTrusted <##B8FFFB>" + a2);
            }
            return true;
        }
        if ("remove".equalsIgnoreCase(a1)) {
            if (a2.equals(player.getName())) {
                send(player, "<##FFD773>🔮 <##FC8888>You cannot untrust yourself!");
                return true;
            }
            UUID argUuid = offlineUuid(a2);
            List<Object> list = tempTrustedList(player);
            if (list.stream().anyMatch(v -> String.valueOf(v).equals(argUuid.toString()))) {
                send(player, "<##FFD773>🔮 &cUntrusted <##B8FFFB>" + a2);
                list.removeIf(v -> String.valueOf(v).equals(argUuid.toString()));
                Vars.setTemp("-Trusted::" + player.getUniqueId() + "::*", list);
            }
        }
        return true;
    }

    record OfflineEntry(PlayerProfile profile, String displayName) {
    }

    private static OfflineEntry offlineProfile(String name) {
        UUID id = offlineUuid(name);
        PlayerProfile profile = Bukkit.createProfile(id, name);
        return new OfflineEntry(profile, name);
    }

    static UUID offlineUuid(String name) {
        Player exact = Bukkit.getPlayerExact(name);
        if (exact != null) {
            return exact.getUniqueId();
        }
        return UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(
                java.nio.charset.StandardCharsets.UTF_8));
    }

    @SuppressWarnings("unchecked")
    static List<Object> tempTrustedList(Player player) {
        Object v = Vars.getTemp("-Trusted::" + player.getUniqueId() + "::*");
        return v instanceof List<?> list ? new ArrayList<>((List<Object>) list)
                : new ArrayList<>();
    }
}
