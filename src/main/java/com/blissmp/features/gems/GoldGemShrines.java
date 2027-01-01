package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import com.blissmp.commands.CommandManager;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Text;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Locale;

/** Persistent, decorative shrines from gemshrine.sk; no ritual items are consumed. */
final class GoldGemShrines {
    private static final String LOC = "gemshrine.loc::";
    private static final String COL = "gemshrine.col::";
    private static final String RING = "gemshrine.ringy::";
    private static final int MAX_SHRINES = 128;
    private static final List<String> COMMANDS = List.of("create", "color", "colour", "move", "remove", "list");
    private static final List<String> COLORS = List.of("gold", "red", "orange", "green", "cyan", "blue", "purple", "magenta", "white");
    private final BlissMP plugin;
    private BukkitTask task;
    private final Set<String> failedShrines = new HashSet<>();
    private boolean furtherFailuresSuppressed;
    private long tick;

    GoldGemShrines(BlissMP plugin) { this.plugin = plugin; }

    void enable() {
        plugin.getCommands().register(new CommandManager.CommandHandler() {
            @Override public boolean execute(CommandSender sender, String label, String[] args) {
                if (!sender.isOp()) { Text.send(sender, "&cYou do not have permission."); return true; }
                if (!(sender instanceof Player player)) { Text.send(sender, "&cThis command requires a player."); return true; }
                command(player, args);
                return true;
            }
            @Override public List<String> tabComplete(CommandSender sender, String label, String[] args) {
                if (!sender.isOp()) return List.of();
                if (args.length == 1) return CommandManager.filter(COMMANDS, args[0]);
                if (args.length == 2 && !args[0].equalsIgnoreCase("create"))
                    return CommandManager.filter(Vars.childKeys(LOC + "*"), args[1]);
                if (args.length == 3 && (args[0].equalsIgnoreCase("create") || args[0].equalsIgnoreCase("color") || args[0].equalsIgnoreCase("colour")))
                    return CommandManager.filter(COLORS, args[2]);
                return List.of();
            }
        }, "gemshrine");
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::draw, 2L, 2L);
    }

    void disable() {
        if (task != null) task.cancel();
        failedShrines.clear();
        furtherFailuresSuppressed = false;
    }

    private static void command(Player p, String[] args) {
        if (args.length == 1 && args[0].equalsIgnoreCase("list")) {
            List<String> names = Vars.childKeys(LOC + "*");
            Text.send(p, "&6Gem shrines:" + (names.isEmpty() ? " &7none" : ""));
            for (String name : names) {
                Integer color = GoldShrineRules.savedColor(Vars.get(COL + name));
                String colorLabel = color == null ? "invalid or unset (white fallback)"
                        : String.format(Locale.ROOT, "#%06X", color);
                Location at = Vars.getLocation(LOC + name);
                String location = at == null || at.getWorld() == null ? "missing or unloaded world/location"
                        : !validLocation(at) ? "invalid coordinates"
                        : String.format(Locale.ROOT, "%s %.1f, %.1f, %.1f", at.getWorld().getName(), at.getX(), at.getY(), at.getZ());
                String managed = Vars.getBool("awakening.shrineowned::" + name, false) ? ", Awakening-managed" : "";
                Text.send(p, "&7- &f" + name + " &7(" + colorLabel + ", " + location + managed + ")");
            }
            return;
        }
        if (args.length < 2 || args.length > 3 || !GoldShrineRules.validName(args[1])) {
            Text.send(p, "&6/gemshrine create <name> [colour] &7| &6color <name> <colour> &7| &6move/remove <name> &7| &6list");
            Text.send(p, "&7Names may contain letters, numbers, underscores and hyphens (up to 32 characters).");
            return;
        }
        String action = args[0].toLowerCase(Locale.ROOT);
        String name = args[1].toLowerCase(Locale.ROOT);
        boolean exists = Vars.isSet(LOC + name);
        if (Vars.getBool("awakening.shrineowned::" + name, false)) {
            Text.send(p, "&cThis shrine is managed by /awakening shrines; change it there.");
            return;
        }
        if (action.equals("create")) {
            Integer color = GoldShrineRules.color(args.length == 3 ? args[2] : "white");
            if (color == null) { Text.send(p, "&cUnknown colour; use a preset or #RRGGBB."); return; }
            if (!exists && Vars.childKeys(LOC + "*").size() >= MAX_SHRINES) {
                Text.send(p, "&cShrine limit reached (128)."); return;
            }
            Vars.set(LOC + name, p.getLocation().clone());
            Vars.set(COL + name, color);
            Vars.delete(RING + name);
            Text.send(p, "&aShrine &f" + name + " &acreated here.");
        } else if (!exists) {
            Text.send(p, "&cNo shrine called " + name + ".");
        } else if ((action.equals("color") || action.equals("colour")) && args.length == 3) {
            Integer color = GoldShrineRules.color(args[2]);
            if (color == null) { Text.send(p, "&cUnknown colour; use a preset or #RRGGBB."); return; }
            Vars.set(COL + name, color);
            Text.send(p, "&aShrine colour updated.");
        } else if (action.equals("move") && args.length == 2) {
            Vars.set(LOC + name, p.getLocation().clone());
            Text.send(p, "&aShrine moved here.");
        } else if (action.equals("remove") && args.length == 2) {
            Vars.delete(LOC + name);
            Vars.delete(COL + name);
            Vars.delete(RING + name);
            Text.send(p, "&aShrine removed.");
        } else {
            Text.send(p, "&cInvalid shrine command or arguments.");
        }
    }

    private static boolean validLocation(Location at) {
        return GoldShrineRules.validLocation(at.getX(), at.getY(), at.getZ(), at.getYaw(), at.getPitch());
    }

    private void draw() {
        tick++;
        List<String> names = Vars.childKeys(LOC + "*");
        failedShrines.retainAll(new HashSet<>(names));
        if (failedShrines.size() < MAX_SHRINES) furtherFailuresSuppressed = false;
        for (String name : names) {
            try { drawShrine(name); failedShrines.remove(name); }
            catch (RuntimeException ex) {
                if (failedShrines.contains(name)) continue;
                if (failedShrines.size() < MAX_SHRINES) {
                    failedShrines.add(name);
                    plugin.getLogger().warning("Could not render gem shrine " + name + ": " + ex);
                } else if (!furtherFailuresSuppressed) {
                    furtherFailuresSuppressed = true;
                    plugin.getLogger().warning("Additional gem shrine render failures suppressed; inspect saved shrine data.");
                }
            }
        }
    }
    private void drawShrine(String name) {
        Location base = Vars.getLocation(LOC + name);
        if (base == null || base.getWorld() == null || !validLocation(base)) return;
        World world = base.getWorld();
        if (!world.isChunkLoaded(base.getBlockX() >> 4, base.getBlockZ() >> 4)) return;
        boolean near = world.getPlayers().stream().anyMatch(p -> p.getLocation().distanceSquared(base) <= 48 * 48);
        if (!near) return;
        Integer savedColor = GoldShrineRules.savedColor(Vars.get(COL + name));
        int rgb = savedColor == null ? 0xf0f0fa : savedColor;
        Particle.DustOptions dust = new Particle.DustOptions(Color.fromRGB(rgb), .9f);
        Particle.DustOptions ringDust = new Particle.DustOptions(Color.fromRGB(rgb), 1.1f);
        // A vertical six-sided gem, facing the shrine's saved yaw.
        for (int edge = 0; edge < 6; edge++) {
            for (int step = 0; step < 7; step++) {
                GoldShrineGeometry.Point point = GoldShrineGeometry.outline(base.getYaw(), edge, step);
                if (!sampleLoaded(world, base, point)) continue;
                world.spawnParticle(Particle.DUST, base.getX() + point.x(), base.getY() + point.y(),
                        base.getZ() + point.z(), 1, 0, 0, 0, 0, dust, true);
            }
        }
        double ringY = Vars.getDouble(RING + name, -4.85);
        if (!Double.isFinite(ringY) || Math.abs(ringY) > 1024) ringY = -4.85;
        for (int point = 1; point <= 40; point++) {
            GoldShrineGeometry.Point offset = GoldShrineGeometry.ring(tick, point, 9, ringY);
            if (!sampleLoaded(world, base, offset)) continue;
            world.spawnParticle(Particle.DUST, base.getX() + offset.x(), base.getY() + offset.y(),
                    base.getZ() + offset.z(), 1, .05, .01, .05, 0, ringDust, true);
        }
        if (tick % 20 == 0) {
            for (int point = 1; point <= 45; point++) {
                GoldShrineGeometry.Point offset = GoldShrineGeometry.ring(tick, point, 8, ringY);
                if (!sampleLoaded(world, base, offset)) continue;
                world.spawnParticle(Particle.CLOUD, base.getX() + offset.x(), base.getY() + offset.y(),
                        base.getZ() + offset.z(), 0, 0, 1, 0, .3, null, true);
            }
        }
    }

    private static boolean sampleLoaded(World world, Location base, GoldShrineGeometry.Point point) {
        return world.isChunkLoaded(GoldShrineGeometry.chunk(base.getX(), point.x()),
                GoldShrineGeometry.chunk(base.getZ(), point.z()));
    }

}
