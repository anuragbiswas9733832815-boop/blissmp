package com.blissmp.features.dev;

import com.blissmp.managers.Vars;
import com.blissmp.utils.Text;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;


/** Explicit, non-destructive Golden Dream world management; bots are not implemented. */
final class GoldenDreamWorld {
    private static final String NAME = "bliss_goldendream";
    private static final String BACK = "gd::back::";
    private GoldenDreamWorld() { }

    static World world() {
        World byName = Bukkit.getWorld(NAME);
        if (byName != null) return byName;
        for (World world : Bukkit.getWorlds()) if (world.getKey().toString().equals("bliss:goldendream")) return world;
        return null;
    }

    static void command(CommandSender sender, String[] args) {
        var action = GoldenDreamWorldRules.action(args);
        if (action == GoldenDreamWorldRules.Action.INVALID) { usage(sender); return; }
        if (action == GoldenDreamWorldRules.Action.CREATE || action == GoldenDreamWorldRules.Action.STATUS) {
            World world = world();
            if (action == GoldenDreamWorldRules.Action.STATUS) {
                Text.send(sender, "&6Golden Dream world: &f" + (world == null ? "not loaded" : world.getName()));
                return;
            }
            if (world != null) { Text.send(sender, "&eGolden Dream world is already loaded: " + world.getName()); return; }
            try {
                world = Bukkit.createWorld(new WorldCreator(NAME).environment(World.Environment.NORMAL));
                Text.send(sender, world == null ? "&cCould not load Golden Dream; check the server log."
                        : "&aGolden Dream world loaded: " + world.getName() + ". Existing blocks were not edited by BlissMP.");
            } catch (RuntimeException ex) {
                Bukkit.getLogger().warning("[BlissMP] Golden Dream world load failed: " + ex);
                Text.send(sender, "&cCould not load Golden Dream; check the server log.");
            }
            return;
        }
        Player target = args.length == 4 ? Bukkit.getPlayerExact(args[3]) : sender instanceof Player p ? p : null;
        if (target == null || !target.isOnline()) { Text.send(sender, "&cSpecify an online player."); return; }
        World world = world();
        if (action == GoldenDreamWorldRules.Action.TP) {
            if (world == null) { Text.send(sender, "&cGolden Dream is not loaded. Use /blissdev goldendream world create first."); return; }
            Location spawn = world.getSpawnLocation();
            if (!safe(spawn)) { Text.send(sender, "&cGolden Dream spawn has no checked safe footing. Set a safe world spawn first."); return; }
            Location before = target.getLocation().clone();
            if (target.teleport(spawn) && arrived(target, spawn)) {
                if (!world.equals(before.getWorld())) Vars.set(BACK + target.getUniqueId(), before);
                Text.send(sender, "&aTeleported " + target.getName() + " to Golden Dream.");
            } else Text.send(sender, "&cTeleport was cancelled or redirected; return location was not changed.");
            return;
        }
        Location back = Vars.getLocation(BACK + target.getUniqueId());
        if (!safe(back)) { Text.send(sender, "&cNo safe saved return location is available for " + target.getName() + "."); return; }
        if (target.teleport(back) && arrived(target, back)) {
            Vars.delete(BACK + target.getUniqueId());
            Text.send(sender, "&aReturned " + target.getName() + " from Golden Dream.");
        } else Text.send(sender, "&cReturn teleport was cancelled or redirected; the return location was retained.");
    }

    private static void usage(CommandSender sender) {
        Text.send(sender, "&6/blissdev goldendream world <create|status|tp|leave> [player]");
        Text.send(sender, "&7Golden Dream bots are not ported.");
    }
    private static boolean arrived(Player p, Location dest) {
        Location actual = p.getLocation();
        return actual.getWorld() != null && actual.getWorld().equals(dest.getWorld()) && actual.distanceSquared(dest) <= .25;
    }
    private static boolean safe(Location loc) {
        if (loc == null || loc.getWorld() == null) return false;
        World w = loc.getWorld();
        if (loc.getBlockY() <= w.getMinHeight() || loc.getBlockY() + 1 >= w.getMaxHeight()
                || !w.getWorldBorder().isInside(loc)) return false;
        return loc.getBlock().isPassable() && loc.clone().add(0, 1, 0).getBlock().isPassable()
                && loc.clone().subtract(0, 1, 0).getBlock().getType().isSolid();
    }
}
