package com.blissmp.features.dev;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.features.server.GemSkyFeature;
import com.blissmp.commands.CommandManager;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Text;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Conversion of {@code Dev/sky.sk} — the skybox viewer: {@code /sky <1-9|off>}
 * summons a huge sky item display that follows the player (rebuilt every
 * 5 ticks), plus the {@code /globe}, {@code /blisspoint} and {@code /emp}
 * display placers.
 *
 * <p>All entity work is done through the original's console commands
 * (summon / data merge / kill with the exact NBT payloads), the
 * {@code {skyon::uuid}} state is persistent and {@code {-skyent::uuid}} is a
 * temp variable, the every-5-ticks follower keeps the bare
 * {@code is set / is alive} guards as conditions on the statements that
 * follow them, and the join handler waits one second and re-applies the saved
 * sky ({@code backSky}). The {@code wait 2 ticks} inside {@code giveSky}
 * becomes a delayed task so the initial 40° roll interpolates straight over
 * 100 ticks.</p>
 */
public final class SkyFeature implements Feature {

    private static final String PREFIX = "&8[&dsky&8]&7";
    private static final int[] SKY_REAL = {1, 3, 5, 6, 7, 8, 9, 10, 11};

    private BlissMP plugin;
    private BukkitTask follower;
    private Listener listener;
    private EmpDisplays emps;

    @Override
    public String name() {
        return "Dev/sky.sk";
    }

    @Override
    public void enable(BlissMP plugin) {
        this.plugin = plugin;
        emps = new EmpDisplays(plugin);
        plugin.getCommands().register(new SkyCommand(), "sky");
        plugin.getCommands().register(new GlobeCommand(), "globe");
        plugin.getCommands().register(new BlissPointCommand(), "blisspoint");
        plugin.getCommands().register(new EmpCommand(), "emp");
        listener = new SkyListener();
        plugin.getServer().getPluginManager().registerEvents(listener, plugin);
        emps.restoreLoadedOrbs();
        follower = Bukkit.getScheduler().runTaskTimer(plugin, this::followSkies, 5L, 5L);
    }

    @Override
    public void disable() {
        if (emps != null) {
            emps.disable();
            emps = null;
        }
        if (follower != null) {
            follower.cancel();
            follower = null;
        }
        if (listener != null) {
            HandlerList.unregisterAll(listener);
            listener = null;
        }
    }

    // ------------------------------------------------------------------
    // console command helper
    // ------------------------------------------------------------------

