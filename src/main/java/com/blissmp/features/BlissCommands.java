package com.blissmp.features;

import com.blissmp.commands.CommandManager;
import com.blissmp.managers.ProgressionConfig;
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
import com.destroystokyo.paper.profile.PlayerProfile;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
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

    /** Tracked Trusted Players GUI inventories opened by {@code /trust list}. */
    static final Set<Inventory> OPEN_TRUSTED_GUIS =
            Collections.newSetFromMap(new WeakHashMap<>());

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
        String cur = args.length > 0 ? args[args.length - 1] : "";
        switch (lower) {
            case "swapgem":
                return pos == 1 ? CommandManager.filter(playerNames(), cur) : List.of();
            case "set-tier":
                if (pos == 1) {
                    List<String> opts = new ArrayList<>(List.of("1", "2"));
                    opts.addAll(playerNames());
                    return CommandManager.filter(opts, cur);
                }
                if (pos == 2) {
                    List<String> opts = new ArrayList<>(playerNames());
                    opts.addAll(List.of("1", "2"));
                    return CommandManager.filter(opts, cur);
                }
                return List.of();
            case "addenergy":
                if (pos == 1) {
                    return CommandManager.filter(playerNames(), cur);
                }
                if (pos == 2) {
                    return CommandManager.filter(
                            List.of("-5", "-1", "1", "2", "3", "4", "5", "6", "7", "8", "9", "10"),
                            cur);
                }
                return List.of();
            case "withdraw":
                return pos == 1
                        ? CommandManager.filter(
                        List.of("1", "2", "3", "4", "5", "6", "7", "8", "9"), cur)
                        : List.of();
            case "set-energy":
                if (pos == 1) {
                    return CommandManager.filter(playerNames(), cur);
                }
                if (pos == 2) {
                    return CommandManager.filter(
                            List.of("0", "1", "2", "3", "4", "5", "6", "7", "8", "9", "10"), cur);
                }
                return List.of();
            case "cooldown":
            case "cd":
                return pos == 1 ? CommandManager.filter(playerNames(), cur) : List.of();
            case "trust":
                if (pos == 1) {
                    return CommandManager.filter(List.of("add", "remove", "list"), cur);
                }
                return pos == 2 ? CommandManager.filter(playerNames(), cur) : List.of();
            case "bliss":
            case "blissgems":
                return CommandManager.filter(blissTab(sender, args, pos), cur);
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
        return Bliss.isOpOrAdmin(sender);
    }

    private static void send(CommandSender target, String message) {
        Text.send(target, message);
    }

    private static String arg(String[] args, int i) {
        return args.length > i ? args[i] : null;
    }

    private static void sendBlissHelp(CommandSender sender) {
        send(sender, "<##FFD773>🔮 &f&lBliss Help Menu");
        send(sender, "<##FFD773>🔮 &f&l/bliss gem (player) (type) (tier)");
        send(sender, "<##FFD773>🔮 &f&l/bliss item (type) [player] [quantity]");
        send(sender, "<##FFD773>🔮 &f&l/bliss revive [player]");
        send(sender, "<##FFD773>🔮 &f&l/bliss set-energy (player) [amount]");
        send(sender, "<##FFD773>🔮 &f&l/bliss set-charge (player) [charge]");
        send(sender, "<##FFD773>🔮 &f&l/bliss withdraw [amount]");
        send(sender, "<##FFD773>🔮 &f&l/bliss progression [reset/1/2/3/4/5/status/border/reload]");
        send(sender, "<##FFD773>🔮 &f&l/bliss pedestal [set/activate/deactivate/status]");
        send(sender, "<##FFD773>🔮 &f&l/bliss point [activate [here]/deactivate/status]");
        send(sender, "<##FFD773>🔮 &f&l/itemrecipe [item] &7— View Bliss crafting recipes GUI");
        send(sender, "<##FFD773>🔮 &f&l/bliss config [GoldenApples/Pearls/Villagers] [Enable/Disable]");
        send(sender, "<##FFD773>🔮 &f&l/bliss reload");
        send(sender, "<##FFD773>🔮 &f&l/bliss particles [default/less/none]");
        send(sender, "<##FFD773>🔮 &f&l/bliss Spawn-Disable [On/Off]");
        send(sender, "<##FFD773>🔮 &f&l/bliss toggle [On/Off]");
        send(sender, "<##FFD773>🔮 &f&l/bliss set-curse (Curse) <player>");
    }

    // ------------------------------------------------------------------
    // /bliss tab completion
    // ------------------------------------------------------------------

    private List<String> blissTab(CommandSender sender, String[] args, int pos) {
        String arg1 = args.length > 0 ? args[0] : "";
        List<String> out = new ArrayList<>();
        if (pos == 1) {
            if (op(sender)) {
                out.addAll(List.of("gem", "item", "particles", "revive", "set-energy",
                        "set-charge", "withdraw", "progression", "pedestal", "config",
                        "reload", "help", "spawn-disable", "info", "set-curse", "toggle", "point"));
            } else {
                out.addAll(List.of("particles", "withdraw", "help", "info"));
            }
            return out;
        }
        if ("progression".equalsIgnoreCase(arg1) || "prog".equalsIgnoreCase(arg1)) {
            if (pos == 2) {
                return List.of("1", "2", "3", "4", "5", "reset", "status", "border", "reload");
            }
            if (args.length >= 2 && "border".equalsIgnoreCase(args[1])) {
                return ProgressionConfig.tabCompleteBorder(args, 2);
            }
            return List.of();
        }
        switch (arg1.toLowerCase(Locale.ROOT)) {
            case "point" -> {
                if (pos == 2 && op(sender)) {
                    out.addAll(List.of("activate", "deactivate", "status"));
                } else if (pos == 3 && op(sender) && args.length >= 2
                        && "activate".equalsIgnoreCase(args[1])) {
                    out.add("here");
                }
            }
            case "revive" -> {
                if (pos == 2 && op(sender)) {
                    out.addAll(playerNames());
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
                    out.addAll(List.of("0", "50", "100"));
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
                    out.addAll(List.of("1", "2", "3", "4", "5", "6", "7", "8", "9"));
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
                    out.addAll(List.of("energy", "repairkit", "RestorationTomb3",
                            "RestorationTomb2", "RestorationTomb1", "RestorationTomb0",
                            "trader", "upgrader", "remote", "gemfragment", "RestorationCore"));
                } else if (pos == 3) {
                    out.addAll(playerNames());
                } else if (pos == 4) {
                    out.addAll(List.of("1", "5", "10"));
                }
            }
            case "particles", "performance" -> {
                if (pos == 2) {
                    out.addAll(List.of("default", "less", "none"));
                }
            }
            case "pedestal" -> {
                if (pos == 2) {
                    out.addAll(List.of("set", "activate", "deactivate", "status"));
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
            sendBlissHelp(sender);
            return true;
        }
        Player player = sender instanceof Player p ? p : null;
        String lower = a1.toLowerCase(Locale.ROOT);

        switch (lower) {
            case "point": {
                if (!op(sender)) {
                    send(sender, "&cYou don't have permission to use this command.");
                    return true;
                }
                String a2 = arg(args, 1);
                String a3 = arg(args, 2);
                if ("activate".equalsIgnoreCase(a2)) {
                    Location targetBase;
                    if ("here".equalsIgnoreCase(a3)) {
                        if (player == null) {
                            send(sender, "&cOnly in-game players can use /bliss point activate here.");
                            return true;
                        }
                        targetBase = player.getLocation();
                    } else {
                        targetBase = Vars.getLocation("PedestalLoc");
                        if (targetBase == null || targetBase.getWorld() == null) {
                            send(sender, "&cPedestal location is not set! Run &e/pedestal set &cfirst, or use &e/bliss point activate here &cto spawn it at your location.");
                            return true;
                        }
                    }
                    if (!BlissOrbSystem.activate(targetBase)) {
                        send(sender, "&cCould not activate the Bliss Point orb (invalid or unloaded world).");
                        return true;
                    }
                    Location orbLoc = BlissOrbSystem.activeLocation();
                    String where = orbLoc != null
                            ? String.format(Locale.ROOT, "&7(%s: %.1f, %.1f, %.1f)",
                            orbLoc.getWorld().getName(), orbLoc.getX(), orbLoc.getY(), orbLoc.getZ())
                            : "";
                    send(sender, "<##FFD773>🔮 &aBliss Point launch orb activated! " + where);
                    send(sender, "&7Players who jump underneath the orb are launched into a safe sky-glide.");
                } else if ("deactivate".equalsIgnoreCase(a2)) {
                    BlissOrbSystem.deactivate();
                    send(sender, "<##FFD773>🔮 &cBliss Point launch orb deactivated.");
                } else if ("status".equalsIgnoreCase(a2)) {
                    boolean active = BlissOrbSystem.isActive();
                    Location orbLoc = BlissOrbSystem.activeLocation();
                    Location ped = Vars.getLocation("PedestalLoc");
                    send(sender, "<##FFD773>🔮 &f&lBliss Point Status: "
                            + (active ? "&a&lACTIVE" : "&c&lINACTIVE"));
                    if (active && orbLoc != null && orbLoc.getWorld() != null) {
                        send(sender, "&7Orb Location: &f" + orbLoc.getWorld().getName()
                                + " &e(" + Math.round(orbLoc.getX()) + ", "
                                + Math.round(orbLoc.getY()) + ", "
                                + Math.round(orbLoc.getZ()) + ")");
                    }
                    send(sender, "&7Pedestal Set: " + (ped != null && ped.getWorld() != null
                            ? "&aYes &7(" + ped.getWorld().getName() + " "
                            + Math.round(ped.getX()) + ", " + Math.round(ped.getY())
                            + ", " + Math.round(ped.getZ()) + ")"
                            : "&cNo &7(run /pedestal set or /bliss point activate here)"));
                } else {
                    send(sender, "&cUsage: /bliss point <activate [here]|deactivate|status>");
                }
                return true;
            }
            case "particles":
            case "performance": {
                String a2 = arg(args, 1);
                if (a2 == null) {
                    send(sender, "<##FFE188>🔮 &cUsage: /bliss particles <default|less|none>");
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
                    send(sender, "<##FFE188>🔮 &cUsage: /bliss particles <default|less|none>");
                }
                return true;
            }
            case "help": {
                sendBlissHelp(sender);
                return true;
            }
            case "revive": {
                if (!op(sender)) {
                    send(sender, "&cYou don't have permission to use this command.");
                    return true;
                }
                String a2 = arg(args, 1);
                Player target = a2 != null ? Bliss.resolveOnlinePlayer(a2) : player;
                if (target == null) {
                    send(sender, "&cUsage: /bliss revive <player>");
                    return true;
                }
                boolean hadBroken = false;
                boolean hadGem = false;
                for (ItemStack it : target.getInventory().getContents()) {
                    if (it != null && Bliss.isGem(it)) {
                        hadGem = true;
                        if (Integer.valueOf(0).equals(Bliss.getEnergy(it))) {
                            hadBroken = true;
                        }
                    }
                }
                if (!hadGem) {
                    send(sender, "<##FFD773>🔮 &c" + target.getName() + " does not have a gem in their inventory.");
                    return true;
                }
                if (hadBroken) {
                    Bliss.restoreGem(target);
                } else {
                    Bliss.setEnergy(target, Math.max(5, Bliss.currentEnergy(target)));
                }
                send(sender, "<##FFD773>🔮 &aRestored &e" + target.getName() + "&a's gem to Pristine!");
                if (target != player) {
                    send(target, "<##FFD773>🔮 &aYour gem has been restored to &bPristine&a!");
                }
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
                    send(sender, "&cYou don't have permission to use this command.");
                    return true;
                }
                return blissGem(sender, args);
            }
            case "item": {
                if (!op(sender)) {
                    send(sender, "&cYou don't have permission to use this command.");
                    return true;
                }
                return blissItem(sender, player, args);
            }
            case "set-energy": {
                if (!op(sender)) {
                    send(sender, "&cYou don't have permission to use this command.");
                    return true;
                }
                String a2 = arg(args, 1);
                String a3 = arg(args, 2);
                if (a2 == null) {
                    send(sender, "&cUsage: /bliss set-energy <player> <0-10>");
                    return true;
                }
                Player target;
                String amountStr;
                if (a3 == null && player != null) {
                    target = player;
                    amountStr = a2;
                } else {
                    target = Bliss.resolveOnlinePlayer(a2);
                    amountStr = a3;
                }
                if (target == null) {
                    send(sender, "<##FFD773>🔮 <##FC8888>Cannot find player &f" + a2 + "<##FC8888>!");
                    return true;
                }
                if (amountStr == null) {
                    send(sender, "&cUsage: /bliss set-energy <player> <0-10>");
                    return true;
                }
                try {
                    int val = Math.max(0, Math.min(Bliss.MAX_ENERGY, Integer.parseInt(amountStr)));
                    Bliss.setEnergy(target, val);
                    send(sender, "<##FFD773>🔮 &aSet &e" + target.getName() + "&a's gem energy to &b" + val + "&a.");
                } catch (NumberFormatException ex) {
                    send(sender, "<##FFD773>🔮 <##FC8888>Energy must be a number between 0 and 10.");
                }
                return true;
            }
            case "set-charge": {
                if (!op(sender)) {
                    send(sender, "&cYou don't have permission to use this command.");
                    return true;
                }
                String a2 = arg(args, 1);
                String a3 = arg(args, 2);
                if (a2 == null || a3 == null) {
                    send(sender, "&fCorrect Usage: /bliss set-charge <player> <charge>");
                    return true;
                }
                Player target = Bliss.resolveOnlinePlayer(a2);
                if (target == null) {
                    send(sender, "<##FFD773>🔮 <##FC8888>Cannot find player &f" + a2 + "<##FC8888>!");
                    return true;
                }
                try {
                    int charge = Integer.parseInt(a3);
                    Vars.set("fluxKinetic::" + target.getUniqueId(), charge);
                    send(sender, "<##FFD773>🔮 &aSet &e" + target.getName() + "&a's Flux charge to &b" + charge + "&a.");
                } catch (NumberFormatException ex) {
                    send(sender, "<##FFD773>🔮 <##FC8888>Charge must be a valid integer.");
                }
                return true;
            }
            case "withdraw": {
                if (player == null) {
                    send(sender, "&cOnly players can withdraw energy.");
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
                String a2 = arg(args, 1);
                if (a2 == null) {
                    send(sender, "&cUsage: /bliss withdraw <amount>");
                    return true;
                }
                double amount;
                try {
                    amount = Double.parseDouble(a2);
                } catch (NumberFormatException ex) {
                    send(sender, "&cAmount must be a positive whole number.");
                    return true;
                }
                if (!Double.isFinite(amount) || amount < 1.0 || amount > 10000.0) {
                    send(sender, "&cAmount must be a positive whole number.");
                    return true;
                }
                int wholeAmount = (int) amount;
                boolean foundGem = false;
                for (ItemStack it : player.getInventory().getContents()) {
                    if (it == null || !Bliss.isGem(it)) {
                        continue;
                    }
                    foundGem = true;
                    Integer energy = Bliss.getEnergy(it);
                    if (energy == null) {
                        continue;
                    }
                    int num = energy - wholeAmount;
                    if (num < 1) {
                        send(player, "&cYou Are Not &b&lOverflowing");
                    } else {
                        Bliss.setEnergy(player, num);
                        Vars.set("Energy::" + player.getUniqueId(), num);
                        ItemStack template = energyBottleTemplate(player);
                        Bliss.giveStacks(player, template, wholeAmount);
                        send(player, "<##FFD773>🔮 Bottled &f&l" + wholeAmount
                                + " <##96FFD9>ᴇɴᴇʀɢʏ");
                        return true;
                    }
                }
                if (!foundGem) {
                    send(player, "&cYou do not have a gem in your inventory.");
                }
                return true;
            }
            case "progression":
            case "prog": {
                if (!op(sender)) {
                    send(sender, "&cYou don't have permission to use this command.");
                    return true;
                }
                return progression(sender, args);
            }
            case "reload": {
                if (!op(sender)) {
                    send(sender, "&cYou don't have permission to use this command.");
                    return true;
                }
                ProgressionConfig.reloadAll(sender);
                return true;
            }
            case "config": {
                if (!op(sender)) {
                    send(sender, "&cYou don't have permission to use this command.");
                    return true;
                }
                String a2 = arg(args, 1);
                String a3 = arg(args, 2);
                if (a2 == null) {
                    send(sender, "&rCorrect Usage &c/bliss config <GoldenApples|Pearls|Villagers> <Enable|Disable>");
                    return true;
                }
                Boolean state = a3 == null ? null
                        : ("enable".equalsIgnoreCase(a3) || "on".equalsIgnoreCase(a3) || "true".equalsIgnoreCase(a3))
                        ? Boolean.TRUE
                        : ("disable".equalsIgnoreCase(a3) || "off".equalsIgnoreCase(a3) || "false".equalsIgnoreCase(a3))
                        ? Boolean.FALSE
                        : null;
                switch (a2.toLowerCase(Locale.ROOT)) {
                    case "goldenapples", "goldenapple", "gaps", "gap" -> {
                        if (state == null) {
                            send(sender, "&rCorrect Usage &cEnable/Disable");
                        } else if (state) {
                            Vars.set("Gaps", true);
                            send(sender, "&rGolden Apples have been &aenabled &ron the server");
                        } else {
                            Vars.set("Gaps", false);
                            send(sender, "&rGolden Apples have been &cdisabled &ron the server");
                        }
                    }
                    case "pearls", "pearl" -> {
                        if (state == null) {
                            send(sender, "&rCorrect Usage &cEnable/Disable");
                        } else if (state) {
                            send(sender, "&rEnder Pearls have been &aenabled &ron the server");
                            Vars.set("Pearls", true);
                        } else {
                            send(sender, "&rEnder Pearls have been &cdisabled &ron the server");
                            Vars.set("Pearls", false);
                        }
                    }
                    case "villagers", "villager" -> {
                        if (state == null) {
                            send(sender, "&rCorrect Usage &cEnable/Disable");
                        } else if (state) {
                            send(sender, "&rVillagers have been &aenabled &ron the server");
                            Vars.set("Villagers", true);
                        } else {
                            send(sender, "&rVillagers have been &cdisabled &ron the server");
                            Vars.set("Villagers", false);
                        }
                    }
                    default -> send(sender, "&rCorrect Usage &c/bliss config <GoldenApples|Pearls|Villagers> <Enable|Disable>");
                }
                return true;
            }
            case "pedestal": {
                if (!op(sender)) {
                    send(sender, "&cYou don't have permission to use this command.");
                    return true;
                }
                return pedestal(sender, player, arg(args, 1));
            }
            default:
                send(sender, "&cUnknown subcommand &f" + a1 + "&c. Run &e/bliss help &cfor available commands.");
                return true;
        }
    }

    // ---- /bliss set-curse ------------------------------------------------

    private boolean setCurse(CommandSender sender, Player player, String curse, String targetArg) {
        if (curse == null) {
            send(sender, "<##FFD773>🔮 &cUsage: /bliss set-curse "
                    + "<No-Gem|No-Trader|No-Upgrader|Astra-Curse> [player]");
            return true;
        }
        Player target;
        boolean self = targetArg == null;
        if (self) {
            target = player;
        } else {
            target = Bliss.resolveOnlinePlayer(targetArg);
            if (target == null) {
                send(sender, "<##FFD773>🔮 <##FC8888>Cannot find player &f" + targetArg + "<##FC8888>!");
                return true;
            }
        }
        if (target == null) {
            send(sender, "<##FFD773>🔮 &cSpecify a target player from console.");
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
                BlissGemOps.clearGems(target);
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
            return true;
        }
        send(sender, "<##FFD773>🔮 &cUnknown curse &f" + curse
                + "&c. Use: No-Gem, No-Trader, No-Upgrader, or Astra-Curse");
        return true;
    }

    // ---- /bliss gem ------------------------------------------------------

    private static final List<String> GEM_TYPES = List.of(
            "astra", "fire", "life", "puff", "random", "speed", "strength", "flux", "wealth");

    private boolean blissGem(CommandSender sender, String[] args) {
        String usage = "&cUsage: /bliss gem <player> <type> [tier]";
        String a2 = arg(args, 1);
        String a3 = arg(args, 2);
        String a4 = arg(args, 3);
        if (a2 == null) {
            send(sender, usage);
            return true;
        }

        Player target;
        String type;
        String tierStr;
        // Support shorthand: /bliss gem <type> [tier] when invoked by a player
        if (GEM_TYPES.contains(a2.toLowerCase(Locale.ROOT)) && sender instanceof Player self
                && (a3 == null || !GEM_TYPES.contains(a3.toLowerCase(Locale.ROOT)))) {
            target = self;
            type = a2.toLowerCase(Locale.ROOT);
            tierStr = a3;
        } else {
            target = Bliss.resolveOnlinePlayer(a2);
            if (target == null) {
                send(sender, "<##FFD773>🔮 <##FC8888>Cannot find that player!");
                return true;
            }
            if (a3 == null || !GEM_TYPES.contains(a3.toLowerCase(Locale.ROOT))) {
                send(sender, usage);
                return true;
            }
            type = a3.toLowerCase(Locale.ROOT);
            tierStr = a4;
        }

        int tier = 1;
        if (tierStr != null) {
            try {
                tier = Integer.parseInt(tierStr);
            } catch (NumberFormatException ex) {
                send(sender, "<##FFD773>🔮 <##FC8888>Tier must be 1 or 2");
                return true;
            }
        }
        if (tier != 1 && tier != 2) {
            tier = 1;
        }

        Integer energy = null;
        for (ItemStack it : target.getInventory().getContents()) {
            if (it != null && Bliss.isGem(it)) {
                energy = Bliss.getEnergy(it);
                break;
            }
        }
        if (energy == null) {
            energy = 5;
        }
        if (Boolean.FALSE.equals(Vars.getTemp("-Options::MultipleGems"))) {
            BlissGemOps.clearGems(target);
        }

        String actualType = type;
        int actualEnergy = energy;
        if ("random".equals(type)) {
            String[] pool = {"fire", "puff", "flux", "strength", "speed", "wealth", "life", "astra"};
            actualType = pool[ThreadLocalRandom.current().nextInt(pool.length)];
            actualEnergy = 5;
        }
        ItemStack template = (ItemStack) Vars.getTemp(
                "gem::" + actualType + "::" + tier + "::" + actualEnergy);
        if (template == null) {
            send(sender, "<##FFD773>🔮 <##FC8888>Gem template &f" + actualType + " T" + tier + " &cis not loaded.");
            return true;
        }
        target.getInventory().addItem(template.clone());
        Vars.set("Energy::" + target.getUniqueId(), actualEnergy);
        send(sender, "<##FFD773>🔮 &aGave &e" + target.getName() + " &aa Tier &b" + tier
                + " &f" + actualType + " &agem.");
        return true;
    }

    // ---- /bliss item -----------------------------------------------------

    private boolean blissItem(CommandSender sender, Player player, String[] args) {
        String a2 = arg(args, 1);
        if (a2 == null) {
            send(sender, "&cUsage: /bliss item <type> [player] [quantity]");
            return true;
        }
        String templateKey = com.blissmp.features.events.RevivalFeature.resolveRitualItemKey(a2);
        if (templateKey == null) {
            send(sender, "&cUnknown item &f" + a2
                    + "&c. Valid: energy, repairkit, trader, upgrader, RestorationTomb0-3, remote, gemfragment, RestorationCore");
            return true;
        }

        String a3 = arg(args, 2);
        String a4 = arg(args, 3);
        Player target;
        int quantity = 1;
        if (a3 == null) {
            target = player;
        } else {
            Player resolved = Bliss.resolveOnlinePlayer(a3);
            if (resolved != null) {
                target = resolved;
                if (a4 != null) {
                    try {
                        quantity = Integer.parseInt(a4);
                    } catch (NumberFormatException ex) {
                        send(sender, "<##FFD773>🔮 <##FC8888>Quantity must be an integer between 1 and 64");
                        return true;
                    }
                }
            } else if (a4 == null && player != null) {
                try {
                    quantity = Integer.parseInt(a3);
                    target = player;
                } catch (NumberFormatException ex) {
                    send(sender, "<##FFD773>🔮 <##FC8888>Cannot find player &f" + a3 + "<##FC8888>!");
                    return true;
                }
            } else {
                send(sender, "<##FFD773>🔮 <##FC8888>Cannot find player &f" + a3 + "<##FC8888>!");
                return true;
            }
        }
        if (target == null) {
            send(sender, "&cSpecify a target player from console: /bliss item <type> <player> [quantity]");
            return true;
        }
        if (quantity < 1 || quantity > 64) {
            send(sender, "<##FFD773>🔮 <##FC8888>Quantity must be between 1 and 64");
            return true;
        }

        ItemStack template;
        if ("energy".equals(templateKey)) {
            template = energyBottleTemplate(target);
        } else {
            Object raw = Vars.getTemp(templateKey);
            template = raw instanceof ItemStack it ? it : null;
        }
        if (template == null) {
            send(sender, "<##FFD773>🔮 <##FC8888>Item template &f" + templateKey + " &cis not loaded.");
            return true;
        }
        Bliss.giveStacks(target, template, quantity);
        send(sender, "<##FFD773>🔮 &aGave &f" + quantity + "x &e" + a2 + " &ato &f" + target.getName() + "&a.");
        return true;
    }

    // ---- /bliss progression ---------------------------------------------

    private boolean progression(CommandSender sender, String[] args) {
        String a2 = arg(args, 1);
        if (a2 == null) {
            ProgressionConfig.sendStatus(sender);
            return true;
        }
        String lower = a2.toLowerCase(Locale.ROOT);
        switch (lower) {
            case "reset" -> {
                ProgressionConfig.resetProgression();
                send(sender, "<##FFD773>🔮 &eProgression has been reset.");
            }
            case "status", "info" -> ProgressionConfig.sendStatus(sender);
            case "reload" -> ProgressionConfig.reloadAll(sender);
            case "border" -> ProgressionConfig.handleBorderCommand(sender, args, 2);
            default -> {
                int phase = ProgressionConfig.parsePhaseNumber(lower);
                if (phase < 0) {
                    send(sender, "&cUsage: /bliss progression <1|2|3|4|5|reset|status|border|reload>");
                    return true;
                }
                ProgressionConfig.activatePhase(phase, phase == 1);
            }
        }
        return true;
    }

    // ---- /bliss pedestal -------------------------------------------------

    private boolean pedestal(CommandSender sender, Player player, String a2) {
        if (a2 == null) {
            send(sender, "&cUse activate/deactivate/set/status");
            return true;
        }
        switch (a2.toLowerCase(Locale.ROOT)) {
            case "set" -> {
                if (player == null) {
                    send(sender, "&cOnly players can set the pedestal location.");
                    return true;
                }
                com.blissmp.features.events.RevivalFeature.setPedestal(player);
            }
            case "activate" -> com.blissmp.features.events.RevivalFeature
                    .activatePedestal(sender, true);
            case "deactivate" -> com.blissmp.features.events.RevivalFeature
                    .deactivatePedestal(sender);
            case "status" -> com.blissmp.features.events.RevivalFeature
                    .sendPedestalStatus(sender);
            default -> send(sender, "&cUse activate/deactivate/set/status");
        }
        return true;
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
        if (!op(sender)) {
            send(sender, "&cYou don't have permission to use this command.");
            return true;
        }
        String a1 = arg(args, 0);
        if (a1 == null) {
            send(sender, "&cUsage: /set-tier <1|2> [player] &7or &c/set-tier <player> <1|2>");
            return true;
        }
        String a2 = arg(args, 1);
        Integer tier = null;
        Player target = null;
        try {
            tier = Integer.parseInt(a1);
            target = a2 != null ? Bliss.resolveOnlinePlayer(a2)
                    : (sender instanceof Player p ? p : null);
            if (a2 != null && target == null) {
                send(sender, "<##FFD773>🔮 <##FC8888>Cannot find player &f" + a2 + "<##FC8888>!");
                return true;
            }
        } catch (NumberFormatException ignored) {
            // Try /set-tier <player> <1|2>
            target = Bliss.resolveOnlinePlayer(a1);
            if (target == null) {
                send(sender, "&cUsage: /set-tier <1|2> [player] &7or &c/set-tier <player> <1|2>");
                return true;
            }
            if (a2 == null) {
                send(sender, "&cUsage: /set-tier <player> <1|2>");
                return true;
            }
            try {
                tier = Integer.parseInt(a2);
            } catch (NumberFormatException ex) {
                send(sender, "<##FFD773>🔮 <##FC8888>Tier must be 1 or 2.");
                return true;
            }
        }
        if (target == null) {
            send(sender, "&cSpecify a target player from console.");
            return true;
        }
        if (tier != 1 && tier != 2) {
            send(sender, "<##FFD773>🔮 <##FC8888>Tier must be 1 or 2.");
            return true;
        }
        Bliss.setTier(target, tier);
        send(sender, "<##FFD773>🔮 &aSet &e" + target.getName() + "&a's gem tier to &b" + tier + "&a.");
        return true;
    }

    private boolean addEnergy(CommandSender sender, String[] args) {
        if (!op(sender)) {
            send(sender, "&cYou don't have permission to use this command.");
            return true;
        }
        String a1 = arg(args, 0);
        String a2 = arg(args, 1);
        if (a1 == null) {
            send(sender, "&cUsage: /addenergy <player> <amount>");
            return true;
        }
        Player target;
        String amountStr;
        if (a2 == null && sender instanceof Player self) {
            target = self;
            amountStr = a1;
        } else {
            target = Bliss.resolveOnlinePlayer(a1);
            amountStr = a2;
        }
        if (target == null) {
            send(sender, "<##FFD773>🔮 <##FC8888>Cannot find player &f" + a1 + "<##FC8888>!");
            return true;
        }
        if (amountStr == null) {
            send(sender, "&cUsage: /addenergy <player> <amount>");
            return true;
        }
        try {
            double delta = Double.parseDouble(amountStr);
            Bliss.addEnergy(target, delta);
            send(sender, "<##FFD773>🔮 &aUpdated &e" + target.getName()
                    + "&a's gem energy to &b" + Bliss.currentEnergy(target) + "&a.");
        } catch (NumberFormatException ex) {
            send(sender, "<##FFD773>🔮 <##FC8888>Amount must be a valid number.");
        }
        return true;
    }

    private boolean withdrawCommand(CommandSender sender, String[] args) {
        Player player = sender instanceof Player p ? p : null;
        if (player == null) {
            send(sender, "&cOnly players can withdraw energy.");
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
        String a1 = arg(args, 0);
        if (a1 == null) {
            send(player, "&cUsage: /withdraw <amount>");
            return true;
        }
        int amount;
        try {
            amount = Integer.parseInt(a1);
        } catch (NumberFormatException ex) {
            send(player, "&cAmount must be a positive whole number.");
            return true;
        }
        if (amount <= 0) {
            send(player, "&cAmount must be a positive whole number.");
            return true;
        }
        boolean foundGem = false;
        for (ItemStack it : player.getInventory().getContents()) {
            if (it == null || !Bliss.isGem(it)) {
                continue;
            }
            foundGem = true;
            Integer energy = Bliss.getEnergy(it);
            if (energy == null) {
                continue;
            }
            int num = energy - amount;
            if (num < 1) {
                send(player, "&cYou Are Not &b&lOverflowing");
            } else {
                Bliss.setEnergy(player, num);
                Vars.set("Energy::" + player.getUniqueId(), num);
                ItemStack template = energyBottleTemplate(player);
                Bliss.giveStacks(player, template, amount);
                send(player, "<##FFD773>🔮 Bottled &f&l" + amount + " <##96FFD9>ᴇɴᴇʀɢʏ");
                return true;
            }
        }
        if (!foundGem) {
            send(player, "&cYou do not have a gem in your inventory.");
        }
        return true;
    }

    private static ItemStack energyBottleTemplate(Player player) {
        Object perPlayer = Vars.getTemp("energyitem::" + player.getUniqueId() + "::60");
        if (perPlayer instanceof ItemStack item) {
            return item;
        }
        Object fallback = Vars.getTemp("energyitem::none::60");
        if (fallback instanceof ItemStack item) {
            return item;
        }
        return EnergyBottleFeature.createEnergyBottle(player.getName(), 60);
    }

    private boolean setEnergyCommand(CommandSender sender, String[] args) {
        if (!op(sender)) {
            send(sender, "&cYou don't have permission to use this command.");
            return true;
        }
        String a1 = arg(args, 0);
        String a2 = arg(args, 1);
        if (a1 == null) {
            send(sender, "&cUsage: /set-energy <player> <0-10>");
            return true;
        }
        Player target;
        String amountStr;
        if (a2 == null && sender instanceof Player self) {
            target = self;
            amountStr = a1;
        } else {
            target = Bliss.resolveOnlinePlayer(a1);
            amountStr = a2;
        }
        if (target == null) {
            send(sender, "<##FFD773>🔮 <##FC8888>Cannot find player &f" + a1 + "<##FC8888>!");
            return true;
        }
        if (amountStr == null) {
            send(sender, "&cUsage: /set-energy <player> <0-10>");
            return true;
        }
        try {
            int val = Math.max(0, Math.min(Bliss.MAX_ENERGY, Integer.parseInt(amountStr)));
            Bliss.setEnergy(target, val);
            send(sender, "<##FFD773>🔮 &aSet &e" + target.getName() + "&a's gem energy to &b" + val + "&a.");
        } catch (NumberFormatException ex) {
            send(sender, "<##FFD773>🔮 <##FC8888>Energy must be a number between 0 and 10.");
        }
        return true;
    }

    private boolean cooldownCommand(CommandSender sender, String[] args) {
        if (!op(sender)) {
            send(sender, "&cYou don't have permission to use this command.");
            return true;
        }
        String a1 = arg(args, 0);
        if (a1 != null) {
            Player target = Bliss.resolveOnlinePlayer(a1);
            if (target == null) {
                send(sender, "<##FFD773>🔮 <##FC8888>Cannot find player &f" + a1 + "<##FC8888>!");
                return true;
            }
            Bliss.resetCooldown(target);
            Vars.deleteTemp("-trading::" + target.getUniqueId());
            send(sender, "<##FFD773>🔮 <##B8FFFB>Cooldowns have been reset for "
                    + "<##FFD773>" + target.getName() + "<##B8FFFB>!");
            if (!(sender instanceof Player self && target.getUniqueId().equals(self.getUniqueId()))) {
                send(target, "<##FFD773>🔮 <##B8FFFB>Your cooldowns have been reset!");
            }
        } else if (sender instanceof Player self) {
            Bliss.resetCooldown(self);
            Vars.deleteTemp("-trading::" + self.getUniqueId());
            send(self, "<##FFD773>🔮 <##B8FFFB>Your cooldowns have been reset!");
        } else {
            send(sender, "&cUsage: /cooldown <player>");
        }
        return true;
    }

    // ------------------------------------------------------------------
    // /trust
    // ------------------------------------------------------------------

    private boolean trustCommand(CommandSender sender, String[] args) {
        Player player = sender instanceof Player p ? p : null;
        if (player == null) {
            send(sender, "&cOnly players can use /trust.");
            return true;
        }
        String a1 = arg(args, 0);
        String a2 = arg(args, 1);
        if ("list".equalsIgnoreCase(a1)) {
            int slot = 0;
            Inventory gui = Bukkit.createInventory(null, 27,
                    Text.mm("<##FFE4AB>ᴛʀᴜsᴛᴇᴅ ᴘʟᴀʏᴇʀs"));
            OPEN_TRUSTED_GUIS.add(gui);
            for (Object o : tempTrustedList(player)) {
                if (slot >= 27) {
                    break;
                }
                String stored = String.valueOf(o);
                OfflineEntry entry = offlineProfile(stored);
                ItemStack head = new ItemStack(Material.PLAYER_HEAD);
                SkullMeta meta = (SkullMeta) head.getItemMeta();
                if (meta != null) {
                    if (entry.profile() != null) {
                        meta.setPlayerProfile(entry.profile());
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
            send(player, "<##FFD773>🔮 &cUsage: /trust <add|remove|list> [player]");
            return true;
        }
        if ("add".equalsIgnoreCase(a1)) {
            if (a2.equalsIgnoreCase(player.getName())) {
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
                Vars.set("Trusted::" + player.getUniqueId() + "::*", new ArrayList<>(list));
                send(player, "<##FFD773>🔮 &aTrusted <##B8FFFB>" + a2);
            }
            return true;
        }
        if ("remove".equalsIgnoreCase(a1)) {
            if (a2.equalsIgnoreCase(player.getName())) {
                send(player, "<##FFD773>🔮 <##FC8888>You cannot untrust yourself!");
                return true;
            }
            UUID argUuid = offlineUuid(a2);
            List<Object> list = tempTrustedList(player);
            if (list.stream().anyMatch(v -> String.valueOf(v).equals(argUuid.toString()))) {
                send(player, "<##FFD773>🔮 &cUntrusted <##B8FFFB>" + a2);
                list.removeIf(v -> String.valueOf(v).equals(argUuid.toString()));
                Vars.setTemp("-Trusted::" + player.getUniqueId() + "::*", list);
                Vars.set("Trusted::" + player.getUniqueId() + "::*", new ArrayList<>(list));
            } else {
                send(player, "<##FFD773>🔮 <##B8FFFB>" + a2 + " &cis not on your trusted list.");
            }
            return true;
        }
        send(player, "<##FFD773>🔮 &cUsage: /trust <add|remove|list> [player]");
        return true;
    }

    record OfflineEntry(PlayerProfile profile, String displayName) {
    }

    private static OfflineEntry offlineProfile(String stored) {
        try {
            UUID id = UUID.fromString(stored);
            Player online = Bukkit.getPlayer(id);
            String resolvedName = online != null ? online.getName()
                    : Bukkit.getOfflinePlayer(id).getName();
            String display = resolvedName != null && !resolvedName.isEmpty() ? resolvedName : stored;
            PlayerProfile profile = Bukkit.createProfile(id, resolvedName);
            return new OfflineEntry(profile, display);
        } catch (IllegalArgumentException ignored) {
            UUID id = offlineUuid(stored);
            PlayerProfile profile = Bukkit.createProfile(id, stored);
            return new OfflineEntry(profile, stored);
        }
    }

    static UUID offlineUuid(String name) {
        Player exact = Bliss.resolveOnlinePlayer(name);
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
