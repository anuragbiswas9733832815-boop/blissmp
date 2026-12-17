package com.blissmp.features.events;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.commands.CommandManager;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Conversion of {@code Events and Lore/honoured_one.sk} — the
 * {@code /Honoured-One Set|Remove|Check|Trial Start|Stop} command and its tab
 * completion.
 *
 * <p>Faithful quirks: {@code Set/Remove/Trial} gate on the bare
 * {@code player has permission "op"} condition (ported as a guard on the rest
 * of the branch); the trial countdown is a global {@code {timer.remaining}}
 * (2 hours) decremented by 0.05s every tick while {@code {honoured.timer}}
 * stays true, with the action bar only shown while more than an hour remains
 * and only when the executor's hands hold no gem ({@code busyHand}); and a
 * second {@code Trial Start} spawns a second countdown loop racing the first,
 * exactly as two Skript {@code while} loops would. {@code busyHand} /
 * {@code isAnyGem} are re-implemented here from {@code energy_games.sk}
 * (not yet converted) using {@link Bliss}.</p>
 */
public final class HonouredOneFeature implements Feature {

    private BlissMP plugin;
    private org.bukkit.scheduler.BukkitTask countdownTask;

    @Override
    public String name() {
        return "Events and Lore/honoured_one.sk";
    }

    @Override
    public void enable(BlissMP plugin) {
        this.plugin = plugin;
        plugin.getCommands().register(new HonouredOneCommand(), "honoured-one");
    }

    @Override
    public void disable() {
        if (countdownTask != null && !countdownTask.isCancelled()) {
            countdownTask.cancel();
            countdownTask = null;
        }
    }

    // ------------------------------------------------------------------
    // helpers (from energy_games.sk: isAnyGem / busyHand)
    // ------------------------------------------------------------------

    private static boolean isAnyGem(ItemStack i) {
        return Bliss.isGem(i) || Bliss.isGoldGem(i) || Bliss.isMythical(i);
    }

    private static boolean busyHand(Player p) {
        return isAnyGem(p.getInventory().getItemInMainHand())
                || isAnyGem(p.getInventory().getItemInOffHand());
    }