    private static void console(String command) {
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command);
    }

    private static String fmt(double v) {
        if (v == Math.floor(v) && !Double.isInfinite(v)) {
            return String.valueOf((long) v);
        }
        return String.valueOf(v);
    }

    // ------------------------------------------------------------------
    // killSky / grabSky / giveSky / backSky
    // ------------------------------------------------------------------

    /** Returns the per-player scoreboard tag / custom name for a sky display entity. */
    public static String skyTag(UUID uuid) {
        return "bliss_sky_" + uuid;
    }

    /** Returns {@code true} only for a sky {@link ItemDisplay} belonging to {@code tag}. */
    public static boolean isSkyEntityFor(Entity entity, String tag) {
        if (!(entity instanceof ItemDisplay) || tag == null || tag.isEmpty()) {
            return false;
        }
        if (entity.getScoreboardTags().contains(tag)) {
            return true;
        }
        return entity.customName() != null && Text.plain(entity.customName()).equals(tag);
    }

    /**
     * Removes a player's sky {@link ItemDisplay} entities natively via the Bukkit API.
     * Never dispatches console {@code /kill @e[...]} (which conflicts with Essentials'
     * {@code /kill} override and can disconnect/kick players on join/quit).
     */
    public static int removeSkyEntities(Player p) {
        if (p == null) {
            return 0;
        }
        UUID u = p.getUniqueId();
        String tag = skyTag(u);
        int removed = 0;

        Object stored = Vars.getTemp("-skyent::" + u);
        if (stored instanceof Entity storedEnt && storedEnt.isValid()) {
            storedEnt.remove();
            removed++;
        }
        Vars.deleteTemp("-skyent::" + u);

        for (World world : Bukkit.getWorlds()) {
            for (ItemDisplay display : world.getEntitiesByClass(ItemDisplay.class)) {
                if (isSkyEntityFor(display, tag)) {
                    display.remove();
                    removed++;
                }
            }
        }
        return removed;
    }

    public static void killSky(Player p) {
        removeSkyEntities(p);
    }

    public static int clearNearbyDisplays(Player p, String tag, double radius) {
        if (p == null || p.getWorld() == null || tag == null || tag.isEmpty() || radius <= 0) {
            return 0;
        }
        Location origin = p.getLocation();
        double rSq = radius * radius;
        int removed = 0;
        for (Entity e : p.getWorld().getNearbyEntities(origin, radius, radius, radius)) {
            if (e instanceof ItemDisplay
                    && e.getScoreboardTags().contains(tag)
                    && e.getLocation().distanceSquared(origin) <= rSq) {
                e.remove();
                removed++;
            }
        }
        return removed;
    }

    public static void grabSky(Player p) {
        UUID u = p.getUniqueId();
        String tag = skyTag(u);
        Location origin = p.getLocation();
        for (Entity e : p.getWorld().getNearbyEntities(origin, 8, 8, 8)) {
            if (e.getLocation().distance(origin) > 8) {
                continue; // Skript `in radius` is a sphere
            }
            if (isSkyEntityFor(e, tag)) {
                Vars.setTemp("-skyent::" + u, e);
                return;
            }
        }
    }

    public void giveSky(Player p, int sky, int variant) {
        GemSkyFeature.removeGemSky(p.getUniqueId());
        Vars.delete("gemskyon::" + p.getUniqueId());
        killSky(p);
        UUID u = p.getUniqueId();
        long col = 16776960L + 255 - variant; // 0xFFFFFF - variant
        console("minecraft:execute at " + p.getName() + " run summon minecraft:item_display ~ ~ ~ "
                + "{CustomName:\"bliss_sky_" + u + "\","
                + "Tags:[\"bliss_sky\",\"bliss_sky_" + u + "\"],"
                + "item:{id:\"minecraft:paper\",count:1,"
                + "components:{\"minecraft:item_model\":\"skyboxes:sky_" + sky + "\","
                + "\"minecraft:custom_model_data\":{colors:[" + col + "]}}},"
                + "transformation:{left_rotation:[0.19747f,0.19747f,0.19747f,0.93969f],"
                + "right_rotation:[0f,0f,0f,1f],translation:[0f,0f,0f],"
                + "scale:[-500f,-500f,-500f]},"
                + "brightness:{sky:15,block:15},view_range:16f,width:0f,height:0f,"
                + "teleport_duration:5}");
        grabSky(p);
        Vars.set("skyon::" + u, sky + ":" + variant);
        // starts turned 40 degrees on its diagonal and rotates straight; the
        // vessel skies read that turn as their intro
        Bukkit.getScheduler().runTaskLater(plugin, () ->
                console("minecraft:execute as @e[type=minecraft:item_display,tag=bliss_sky_" + u
                        + "] run data merge entity @s {transformation:"
                        + "{left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],"
                        + "translation:[0f,0f,0f],scale:[-500f,-500f,-500f]},"
                        + "start_interpolation:0,interpolation_duration:100}"), 2L);
    }

    public void backSky(Player p) {
        UUID u = p.getUniqueId();
        Object state = Vars.get("skyon::" + u);
        if (state == null) {
            return; // bare condition: {skyon} is set
        }
        String[] parts = String.valueOf(state).split(":");
        if (parts.length < 2) {
            return;
        }
        try {
            giveSky(p, Integer.parseInt(parts[0].trim()), Integer.parseInt(parts[1].trim()));
        } catch (NumberFormatException ignored) {
            // Skript: parsed as integer fails → giveSky gets an unset value
        }
    }

    // ------------------------------------------------------------------
    // every 5 ticks: keep the sky attached to each player
    // ------------------------------------------------------------------

    private void followSkies() {
        for (Player loop : Bukkit.getOnlinePlayers()) {
            UUID u = loop.getUniqueId();
            if (Vars.get("skyon::" + u) == null) {
                continue; // bare condition guards the rest of the body
            }
            Object stored = Vars.getTemp("-skyent::" + u);
            if (!(stored instanceof Entity)) {
                grabSky(loop);
                stored = Vars.getTemp("-skyent::" + u);
            }
            if (!(stored instanceof Entity e)) {
                continue; // {_e} is set → guard
            }
            if (e.isValid()) {
                Location loc = loop.getLocation();
                loc.setYaw(0);
                loc.setPitch(0);
                e.teleport(loc);
            } else {
                Vars.deleteTemp("-skyent::" + u);
            }
        }
    }

    // ------------------------------------------------------------------
    // commands
    // ------------------------------------------------------------------

    private static List<Player> resolveTargets(CommandSender sender, String[] args) {
        List<Player> targets = new ArrayList<>();
        if (args.length > 1 && args[1].equalsIgnoreCase("all")) {
            targets.addAll(Bukkit.getOnlinePlayers());
        } else if (args.length > 1) {
            Player t = Bukkit.getPlayer(args[1]);
            if (t == null) {
                Text.send(sender, PREFIX + " &ccant find " + args[1]);
                return null;
            }
            targets.add(t);
        } else if (sender instanceof Player self) {
            targets.add(self);
        } else {
            Text.send(sender, PREFIX + " &cyou need to put a player name");
            return null;
        }
        return targets;
    }

    private final class SkyCommand implements CommandManager.CommandHandler {

        @Override
        public boolean execute(CommandSender sender, String label, String[] args) {
            if (args.length < 1) {
                Text.send(sender, PREFIX + " /sky <1-9> [player|all] [0-9] &8- &7puts someone in a sky");
                Text.send(sender, PREFIX + " /sky off [player|all]");
                return true;
            }
            List<Player> targets = resolveTargets(sender, args);
            if (targets == null) {
                return true;
            }
            if (args[0].equalsIgnoreCase("off")) {
                for (Player t : targets) {
                    killSky(t);
                    Vars.delete("skyon::" + t.getUniqueId());
                }
                Text.send(sender, PREFIX + " sky off for &f" + targets.size()
                        + " &7player(s)");
                return true;
            }
            Integer n;
            try {
                n = Integer.parseInt(args[0]);
            } catch (NumberFormatException ex) {
                n = null;
            }
            if (n == null) {
                Text.send(sender, PREFIX + " &cthats not a number, use 1-9 or off");
                return true;
            }
            if (n < 1 || n > 9) {
                Text.send(sender, PREFIX + " &conly 1-9");
                return true;
            }
            int v = 0;
            if (args.length >= 3) {
                try {
                    v = Integer.parseInt(args[2]);
                } catch (NumberFormatException ex) {
                    Text.send(sender, PREFIX + " &cvariant goes from 0 to 9");
                    return true;
                }
            }
            if (v < 0 || v > 9) {
                Text.send(sender, PREFIX + " &cvariant goes from 0 to 9");
                return true;
            }
            int real = SKY_REAL[n - 1];
            for (Player t : targets) {
                giveSky(t, real, v);
            }
            Text.send(sender, PREFIX + " sky &f" + n + " &7on for &f"
                    + targets.size() + " &7player(s)");
            return true;
        }
    }

    /** Shared body of /globe, /blisspoint and /emp (identical shape). */
    private boolean placeDisplay(CommandSender sender, String[] args, double defaultSize,
                                 double distance, String tag, String model,
                                 int viewRange, String placedMessage,
                                 int clearRadius, String clearMessage) {
        if (!(sender instanceof Player p)) {
            return true; // bare condition: sender is a player
        }
        if (args.length > 0 && args[0].equalsIgnoreCase("clear")) {
            clearNearbyDisplays(p, tag, clearRadius);
            Text.send(sender, PREFIX + " " + clearMessage);
            return true;
        }
        double size = defaultSize;
        if (args.length > 0) {
            try {
                size = Double.parseDouble(args[0]);
            } catch (NumberFormatException ex) {
                Text.send(sender, PREFIX + " &c/" + labelOf(tag) + " [size] or /"
                        + labelOf(tag) + " clear");
                return true;
            }
        }
        if (size < 0.25 || size > 10) {
            Text.send(sender, PREFIX + " &csize has to be 0.25-10");
            return true;
        }
        Location eye = p.getEyeLocation();
        Location l = eye.clone().add(eye.getDirection().multiply(distance));
        console("minecraft:execute at " + p.getName() + " run summon minecraft:item_display "
                + l.getX() + " " + l.getY() + " " + l.getZ()
                + " {Tags:[\"" + tag + "\"],"
                + "item:{id:\"minecraft:paper\",count:1,"
                + "components:{\"minecraft:item_model\":\"" + model + "\"}},"
                + "transformation:{left_rotation:[0f,0f,0f,1f],"
                + "right_rotation:[0f,0f,0f,1f],translation:[0f,0f,0f],"
                + "scale:[" + fmt(size) + "f," + fmt(size) + "f," + fmt(size) + "f]},"
                + "brightness:{sky:15,block:15},view_range:" + viewRange + "f}");
        Text.send(sender, placedMessage);
        return true;
    }

    private static String labelOf(String tag) {
        return switch (tag) {
            case "bliss_globe" -> "globe";
            case "bliss_point" -> "blisspoint";
            default -> "emp";
        };
    }

    private final class GlobeCommand implements CommandManager.CommandHandler {
        @Override
        public boolean execute(CommandSender sender, String label, String[] args) {
            return placeDisplay(sender, args, 1.0, 2.5, "bliss_globe",
                    "skyboxes:globe", 4, PREFIX + " globe placed",
                    10, "cleared the globes near you");
        }
    }

    private final class BlissPointCommand implements CommandManager.CommandHandler {
        @Override
        public boolean execute(CommandSender sender, String label, String[] args) {
            return placeDisplay(sender, args, 1.7, 6.0, "bliss_point",
                    "skyboxes:bliss_point", 4, PREFIX + " bliss point placed",
                    15, "cleared the bliss points near you");
        }
    }

    private final class EmpCommand implements CommandManager.CommandHandler {
        @Override
        public boolean execute(CommandSender sender, String label, String[] args) {
            if (!(sender instanceof Player player)) return true;
            if (args.length > 0 && args[0].equalsIgnoreCase("clear")) {
                int count = emps.clear(player);
                Text.send(sender, PREFIX + " clearing " + count + " loaded emps near you");
                return true;
            }
            double size = 1.0;
            if (args.length > 0) {
                try { size = Double.parseDouble(args[0]); }
                catch (NumberFormatException ex) {
                    Text.send(sender, PREFIX + " &c/emp [size|clear]");
                    return true;
                }
            }
            if (!EmpDisplayRules.validSize(size)) {
                Text.send(sender, PREFIX + " &csize has to be 0.25-10");
                return true;
            }
            if (emps.place(player, size)) Text.send(sender, PREFIX + " emp placed");
            else Text.send(sender, PREFIX + " &cNo solid ground found within 30 blocks.");
            return true;
        }
    }

    // ------------------------------------------------------------------
    // join / quit
    // ------------------------------------------------------------------

    private final class SkyListener implements Listener {
        @EventHandler(priority = org.bukkit.event.EventPriority.MONITOR, ignoreCancelled = true)
        public void onEmpBlockPlace(org.bukkit.event.block.BlockPlaceEvent event) {
            if (emps != null) emps.blockChanged(event.getBlockPlaced().getLocation());
        }

        @EventHandler(priority = org.bukkit.event.EventPriority.MONITOR, ignoreCancelled = true)
        public void onEmpBlockBreak(org.bukkit.event.block.BlockBreakEvent event) {
            if (emps != null) emps.blockChanged(event.getBlock().getLocation());
        }

        @EventHandler
        public void onEmpEntitiesLoad(org.bukkit.event.world.EntitiesLoadEvent event) {
            if (emps != null) emps.entitiesLoaded(event.getEntities());
        }

        @EventHandler
        public void onEmpChunkLoad(org.bukkit.event.world.ChunkLoadEvent event) {
            if (emps != null) emps.chunkLoaded(event.getChunk());
        }

        @EventHandler(ignoreCancelled = true)
        public void onChunkUnload(org.bukkit.event.world.ChunkUnloadEvent event) {
            if (emps != null) emps.chunkUnloading(event.getChunk());
        }

        @EventHandler
        public void onJoin(PlayerJoinEvent event) {
            Player p = event.getPlayer();
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!p.isOnline()) {
                    return; // bare condition: player is online
                }
                killSky(p);
                backSky(p);
            }, 20L);
        }

        @EventHandler
        public void onQuit(PlayerQuitEvent event) {
            killSky(event.getPlayer());
        }
    }
}
