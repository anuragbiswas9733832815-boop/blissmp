package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import com.blissmp.commands.CommandManager;
import com.blissmp.utils.Text;
import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import java.util.List;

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
    private static void usage(CommandSender sender, String label) {
        Text.send(sender, "&eUsage: /" + label + " <start|drop|dropstop|stop|end|status>");
    }
    @Override public List<String> tabComplete(CommandSender sender, String label, String[] args) {
        return sender.hasPermission("ritual.admin") && args.length == 1
                ? CommandManager.filter(List.of("start", "drop", "dropstop", "stop", "end", "status"), args[0]) : List.of();
    }
}
