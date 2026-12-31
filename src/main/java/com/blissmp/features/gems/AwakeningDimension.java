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

/** Explicit world creation and access, with opt-in WorldEdit schematic pasting. */
final class AwakeningDimension {
    static final String NAME = "bliss_awakening";
    private static final String ARRIVAL = "aw::arrival";
    private static final String BACK = "aw::back::";
    private AwakeningDimension() { }

    static boolean command(Player p, String[] args) {
        String action = args.length == 0 ? "status" : args[0].toLowerCase(Locale.ROOT);
        if (args.length > 1 && !action.equals("build") && !action.equals("sky") && !action.equals("tp")) return false;
        switch (action) {
            case "create" -> {
                if (Bukkit.getWorld(NAME) != null) {
                    Text.send(p, "&eAwakening world is already loaded. Use /awakening status to check the configured world and arrival.");
                    return true;
                }
                boolean fresh = !Files.exists(Bukkit.getWorldContainer().toPath().resolve(NAME));
                WorldCreator creator = new WorldCreator(NAME).environment(World.Environment.NORMAL).type(WorldType.FLAT)
                        .generateStructures(false).generatorSettings("{\"layers\":[],\"biome\":\"minecraft:the_void\"}");
                World w = Bukkit.createWorld(creator);
                if (w == null) { Text.send(p, "&cWorld creation failed; check the server log."); return true; }
                String configured = Vars.getString("bcfg::awakening::shrineWorld");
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
                    if (AwakeningArrivalRules.seedArrival(AwakeningArrivalRules.useBuiltWorld(configured, w.getName()),
                            Vars.isSet(ARRIVAL), Vars.getBool("aw::arrivalManual", false)))
                        Vars.set(ARRIVAL, arrival);
                    else Text.send(p, "&eArrival was not changed; use /awakening status to inspect the configured world and arrival.");
                }
                if (configured == null || configured.isBlank()) Vars.set("bcfg::awakening::shrineWorld", w.getName());
                else if (!AwakeningArrivalRules.useBuiltWorld(configured, w.getName()))
                    Text.send(p, "&eConfigured Awakening world remains " + configured + "; /awakening tp and ritual still use it.");
                Text.send(p, "&aAwakening world loaded. " + (fresh ? "A temporary safety platform was created." : "Existing world blocks were not changed."));
                Text.send(p, "&7Use /awakening build [schematic] to paste with FAWE or WorldEdit.");
                return true;
            }
            case "set" -> {
                World w = AwakeningShrines.world();
                if (w == null) { Text.send(p, "&cThe configured Awakening world is not loaded. Use /awakening create or load your configured shrine world first."); return true; }
                if (!p.getWorld().equals(w)) { Text.send(p, "&cStand in the configured Awakening world first. Try /awakening tp spawn."); return true; }
                if (!safe(p.getLocation())) { Text.send(p, "&cStand above a solid floor with clear space to set the arrival."); return true; }
                Vars.set(ARRIVAL, p.getLocation().clone());
                Vars.set("aw::arrivalManual", true);
                if (Vars.getBool("aw::built", false) && w.getName().equals(Vars.getString("aw::builtWorld", NAME))
                        && !Vars.getBool("aw::skyOff", false)) AwakeningSky.rebuild(w);
                Text.send(p, "&aAwakening arrival set here."); return true;
            }
            case "tp" -> {
                if (args.length > 2 || (args.length == 2 && !args[1].equalsIgnoreCase("spawn"))) {
                    Text.send(p, "&cUsage: /awakening tp [spawn]"); return true;
                }
                World w = AwakeningShrines.world();
                boolean spawn = args.length == 2;
                Location arrival = w == null ? null : spawn ? w.getSpawnLocation() : Vars.getLocation(ARRIVAL);
                var state = AwakeningArrivalRules.state(w != null, arrival != null && arrival.getWorld() != null,
                        w != null && arrival != null && w.equals(arrival.getWorld()), safe(arrival));
                if (state != AwakeningArrivalRules.State.READY) {
                    if (state == AwakeningArrivalRules.State.WORLD_UNLOADED)
                        Text.send(p, "&cThe configured Awakening world is not loaded. Use /awakening create or load your configured shrine world first.");
                    else if (spawn)
                        Text.send(p, "&cThe world's spawn has no clear space above a solid floor. Use another world manager to reach a safe location, then /awakening set.");
                    else Text.send(p, "&cThe saved arrival is missing or unsafe. Try /awakening tp spawn, then /awakening set from a safe location.");
                    return true;
                }
                Location before = p.getLocation().clone();
                if (p.teleport(arrival) && arrived(p, arrival)) {
                    if (!before.getWorld().equals(w)) Vars.set(BACK + p.getUniqueId(), before);
                    if (spawn) Text.send(p, "&aArrived at world spawn. Stand at the intended landing and use /awakening set.");
                } else Text.send(p, "&cTeleport was cancelled or redirected; return location was not changed.");
                return true;
            }
            case "leave" -> {
                Location back = Vars.getLocation(BACK + p.getUniqueId());
                if (back == null || back.getWorld() == null || !safe(back)) { Text.send(p, "&cNo safe return location is available."); return true; }
                if (p.teleport(back) && arrived(p, back)) Vars.delete(BACK + p.getUniqueId());
                else Text.send(p, "&cReturn teleport was cancelled or redirected; the return location was retained.");
                return true;
            }
            case "status" -> {
                World w = AwakeningShrines.world();
                String configured = Vars.getString("bcfg::awakening::shrineWorld");
                Location arrival = Vars.getLocation(ARRIVAL);
                String worldLabel = w != null ? w.getName() : configured != null && !configured.isBlank()
                        ? configured + " (not loaded)" : "not loaded";
                String arrivalLabel = !Vars.isSet(ARRIVAL) ? "unset" : arrival == null ? "invalid"
                        : arrival.getWorld() == null ? "world not loaded" : arrival.getWorld().getName();
                Text.send(p, "&6Awakening world: &f" + worldLabel + " &7| arrival world: &f" + arrivalLabel);
                if (w != null && arrival != null && arrival.getWorld() != null && !w.equals(arrival.getWorld()))
                    Text.send(p, "&eThe saved arrival belongs to a different world; it has not been changed.");
                Text.send(p, "&7Shrine world also controls /awakening tp and the ritual. Build always pastes into " + NAME + ".");
                Text.send(p, "&7/awakening create | build [file] | tp [spawn] | leave | set | status | sky | shrines"); return true;
            }
            case "sky" -> {
                World w = Vars.getBool("aw::built", false)
                        ? Bukkit.getWorld(Vars.getString("aw::builtWorld", NAME)) : AwakeningShrines.world();
                if (w == null) { Text.send(p, "&cThe Awakening world is not loaded. Use /awakening create or load the built world first."); return true; }
                if (args.length == 1) {
                    Text.send(p, "&7Awakening sky: " + (Vars.getBool("aw::skyOff", false) ? "off" : "on") + " &7(/awakening sky <build|clear>)");
                } else if (args.length == 2 && (args[1].equalsIgnoreCase("clear") || args[1].equalsIgnoreCase("off"))) {
                    Vars.set("aw::skyOff", true);
                    AwakeningSky.clear(w);
                    Text.send(p, "&aAwakening sky cleared.");
                } else if (args.length == 2 && (args[1].equalsIgnoreCase("build") || args[1].equalsIgnoreCase("on"))) {
                    Vars.delete("aw::skyOff");
                    AwakeningSky.rebuild(w);
                    Text.send(p, "&aAwakening sky built. The resource pack must provide skyboxes:sky_10.");
                } else Text.send(p, "&cUsage: /awakening sky <build|clear>");
                return true;
            }
            case "build" -> {
                if (args.length > 3 || (args.length == 3 && !args[2].equalsIgnoreCase("confirm"))) {
                    Text.send(p, "&cUsage: /awakening build [filename] [confirm]"); return true;
                }
                String file = args.length >= 2 ? args[1] : Vars.getString("bcfg::awakening::schem", "awakening.schem");
                if (file.equalsIgnoreCase("remove") || file.equalsIgnoreCase("clear")) {
                    Text.send(p, "&cAutomatic removal is not supported: deleting a bounding box could destroy later edits."); return true;
                }
                if (!AwakeningPasteRules.validFileName(file)) { Text.send(p, "&cUse a plain schematic filename."); return true; }
                if ((Vars.getBool("aw::built", false) || Vars.getBool("aw::buildIncomplete", false)) && args.length != 3) {
                    Text.send(p, "&cA build already exists or a previous paste was interrupted. Review the world, then use /awakening build " + file + " confirm to paste again."); return true;
                }
                try { AwakeningSchematic.checkAvailable(file); }
                catch (java.io.IOException ex) {
                    Text.send(p, "&cCannot start paste: " + ex.getMessage());
                    Text.send(p, "&7No paste was attempted; add the file or enable WorldEdit/FAWE and retry.");
                    return true;
                }
                World w = Bukkit.getWorld(NAME);
                if (w == null) {
                    command(p, new String[]{"create"});
                    w = Bukkit.getWorld(NAME);
                }
                if (w == null) return true;
                Text.send(p, "&ePasting " + file + " into " + NAME + " using WorldEdit/FAWE; existing blocks can be overwritten.");
                Vars.set("aw::buildIncomplete", true);
                try {
                    AwakeningPasteRules.Bounds b = AwakeningSchematic.paste(w, file);
                    Vars.set("aw::built", true);
                    Vars.set("aw::builtWorld", w.getName());
                    Vars.delete("aw::buildIncomplete");
                    java.util.List<Object> pasted = Vars.getList("aw::pasted::*");
                    java.util.List<Object> history = pasted == null ? new java.util.ArrayList<>() : new java.util.ArrayList<>(pasted);
                    history.add(b.minX() + "," + b.minY() + "," + b.minZ() + "," + b.maxX() + "," + b.maxY() + "," + b.maxZ());
                    Vars.set("aw::pasted::*", history);
                    String configured = Vars.getString("bcfg::awakening::shrineWorld");
                    boolean matchesConfiguredWorld = AwakeningArrivalRules.useBuiltWorld(configured, w.getName());
                    Location oldArrival = Vars.getLocation(ARRIVAL);
                    boolean sameArrivalWorld = oldArrival != null && w.equals(oldArrival.getWorld());
                    if (matchesConfiguredWorld && AwakeningArrivalRules.updateBuiltArrival(Vars.isSet(ARRIVAL), sameArrivalWorld,
                            Vars.getBool("aw::arrivalManual", false))) {
                        Location arrival = new Location(w, 1.531, 63, 38.398, 179.4f, 1.3f);
                        if (safe(arrival)) Vars.set(ARRIVAL, arrival);
                        else Text.send(p, "&eSource arrival is not safe; use /awakening set after choosing a safe landing.");
                    } else Text.send(p, "&eArrival was not changed; inspect /awakening status before teleporting.");
                    if (matchesConfiguredWorld) {
                        if (configured == null || configured.isBlank()) Vars.set("bcfg::awakening::shrineWorld", w.getName());
                        AwakeningShrines.placeConfigured(p);
                    } else {
                        Text.send(p, "&eConfigured world " + configured + " was retained; shrine placement was skipped. "
                                + "The paste was in " + w.getName() + ".");
                    }
                    try { if (!Vars.getBool("aw::skyOff", false)) AwakeningSky.rebuild(w); }
                    catch (RuntimeException ex) {
                        com.blissmp.BlissMP.getInstance().getLogger().warning("Awakening sky build failed: " + ex);
                        Text.send(p, "&eSchematic pasted, but the sky failed to build; check the log.");
                    }
                    Text.send(p, "&aSchematic paste completed. Review the build before using /awakening tp.");
                } catch (Exception ex) {
                    Text.send(p, "&cPaste failed: " + (ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage()));
                    Text.send(p, "&eThe world may have been partially changed. Inspect it before retrying; confirmation is required.");
                    com.blissmp.BlissMP.getInstance().getLogger().warning("Awakening schematic paste failed: " + ex);
                }
                return true;
            }
            default -> { return false; }
        }
    }

    private static boolean arrived(Player player, Location destination) {
        Location actual = player.getLocation();
        return actual.getWorld() != null && actual.getWorld().equals(destination.getWorld())
                && actual.distanceSquared(destination) <= 0.25;
    }

    private static boolean safe(Location loc) {
        if (loc == null || loc.getWorld() == null) return false;
        World w = loc.getWorld();
        if (loc.getBlockY() <= w.getMinHeight() || loc.getBlockY() + 1 >= w.getMaxHeight()
                || !w.getWorldBorder().isInside(loc)) return false;
        Location feet = loc.clone();
        return feet.getBlock().isPassable() && feet.clone().add(0, 1, 0).getBlock().isPassable()
                && feet.clone().subtract(0, 1, 0).getBlock().getType().isSolid();
    }
}
