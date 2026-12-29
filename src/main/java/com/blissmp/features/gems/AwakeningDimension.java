package com.blissmp.features.gems;

import com.blissmp.managers.Vars;
import com.blissmp.utils.Text;
import org.bukkit.Bukkit;
import org.bukkit.GameRules;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.WorldType;
import org.bukkit.entity.Player;

import java.nio.file.Files;
import java.util.Locale;

/** Explicit world creation and safe access; never overwrites an existing world's blocks. */
final class AwakeningDimension {
    static final String NAME = "bliss_awakening";
    private static final String ARRIVAL = "aw::arrival";
    private static final String BACK = "aw::back::";
    private AwakeningDimension() { }

    static boolean command(Player p, String[] args) {
        if (args.length > 1) return false;
        String action = args.length == 0 ? "status" : args[0].toLowerCase(Locale.ROOT);
        switch (action) {
            case "create" -> {
                if (Bukkit.getWorld(NAME) != null) { Text.send(p, "&eAwakening world is already loaded."); return true; }
                boolean fresh = !Files.exists(Bukkit.getWorldContainer().toPath().resolve(NAME));
                WorldCreator creator = new WorldCreator(NAME).environment(World.Environment.NORMAL).type(WorldType.FLAT)
                        .generateStructures(false).generatorSettings("{\"layers\":[],\"biome\":\"minecraft:the_void\"}");
                World w = Bukkit.createWorld(creator);
                if (w == null) { Text.send(p, "&cWorld creation failed; check the server log."); return true; }
                if (fresh) {
                    w.setGameRule(GameRules.ADVANCE_TIME, false); w.setGameRule(GameRules.ADVANCE_WEATHER, false);
                    w.setGameRule(GameRules.SPAWN_MOBS, false); w.setGameRule(GameRules.KEEP_INVENTORY, true);
                    w.setGameRule(GameRules.FALL_DAMAGE, false); w.setTime(6000L);
                    // Only a new world receives a small temporary safety platform; an existing world is never edited.
                    for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) {
                        if (w.getBlockAt(x, 63, z).getType().isAir()) w.getBlockAt(x, 63, z).setType(Material.SMOOTH_STONE, false);
                    }
                    Location arrival = new Location(w, .5, 64, .5);
                    w.setSpawnLocation(arrival);
                    Vars.set(ARRIVAL, arrival);
                }
                Vars.set("bcfg::awakening::shrineWorld", w.getName());
                Text.send(p, "&aAwakening world loaded. " + (fresh ? "A temporary safety platform was created." : "Existing world blocks were not changed."));
                Text.send(p, "&7The source schematic is not bundled; build or paste it separately, then set the arrival and place shrines.");
                return true;
            }
            case "set" -> {
                World w = AwakeningShrines.world();
                if (w == null || !p.getWorld().equals(w)) { Text.send(p, "&cStand in the configured Awakening world first."); return true; }
                if (!safe(p.getLocation())) { Text.send(p, "&cStand above a solid floor with clear space to set the arrival."); return true; }
                Vars.set(ARRIVAL, p.getLocation().clone());
                Text.send(p, "&aAwakening arrival set here."); return true;
            }
            case "tp" -> {
                World w = AwakeningShrines.world();
                Location arrival = Vars.getLocation(ARRIVAL);
                if (w == null || arrival == null || arrival.getWorld() == null || !arrival.getWorld().equals(w) || !safe(arrival)) {
                    Text.send(p, "&cNo safe arrival is configured in the loaded Awakening world. Use /awakening set there."); return true;
                }
                Location before = p.getLocation().clone();
                if (p.teleport(arrival) && !before.getWorld().equals(w)) Vars.set(BACK + p.getUniqueId(), before);
                return true;
            }
            case "leave" -> {
                Location back = Vars.getLocation(BACK + p.getUniqueId());
                if (back == null || back.getWorld() == null || !safe(back)) { Text.send(p, "&cNo safe return location is available."); return true; }
                if (p.teleport(back)) Vars.delete(BACK + p.getUniqueId());
                return true;
            }
            case "status" -> {
                World w = AwakeningShrines.world();
                Text.send(p, "&6Awakening world: &f" + (w == null ? "not loaded" : w.getName()) + " &7| arrival: " + (Vars.getLocation(ARRIVAL) == null ? "unset" : "set"));
                Text.send(p, "&7/awakening create | tp | leave | set | status | shrines"); return true;
            }
            case "build" -> { Text.send(p, "&cSchematic pasting is not implemented. Install the Awakening build separately."); return true; }
            default -> { return false; }
        }
    }

    private static boolean safe(Location loc) {
        if (loc == null || loc.getWorld() == null) return false;
        Location feet = loc.clone();
        return feet.getBlock().isPassable() && feet.clone().add(0, 1, 0).getBlock().isPassable()
                && feet.clone().subtract(0, 1, 0).getBlock().getType().isSolid();
    }
}
