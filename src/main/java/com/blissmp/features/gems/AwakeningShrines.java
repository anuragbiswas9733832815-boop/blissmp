package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import com.blissmp.commands.CommandManager;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Text;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Admin placement for Awakening's decorative pedestal shrines. */
final class AwakeningShrines {
    private static final String SPOTS = "bcfg::awakening::spots::*";
    private static final String INITIALIZED = "bcfg::awakening::spotsInitialized";
    private static final String WORLD = "bcfg::awakening::shrineWorld";
    private static final String HEIGHT = "bcfg::awakening::shrinehigh";
    private static final String RING = "bcfg::awakening::ringy";
    private static final String OWNED = "awakening.shrineowned::";
    private static final String LOC = "gemshrine.loc::";
    private static final String COL = "gemshrine.col::";
    private static final String RINGY = "gemshrine.ringy::";
    private static final int MAX_SPOTS = 128;
    private final BlissMP plugin;

    AwakeningShrines(BlissMP plugin) { this.plugin = plugin; }

    void register() {
        // Preserve existing imported spots, including intentionally empty layouts after initialization.
        if (!Vars.getBool(INITIALIZED, false)) {
            if (!Vars.hasChildren(SPOTS)) Vars.set(SPOTS, new ArrayList<>(AwakeningShrineRules.DEFAULTS));
            Vars.set(INITIALIZED, true);
        }
        plugin.getCommands().register(new CommandManager.CommandHandler() {
            @Override public boolean execute(CommandSender sender, String label, String[] args) {
                if (!sender.isOp()) { Text.send(sender, "&cYou do not have permission."); return true; }
                if (!(sender instanceof Player p)) { Text.send(sender, "&cThis command requires a player."); return true; }
                command(p, args);
                return true;
            }
            @Override public List<String> tabComplete(CommandSender sender, String label, String[] args) {
                if (!sender.isOp()) return List.of();
                if (args.length == 1) return CommandManager.filter(List.of("create", "build", "tp", "leave", "set", "status", "sky", "shrines"), args[0]);
                if (args.length == 2 && args[0].equalsIgnoreCase("tp")) return CommandManager.filter(List.of("spawn"), args[1]);
                if (args.length == 2 && args[0].equalsIgnoreCase("sky")) return CommandManager.filter(List.of("build", "clear"), args[1]);
                if (args.length == 2 && args[0].equalsIgnoreCase("build")) return CommandManager.filter(List.of("awakening.schem"), args[1]);
                if (args.length == 3 && args[0].equalsIgnoreCase("build")) return CommandManager.filter(List.of("confirm"), args[2]);
                if (args.length == 2 && (args[0].equalsIgnoreCase("shrine") || args[0].equalsIgnoreCase("shrines")))
                    return CommandManager.filter(List.of("place", "list", "set", "add", "reset", "clear", "height", "ring", "world"), args[1]);
                if (args.length == 3 && args[1].equalsIgnoreCase("add")) return CommandManager.filter(AwakeningShrineRules.GEMS, args[2]);
                return List.of();
            }
        }, "awakening");
    }

    private static List<String> spots() {
        List<Object> values = Vars.getList(SPOTS);
        if (values == null) return new ArrayList<>();
        List<String> result = new ArrayList<>();
        for (Object value : values) result.add(String.valueOf(value));
        return result;
    }

    static World world() {
        String configured = Vars.getString(WORLD);
        if (configured != null && !configured.isBlank()) return Bukkit.getWorld(configured);
        World exact = Bukkit.getWorld("bliss_awakening");
        if (exact != null) return exact;
        for (World candidate : Bukkit.getWorlds()) {
            if (candidate.getKey().toString().equals("bliss:awakening")) return candidate;
        }
        return null;
    }