    private static void sendAll(String legacy) {
        var component = Text.mm(legacy);
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.sendMessage(component);
        }
    }

    private static double remaining() {
        Object v = Vars.get("timer.remaining");
        return v instanceof Number n ? n.doubleValue() : 0.0;
    }

    // ------------------------------------------------------------------
    // command
    // ------------------------------------------------------------------

    private final class HonouredOneCommand implements CommandManager.CommandHandler {

        @Override
        public boolean execute(org.bukkit.command.CommandSender sender, String label,
                               String[] args) {
            String sub = args.length > 0 ? args[0] : null;
            if (sub == null) {
                Text.send(sender, "&cIncorrect Argument");
                return true;
            }

            if (sub.equalsIgnoreCase("Set")) {
                if (!Bliss.isOpOrAdmin(sender)) {
                    Text.send(sender, "&cOnly operators can use this command.");
                    return true;
                }
                if (args.length < 2) {
                    Text.send(sender, "&cUsage: /Honoured-One Set <player>");
                } else {
                    Player target = Bliss.resolveOnlinePlayer(args[1]);
                    if (target == null) {
                        Text.send(sender, "&cPlayer &f" + args[1] + " &cis not online.");
                    } else {
                        Vars.set("HonouredOne::" + target.getUniqueId(), Boolean.TRUE);
                        Text.send(sender, "&e&lHonoured One &fhas been set to &e&l" + target.getName());
                    }
                }
            } else if (sub.equalsIgnoreCase("Remove")) {
                if (!Bliss.isOpOrAdmin(sender)) {
                    Text.send(sender, "&cOnly operators can use this command.");
                    return true;
                }
                if (args.length < 2) {
                    Text.send(sender, "&cUsage: /Honoured-One Remove <player>");
                } else {
                    Player target = Bliss.resolveOnlinePlayer(args[1]);
                    if (target == null) {
                        Text.send(sender, "&cPlayer &f" + args[1] + " &cis not online.");
                    } else {
                        Vars.delete("HonouredOne::" + target.getUniqueId());
                        Text.send(sender, "&e&lHonoured One &fhas been removed from &e&l" + target.getName());
                    }
                }
            } else if (sub.equalsIgnoreCase("Check")) {
                boolean any = false;
                for (Player loop : Bukkit.getOnlinePlayers()) {
                    if (Boolean.TRUE.equals(
                            Vars.get("HonouredOne::" + loop.getUniqueId()))) {
                        Text.send(sender,
                                "&e&l" + loop.getName() + " &fis the &e&lHonoured One");
                        any = true;
                    }
                }
                if (!any) {
                    Text.send(sender, "&7No online player is currently the &eHonoured One&7.");
                }
            } else if (sub.equalsIgnoreCase("Trial")) {
                if (!Bliss.isOpOrAdmin(sender)) {
                    Text.send(sender, "&cOnly operators can use this command.");
                    return true;
                }
                if (args.length < 2) {
                    Text.send(sender, "&cUsage: /Honoured-One Trial <Start|Stop>");
                } else if (args[1].equalsIgnoreCase("Start")) {
                    sendAll("&e&lHonoured One &fTrial has started!");
                    Vars.set("honoured.timer", Boolean.TRUE);
                    Vars.set("timer.remaining", 7200.0); // 2 hours
                    startCountdown(sender);
                } else if (args[1].equalsIgnoreCase("Stop")) {
                    sendAll("&e&lHonoured One &fTrial has stopped!");
                    Vars.set("honoured.timer", Boolean.FALSE);
                    if (countdownTask != null && !countdownTask.isCancelled()) {
                        countdownTask.cancel();
                        countdownTask = null;
                    }
                } else {
                    Text.send(sender, "&cUsage: /Honoured-One Trial <Start|Stop>");
                }
            } else {
                Text.send(sender, "&cUsage: /Honoured-One <Set|Remove|Check|Trial> [args]");
            }
            return true;
        }

        /** The Skript {@code while {honoured.timer} is true} loop, one tick per pass. */
        private void startCountdown(org.bukkit.command.CommandSender executor) {
            if (countdownTask != null && !countdownTask.isCancelled()) {
                countdownTask.cancel();
            }
            countdownTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
                if (!Boolean.TRUE.equals(Vars.get("honoured.timer"))) {
                    if (countdownTask != null) {
                        countdownTask.cancel();
                        countdownTask = null;
                    }
                    return;
                }
                double remaining = remaining();
                if (remaining <= 0.0) {
                    Vars.set("honoured.timer", Boolean.FALSE);
                    if (countdownTask != null) {
                        countdownTask.cancel();
                        countdownTask = null;
                    }
                    return;
                }
                long secondsLeft = (long) Math.ceil(remaining); // rounded up (x / 1 second)
                long hours = secondsLeft / 3600;
                long minutes = (secondsLeft % 3600) / 60;
                long seconds = secondsLeft % 60;
                if (hours > 0 && executor instanceof Player p && !busyHand(p)) {
                    String bar = "&e&l" + hours + "h " + minutes + "m " + seconds + "s";
                    var component = Text.mm(bar);
                    for (Player all : Bukkit.getOnlinePlayers()) {
                        all.sendActionBar(component);
                    }
                }
                Vars.set("timer.remaining", remaining - 0.05);
            }, 0L, 1L);
        }

        @Override
        public List<String> tabComplete(org.bukkit.command.CommandSender sender,
                                        String label, String[] args) {
            if (args.length <= 1) {
                return CommandManager.filter(Bliss.isOpOrAdmin(sender)
                        ? List.of("Set", "Remove", "Check", "Trial")
                        : List.of("Check"), args.length == 1 ? args[0] : "");
            }
            if (args.length == 2 && args[0] != null) {
                return switch (args[0].toLowerCase(Locale.ROOT)) {
                    case "set", "remove" -> {
                        List<String> names = new ArrayList<>();
                        for (Player p : Bukkit.getOnlinePlayers()) {
                            names.add(p.getName());
                        }
                        yield names;
                    }
                    case "trial" -> List.of("Start", "Stop");
                    default -> List.of();
                };
            }
            return List.of();
        }
    }
}
