package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import com.blissmp.commands.CommandManager;
import com.blissmp.utils.Text;
import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Administrative controls; starts use the same checked ingredients as player rituals. */
final class GoldRitualCommands implements CommandManager.CommandHandler {
    private final GoldRitualWheelPreview wheel;
    private final GoldRitualDrops drops;
    GoldRitualCommands(BlissMP plugin, GoldRitualWheelPreview wheel, GoldRitualDrops drops) {
        this.wheel = wheel; this.drops = drops;
        plugin.getCommands().register(this, "goldritual", "goldgem_ritual:goldritual");
    }
    @Override public boolean execute(CommandSender sender, String label, String[] args) {
        if (!sender.hasPermission("ritual.admin")) { Text.send(sender, "&cYou do not have permission."); return true; }
        if (args.length > 0 && (args[0].equalsIgnoreCase("review") || args[0].equalsIgnoreCase("clear"))) {
            review(sender, label, args);
            return true;
        }
        if (args.length != 1) { usage(sender, label); return true; }
        GoldRitualCommandRules.Action action = GoldRitualCommandRules.parse(args[0]);
        if (action == GoldRitualCommandRules.Action.INVALID) { usage(sender, label); return true; }
        if (action == GoldRitualCommandRules.Action.STOP) {
            int assemblies = drops.stopAll();
            int rituals = wheel.stopAll();
            Text.send(sender, "&6Stopped " + rituals + " Gold ritual(s) and " + assemblies + " fragment check(s)/assemblies.");
            return true;
        }
        if (!(sender instanceof Player player)) { Text.send(sender, "&cOnly players can use that subcommand."); return true; }
        switch (action) {
            case START -> {
                if (!drops.state(player.getUniqueId()).equals("none")) Text.send(player, "&cStop your pending drop assembly first.");
                else wheel.startFromCommand(player);
            }
            case DROP -> {
                Vector direction = player.getLocation().getDirection().setY(0);
                if (direction.lengthSquared() < .001) direction = new Vector(0, 0, 1);
                else direction.normalize();
                Location center = player.getLocation().add(direction.multiply(2.5));
                if (!drops.check(player, center)) Text.send(player, "&cCould not begin assembly: seven available dropped fragments are required nearby, with no active session.");
            }
            case DROPSTOP -> Text.send(player, drops.cancelPending(player.getUniqueId())
                    ? "&6Your fragment assembly/check was stopped; no items were consumed."
                    : "&eNo fragment assembly or check is running.");
            case STATUS -> Text.send(player, "&6Gold ritual: &f" + wheel.state(player.getUniqueId())
                    + "&6; drop: &f" + drops.state(player.getUniqueId()) + "&6.");
            default -> usage(sender, label);
        }
        return true;
    }
    private void review(CommandSender sender, String label, String[] args) {
        GoldRitualClaims claims = wheel.claims();
        boolean clearing = args[0].equalsIgnoreCase("clear");
        if (!clearing && args.length == 1) {
            var ids = claims.ids();
            Text.send(sender, "&6Unresolved Gold ritual claims: &f" + ids.size());
            ids.stream().limit(40).forEach(id -> Text.send(sender, "&7- &f" + id));
            if (ids.size() > 40) Text.send(sender, "&7Only the first 40 are shown.");
            Text.send(sender, "&7Use /" + label + " review <uuid> for details.");
            return;
        }
        if ((!clearing && args.length != 2) || (clearing && (args.length != 3 || !args[2].equalsIgnoreCase("confirm")))) {
            Text.send(sender, "&cUsage: /" + label + " review [uuid] | clear <uuid> confirm");
            return;
        }
        UUID id;
        try { id = UUID.fromString(args[1]); }
        catch (IllegalArgumentException ex) { Text.send(sender, "&cInvalid UUID."); return; }
        try {
            if (!claims.blocked(id)) { Text.send(sender, "&cNo unresolved claim for that UUID."); return; }
            if (!clearing) {
                String detail = claims.detail(id);
                Text.send(sender, "&eUnresolved Gold ritual for &f" + id + "&e: &f" + (detail == null ? "memory-only; details unavailable" : detail));
                Text.send(sender, "&cIsolate the area and inspect inventory, saved data and nearby drops before /" + label + " clear " + id + " confirm. Clearing does not restore or grant items.");
            } else if (claims.clearReviewed(id)) {
                Text.send(sender, "&eClaim cleared. No items were restored or granted; the player may retry.");
            } else Text.send(sender, "&cClaim could not be cleared; inspect the log and retry.");
        } catch (RuntimeException ex) {
            Text.send(sender, "&cClaim review failed; check the server log.");
            org.bukkit.Bukkit.getLogger().warning("Gold ritual claim review failed for " + id + ": " + ex);
        }
    }
    private static void usage(CommandSender sender, String label) {
        Text.send(sender, "&eUsage: /" + label + " <start|drop|dropstop|stop|end|status|review|clear>");
    }
    @Override public List<String> tabComplete(CommandSender sender, String label, String[] args) {
        if (!sender.hasPermission("ritual.admin")) return List.of();
        if (args.length == 1) return CommandManager.filter(List.of("start", "drop", "dropstop", "stop", "end", "status", "review", "clear"), args[0]);
        String action = args[0].toLowerCase(Locale.ROOT);
        if (args.length == 2 && (action.equals("review") || action.equals("clear")))
            return CommandManager.filter(List.copyOf(wheel.claims().ids()), args[1]);
        if (args.length == 3 && action.equals("clear")) return CommandManager.filter(List.of("confirm"), args[2]);
        return List.of();
    }
}