    private static void command(Player p, String[] args) {
        if ((args.length == 0 || (!args[0].equalsIgnoreCase("shrine") && !args[0].equalsIgnoreCase("shrines")))
                && AwakeningDimension.command(p, args)) return;
        if (args.length < 2 || args.length > 3 || !(args[0].equalsIgnoreCase("shrines") || args[0].equalsIgnoreCase("shrine"))) {
            Text.send(p, "&6/awakening shrines <place|list|set|add|reset|clear|height|ring|world>");
            Text.send(p, "&7Use /awakening status for dimension commands; /awr configures the partial ritual.");
            return;
        }
        String action = args[1].toLowerCase(Locale.ROOT);
        String arg = args.length == 3 ? args[2].toLowerCase(Locale.ROOT) : "";
        List<String> spots = spots();
        switch (action) {
            case "list" -> {
                if (!arg.isEmpty()) { usage(p); return; }
                World world = world();
                Text.send(p, "&6Awakening shrine spots &7(world: " + (world == null ? "not loaded/configured" : world.getName()) + "):");
                for (int i = 0; i < spots.size(); i++) Text.send(p, "&7" + (i + 1) + ". &f" + spots.get(i));
            }
            case "world" -> {
                if (!arg.isEmpty()) { usage(p); return; }
                Vars.set(WORLD, p.getWorld().getName());
                Text.send(p, "&aAwakening shrine world set to &f" + p.getWorld().getName() + "&a. Use /awakening shrines place to apply.");
                Text.send(p, "&eThis also changes the world used by /awakening tp and the Awakening ritual; saved arrival is unchanged.");
            }
            case "place", "scan", "rescan" -> { if (!arg.isEmpty()) { usage(p); return; } place(p, spots); }
            case "clear", "remove" -> { if (!arg.isEmpty()) { usage(p); return; } Text.send(p, "&eRemoved " + clear() + " managed shrines; spots are retained."); }
            case "reset" -> {
                if (!arg.isEmpty()) { usage(p); return; }
                Vars.set(SPOTS, new ArrayList<>(AwakeningShrineRules.DEFAULTS));
                Text.send(p, "&aRestored the source's eight pedestal coordinates. Use place to apply.");
            }
            case "add" -> {
                if (!AwakeningShrineRules.GEMS.contains(arg)) { usage(p); return; }
                if (spots.size() >= MAX_SPOTS) { Text.send(p, "&cSpot limit reached."); return; }
                if (!inShrineWorld(p)) return;
                Location l = p.getLocation();
                spots.add(new AwakeningShrineRules.Spot(l.getBlockX(), l.getBlockY(), l.getBlockZ(), arg).serialize());
                Vars.set(SPOTS, spots);
                Text.send(p, "&aSpot added. Use place to apply.");
            }
            case "set" -> {
                int index;
                try { index = Integer.parseInt(arg) - 1; } catch (NumberFormatException ex) { usage(p); return; }
                if (index < 0 || index >= spots.size()) { Text.send(p, "&cNo such spot."); return; }
                AwakeningShrineRules.Spot old = AwakeningShrineRules.parse(spots.get(index));
                if (old == null) { Text.send(p, "&cThe saved spot is invalid; reset the layout."); return; }
                if (!inShrineWorld(p)) return;
                Location l = p.getLocation();
                spots.set(index, new AwakeningShrineRules.Spot(l.getBlockX(), l.getBlockY(), l.getBlockZ(), old.gem()).serialize());
                Vars.set(SPOTS, spots);
                Text.send(p, "&aSpot moved. Use place to apply.");
            }
            case "height", "y", "ring" -> {
                String key = action.equals("ring") ? RING : HEIGHT;
                double def = action.equals("ring") ? -3.85 : -.4;
                if (arg.isEmpty()) { Text.send(p, "&7Current offset: &f" + Vars.getDouble(key, def)); return; }
                double number;
                try { number = Double.parseDouble(arg); } catch (NumberFormatException ex) { usage(p); return; }
                if (!AwakeningShrineRules.validOffset(number)) { Text.send(p, "&cOffset must be finite and within -1024 to 1024."); return; }
                Vars.set(key, number);
                Text.send(p, "&aOffset saved. Use place to apply.");
            }
            default -> usage(p);
        }
    }

    private static void usage(Player p) { Text.send(p, "&cUsage: /awakening shrines <place|list|set <number>|add <gem>|reset|clear|height [number]|ring [number]|world>"); }

    private static boolean inShrineWorld(Player p) {
        World w = world();
        if (w == null || !w.equals(p.getWorld())) {
            Text.send(p, "&cStand in the configured Awakening shrine world. Use /awakening shrines world to configure it.");
            return false;
        }
        return true;
    }

    private static int clear() {
        int count = 0;
        for (String name : Vars.childKeys(OWNED + "*")) {
            if (Vars.getBool(OWNED + name, false)) {
                Vars.delete(LOC + name); Vars.delete(COL + name); Vars.delete(RINGY + name); count++;
            }
            Vars.delete(OWNED + name);
        }
        return count;
    }

    static void placeConfigured(Player p) { place(p, spots()); }

    private static void place(Player p, List<String> entries) {
        World w = world();
        if (w == null) { Text.send(p, "&cAwakening shrine world is not loaded. Configure it with /awakening shrines world."); return; }
        if (entries.size() > MAX_SPOTS) { Text.send(p, "&cToo many spots; reset the layout."); return; }
        List<AwakeningShrineRules.Spot> parsed = new ArrayList<>();
        for (int i = 0; i < entries.size(); i++) {
            AwakeningShrineRules.Spot spot = AwakeningShrineRules.parse(entries.get(i));
            if (spot == null) { Text.send(p, "&cInvalid spot " + (i + 1) + "; nothing was changed."); return; }
            String name = "awgem" + (i + 1);
            if (Vars.isSet(LOC + name) && !Vars.getBool(OWNED + name, false)) {
                Text.send(p, "&cShrine " + name + " already exists and is not managed by Awakening; nothing was changed."); return;
            }
            parsed.add(spot);
        }
        int ownedExisting = 0;
        for (String name : Vars.childKeys(OWNED + "*")) if (Vars.getBool(OWNED + name, false) && Vars.isSet(LOC + name)) ownedExisting++;
        if (Vars.childKeys(LOC + "*").size() - ownedExisting + parsed.size() > MAX_SPOTS) {
            Text.send(p, "&cThe combined shrine limit would be exceeded; nothing was changed."); return;
        }
        double height = Vars.getDouble(HEIGHT, -.4), ring = Vars.getDouble(RING, -3.85);
        if (!AwakeningShrineRules.validOffset(height) || !AwakeningShrineRules.validOffset(ring)) {
            Text.send(p, "&cInvalid shrine offsets; nothing was changed."); return;
        }
        clear();
        for (int i = 0; i < parsed.size(); i++) {
            AwakeningShrineRules.Spot s = parsed.get(i);
            String name = "awgem" + (i + 1);
            Location location = new Location(w, s.x() + .5, s.y() + height, s.z() + .5);
            double dx = 1.5 - location.getX(), dz = .5 - location.getZ();
            if (Math.abs(dx) + Math.abs(dz) > .01) location.setDirection(new Vector(dx, 0, dz));
            Vars.set(LOC + name, location);
            Vars.set(COL + name, GoldShrineRules.color(AwakeningShrineRules.color(s.gem())));
            Vars.set(RINGY + name, ring);
            Vars.set(OWNED + name, true);
        }
        Text.send(p, "&aPlaced " + parsed.size() + " decorative Awakening shrines in " + w.getName() + ".");
    }
}
