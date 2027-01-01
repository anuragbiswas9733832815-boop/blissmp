package com.blissmp.features.gems.astra;

import com.blissmp.BlissMP;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Text;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/** In-memory claims for ordinary Astra's clicked-block soul summon. */
final class AstraCapturePlacement {
    private static final int MAX_CLAIMS = 512;
    private final BlissMP plugin;
    private final Set<UUID> busy = new HashSet<>();
    private final Set<UUID> review = new HashSet<>();

    AstraCapturePlacement(BlissMP plugin) { this.plugin = plugin; }

    void place(Player player, Block clicked) {
        UUID id = player.getUniqueId();
        if (review.contains(id)) { Text.send(player, "&cAstra summon needs operator review before retrying."); return; }
        if (busy.contains(id)) return;
        if (busy.size() + review.size() >= MAX_CLAIMS) {
            Text.send(player, "&cAstra summon is temporarily unavailable; capture retained."); return;
        }
        busy.add(id);
        try { spawn(player, clicked); }
        catch (RuntimeException ex) {
            plugin.getLogger().warning("Astra capture preparation failed for " + id + ": " + ex);
        } finally { busy.remove(id); }
    }

    private void spawn(Player player, Block clicked) {
        String prefix = "-mobkills::" + player.getName() + "::";
        Object first = Vars.getTemp(prefix + "1"), second = Vars.getTemp(prefix + "2");
        int slot = AstraCaptureRules.slot(first, second);
        if (slot == 0) return;
        Object saved = slot == 2 ? second : first;
        if (!(saved instanceof String name)) { Text.send(player, "&cInvalid capture retained."); return; }
        EntityType type;
        try { type = EntityType.valueOf(name.trim().toUpperCase(Locale.ROOT).replace(' ', '_')); }
        catch (IllegalArgumentException ex) { Text.send(player, "&cUnknown capture retained."); return; }
        if (!type.isAlive() || !type.isSpawnable()) { Text.send(player, "&cUnspawnable capture retained."); return; }
        Location at = clicked.getLocation().clone().add(0, 1, 0);
        if (!clicked.getWorld().isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)
                || at.getBlockY() < clicked.getWorld().getMinHeight()
                || at.getBlockY() + 1 >= clicked.getWorld().getMaxHeight()
                || !clicked.getWorld().getWorldBorder().isInside(at)) {
            Text.send(player, "&cSummon location is unavailable; capture retained."); return;
        }
        Block feet = at.getBlock(), head = feet.getRelative(0, 1, 0);
        if (!clicked.getType().isSolid() || clicked.isLiquid() || !feet.isPassable()
                || !head.isPassable() || feet.isLiquid() || head.isLiquid()) {
            Text.send(player, "&cNo confirmed clear space above that block; capture retained."); return;
        }
        Entity entity;
        try { entity = clicked.getWorld().spawnEntity(at, type); }
        catch (RuntimeException ex) { uncertain(player, name, "spawn outcome unknown", ex); return; }
        try {
            if (entity == null || !AstraCaptureRules.confirmed(type.isAlive(), type.isSpawnable(),
                    entity.isValid(), entity.isDead(), entity.getType() == type)) {
                uncertain(player, name, "spawn could not be confirmed", null); return;
            }
            String selected = prefix + slot;
            if (!name.equals(Vars.getTemp(selected))) {
                uncertain(player, name, "capture changed while spawning", null); return;
            }
            Vars.deleteTemp(selected);
            if (Vars.getTemp(selected) != null) {
                uncertain(player, name, "capture removal could not be confirmed", null); return;
            }
            try { Vars.setTemp("-AstraSpawning::" + entity.getUniqueId(), 3); }
            catch (RuntimeException ex) { plugin.getLogger().warning("Astra summon marker failed: " + ex); }
        } catch (RuntimeException ex) { uncertain(player, name, "post-spawn outcome unknown", ex); }
    }

    private void uncertain(Player player, String type, String reason, RuntimeException ex) {
        review.add(player.getUniqueId());
        plugin.getLogger().warning("Astra capture " + player.getUniqueId() + " type " + type + ": " + reason
                + "; inspect entity and capture before clearing review" + (ex == null ? "" : ": " + ex));
        try { Text.send(player, "&cSummon outcome uncertain; ask an operator to inspect the area and capture records."); }
        catch (RuntimeException ignored) { }
    }

    boolean command(CommandSender sender, String label, String[] args) {
        if (!sender.isOp()) { Text.send(sender, "&cOnly operators can review Astra summons."); return true; }
        if (args.length < 2 || args.length > 3) return usage(sender);
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) { Text.send(sender, "&cPlayer must be online."); return true; }
        UUID id = target.getUniqueId();
        if (args[0].equalsIgnoreCase("review") && args.length == 2) {
            Text.send(sender, review.contains(id) ? "&cAstra summon needs review." : "&aNo Astra summon review is tracked this session.");
        } else if (args[0].equalsIgnoreCase("clear") && args.length == 3 && args[2].equalsIgnoreCase("confirm")) {
            if (busy.contains(id)) { Text.send(sender, "&cA summon is still in progress."); return true; }
            boolean removed = review.remove(id);
            plugin.getLogger().warning("Astra summon review " + (removed ? "cleared" : "not present") + " by " + sender.getName() + " for " + id);
            Text.send(sender, removed ? "&eReview cleared; no entities or captures were changed." : "&eNo review lock was present.");
        } else return usage(sender);
        return true;
    }

    private boolean usage(CommandSender sender) {
        Text.send(sender, "&eUse /astracapture review <player> or /astracapture clear <player> confirm.");
        return true;
    }
}
