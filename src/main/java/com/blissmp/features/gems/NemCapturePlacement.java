package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Text;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/** Conservative in-memory claim around the source's two-block-front mob placement. */
final class NemCapturePlacement {
    private final BlissMP plugin;
    private final Set<UUID> busy = new HashSet<>();
    private final Set<UUID> review = new HashSet<>();
    NemCapturePlacement(BlissMP plugin) { this.plugin = plugin; }

    boolean command(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("This command requires a player.");
            return true;
        }
        if (args.length > 0 && args[0].equalsIgnoreCase("review")) {
            if (args.length > 2 || (args.length == 2 && !player.isOp())) return usage(player);
            Player subject = args.length == 2 ? Bukkit.getPlayerExact(args[1]) : player;
            if (subject == null) { Text.send(player, "&cPlayer must be online."); return true; }
            Text.send(player, review.contains(subject.getUniqueId())
                    ? "&cCapture placement needs operator review; inspect the area and capture records before clearing."
                    : "&aNo unresolved capture placement is tracked this session.");
            return true;
        }
        if (args.length > 0 && args[0].equalsIgnoreCase("clear")) {
            if (!player.isOp()) { Text.send(player, "&cOnly operators may clear review locks."); return true; }
            Player subject;
            if (args.length == 2 && args[1].equalsIgnoreCase("confirm")) subject = player;
            else if (args.length == 3 && args[2].equalsIgnoreCase("confirm")) subject = Bukkit.getPlayerExact(args[1]);
            else return usage(player);
            if (subject == null) { Text.send(player, "&cPlayer must be online."); return true; }
            if (busy.contains(subject.getUniqueId())) { Text.send(player, "&cA placement is still in progress."); return true; }
            boolean removed = review.remove(subject.getUniqueId());
            plugin.getLogger().warning("Nem capture review " + (removed ? "cleared" : "not present")
                    + " by " + player.getUniqueId() + " for " + subject.getUniqueId());
            Text.send(player, removed ? "&eReview lock cleared; no capture records or entities were changed." : "&eNo review lock was present.");
            return true;
        }
        if (args.length != 0) return usage(player);
        UUID id = player.getUniqueId();
        if (!Boolean.TRUE.equals(Vars.get("AstraNemGem::" + id))) {
            Text.send(player, "<##A01FFF>🔮 <##B8FFFB>Run /nemgem first."); return true;
        }
        if (review.contains(id)) { Text.send(player, "&cCapture placement is locked for operator review."); return true; }
        if (!busy.add(id)) { Text.send(player, "&cCapture placement is already in progress."); return true; }
        try { place(player); }
        catch (RuntimeException ex) {
            plugin.getLogger().warning("Nem capture preparation failed for " + id + ": " + ex);
            Text.send(player, "&cCapture placement could not be prepared; nothing was intentionally consumed.");
        } finally { busy.remove(id); }
        return true;
    }

    private void place(Player player) {
        String prefix = "-mobkills::" + player.getName() + "::";
        Object first = Vars.getTemp(prefix + "1"), second = Vars.getTemp(prefix + "2");
        int slot = NemCaptureRules.slot(first, second);
        if (slot == 0) { Text.send(player, "&eNo captured mob is available."); return; }
        Object saved = slot == 2 ? second : first;
        if (!(saved instanceof String name)) { Text.send(player, "&cThe selected capture is invalid and was retained."); return; }
        EntityType type;
        try { type = EntityType.valueOf(name.toUpperCase(Locale.ROOT)); }
        catch (IllegalArgumentException ex) { Text.send(player, "&cThe selected capture type is unknown and was retained."); return; }
        if (!type.isAlive() || !type.isSpawnable()) { Text.send(player, "&cThat capture type cannot be spawned; it was retained."); return; }
        Location front = player.getEyeLocation().add(player.getEyeLocation().getDirection().multiply(2));
        if (!safe(front)) { Text.send(player, "&cNo confirmed safe space two blocks ahead; capture retained."); return; }
        Entity spawned;
        try { spawned = front.getWorld().spawnEntity(front, type); }
        catch (RuntimeException ex) { uncertain(player, name, "spawn outcome unknown", ex); return; }
        try {
            if (spawned == null || !NemCaptureRules.entity(type.isAlive(), type.isSpawnable(), spawned.isValid(),
                    spawned.isDead(), spawned.getType() == type)) {
                uncertain(player, name, "spawn could not be confirmed", null); return;
            }
            String selected = prefix + slot;
            if (!name.equals(Vars.getTemp(selected))) {
                uncertain(player, name, "capture changed while the entity spawned", null); return;
            }
            Vars.deleteTemp(selected);
            if (Vars.getTemp(selected) != null) {
                uncertain(player, name, "capture removal could not be confirmed", null); return;
            }
            try { Vars.setTemp("-AstraSpawning::" + spawned.getUniqueId(), 3); }
            catch (RuntimeException ex) { plugin.getLogger().warning("Spawned Nem capture marker failed for " + spawned.getUniqueId() + ": " + ex); }
        } catch (RuntimeException ex) { uncertain(player, name, "post-spawn state could not be confirmed", ex); }
    }

    private static boolean safe(Location at) {
        World world = at.getWorld();
        if (world == null || !Double.isFinite(at.getX()) || !Double.isFinite(at.getY()) || !Double.isFinite(at.getZ())) return false;
        boolean loaded = world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4);
        boolean height = at.getBlockY() > world.getMinHeight() && at.getBlockY() + 1 < world.getMaxHeight();
        if (!loaded || !height || !world.getWorldBorder().isInside(at)) return false;
        Block feet = at.getBlock(), head = feet.getRelative(0, 1, 0), floor = feet.getRelative(0, -1, 0);
        return NemCaptureRules.location(true, true, true, floor.getType().isSolid(), feet.isPassable(), head.isPassable(),
                feet.isLiquid() || head.isLiquid() || floor.isLiquid());
    }

    private void uncertain(Player player, String name, String message, RuntimeException ex) {
        review.add(player.getUniqueId());
        plugin.getLogger().warning("Nem capture for " + player.getUniqueId() + " type " + name + ": " + message
                + "; inspect entity and capture state before clearing review" + (ex == null ? "" : ": " + ex));
        try { Text.send(player, "&cCapture placement is uncertain. Ask an operator to inspect the area and records before retrying."); }
        catch (RuntimeException ignored) { }
    }
    private boolean usage(Player player) {
        Text.send(player, "&eUse /astra:captureplace, review [player], or clear [player] confirm (operator).");
        return true;
    }
}
