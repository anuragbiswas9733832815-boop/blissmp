package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import com.blissmp.commands.CommandManager;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** Simplified Awakening ritual. The input stays in its slot until the final replacement. */
final class AwakeningRitual implements Listener {
    private static final int DURATION = 646;
    private static final String CLAIM = "AwakeningCommitClaim::";
    private static final NamespacedKey AWAKENED = new NamespacedKey("bliss", "awakened_gold_gem");
    private final BlissMP plugin;
    private final java.util.Set<UUID> uncertain = new java.util.HashSet<>();
    private final java.util.Set<PlayerDropItemEvent> claimedDrops =
            java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
    private BukkitTask task;
    private UUID owner;
    private ItemStack input;
    private int slot;
    private int elapsed;
    private Location center;
    private List<Location> shrines;
    private ItemDisplay ritualDisplay;
    private final ItemDisplay[] orbitDisplays = new ItemDisplay[8];
    private final ItemStack[] orbitIcons = new ItemStack[8];
    private Location displayOrigin;
    private boolean visualFailed;

    AwakeningRitual(BlissMP plugin) { this.plugin = plugin; }

    void enable() {
        Bukkit.getPluginManager().registerEvents(this, plugin);
        plugin.getCommands().register(new CommandManager.CommandHandler() {
            @Override public boolean execute(CommandSender sender, String label, String[] args) {
                if (!sender.isOp()) { Text.send(sender, "&cYou do not have permission."); return true; }
                if (!(sender instanceof Player p)) { Text.send(sender, "&cThis command requires a player."); return true; }
                command(p, args); return true;
            }
            @Override public List<String> tabComplete(CommandSender sender, String label, String[] args) {
                if (!sender.isOp()) return List.of();
                if (args.length == 1) return CommandManager.filter(List.of("center", "shrine", "status", "test", "stop", "reset", "review", "clear"), args[0]);
                if (args.length == 2 && args[0].equalsIgnoreCase("shrine")) return CommandManager.filter(AwakeningRitualMotion.GEMS, args[1]);
                if (args.length == 2 && (args[0].equalsIgnoreCase("review") || args[0].equalsIgnoreCase("clear"))) {
                    java.util.Set<String> ids = new java.util.TreeSet<>(Vars.childKeys(CLAIM + "*"));
                    for (UUID id : uncertain) ids.add(id.toString());
                    return CommandManager.filter(new ArrayList<>(ids), args[1]);
                }
                if (args.length == 3 && args[0].equalsIgnoreCase("clear")) return CommandManager.filter(List.of("confirm"), args[2]);
                return List.of();
            }
        }, "awakeningritual", "awr");
    }

    void disable() { stop(false); claimedDrops.clear(); HandlerList.unregisterAll(this); }

    private void command(Player p, String[] args) {
        if (args.length == 0 || args.length > 3) { help(p); return; }
        String action = args[0].toLowerCase(Locale.ROOT);
        if (args.length == 3 && !action.equals("clear")) { help(p); return; }
        String arg = args.length >= 2 ? args[1].toLowerCase(Locale.ROOT) : "";
        World w = AwakeningShrines.world();
        switch (action) {
            case "review" -> {
                if (args.length == 1) {
                    java.util.Set<String> ids = new java.util.TreeSet<>(Vars.childKeys(CLAIM + "*"));
                    for (UUID id : uncertain) ids.add(id.toString());
                    Text.send(p, "&6Unresolved Awakening commits: &f" + ids.size());
                    ids.stream().limit(40).forEach(id -> Text.send(p, "&7- &f" + id));
                    if (ids.size() > 40) Text.send(p, "&7Only the first 40 are shown.");
                    Text.send(p, "&7Use /awr review <uuid> for details.");
                    return;
                }
                UUID id = parseUuid(arg);
                if (id == null || !hasClaim(id)) { Text.send(p, "&cNo unresolved claim for that UUID."); return; }
                String value = Vars.getString(CLAIM + id);
                Text.send(p, "&eUnresolved Awakening commit for &f" + id);
                Text.send(p, "&7Claim: &f" + (value == null ? "memory-only; slot unknown" : value));
                Text.send(p, "&cInspect the player's inventory, saved data and nearby drops before /awr clear <uuid> confirm. Clearing does not restore or grant an item.");
            }
            case "clear" -> {
                UUID id = parseUuid(arg);
                if (args.length != 3 || !args[2].equalsIgnoreCase("confirm") || id == null) {
                    Text.send(p, "&cUsage: /awr clear <uuid> confirm"); return;
                }
                if (!hasClaim(id)) { Text.send(p, "&cNo unresolved claim for that UUID."); return; }
                try {
                    Vars.delete(CLAIM + id);
                    if (Vars.isSet(CLAIM + id)) { Text.send(p, "&cClaim could not be cleared; inspect the log and retry."); return; }
                    uncertain.remove(id);
                    Text.send(p, "&eClaim cleared. No items were restored or granted; the player may attempt the ritual again.");
                } catch (RuntimeException ex) {
                    Text.send(p, "&cClaim could not be cleared. Check the log.");
                    plugin.getLogger().warning("Failed to clear Awakening claim for " + id + ": " + ex);
                }
            }
            case "center" -> {
                if (!arg.isEmpty() || w == null || !p.getWorld().equals(w)) { Text.send(p, "&cStand in the Awakening world to set the ritual center."); return; }
                Vars.set("bcfg::awakening::ritualCenter", p.getLocation().clone());
                Text.send(p, "&aRitual center set.");
            }
            case "shrine" -> {
                if (!AwakeningRitualMotion.GEMS.contains(arg) || w == null || !p.getWorld().equals(w)) { Text.send(p, "&cStand in the Awakening world and use /awr shrine <gem>."); return; }
                Block target = p.getTargetBlockExact(50);
                Vars.set("bcfg::awakening::shrine::" + arg, target == null ? p.getLocation().clone() : target.getLocation().add(.5, .5, .5));
                Text.send(p, "&a" + arg + " ritual beam point saved.");
            }
            case "status" -> {
                if (!arg.isEmpty() || w == null || !p.getWorld().equals(w)) {
                    Text.send(p, "&cStand in the Awakening world and use /awr status."); return;
                }
                Location c = center(w);
                Text.send(p, "&6Ritual center: &f" + pointText(c));
                List<ShrinePoint> points = shrinePoints(w, c);
                for (int i = 0; i < points.size(); i++) {
                    ShrinePoint point = points.get(i);
                    Text.send(p, "&e" + AwakeningRitualMotion.GEMS.get(i) + " &7(" + point.source() + "): &f" + pointText(point.location()));
                }
            }
            case "test" -> { if (!arg.isEmpty()) { help(p); return; } start(p, p.getInventory().getHeldItemSlot(), null, p.getEyeLocation()); }
            case "stop" -> {
                if (!arg.isEmpty()) { help(p); return; }
                if (owner == null) Text.send(p, "&7No ritual is active.");
                else { stop(true); Text.send(p, "&eRitual stopped; its input was never removed."); }
            }
            case "reset" -> {
                if (!arg.isEmpty()) { help(p); return; }
                Vars.delete("bcfg::awakening::ritualCenter");
                Vars.deletePrefix("bcfg::awakening::shrine::");
                Text.send(p, "&eRitual center and beam overrides reset.");
            }
            default -> help(p);
        }
    }

    private static void help(Player p) {
        Text.send(p, "&6/awr center | shrine <gem> | status | test | stop | reset | review [uuid] | clear <uuid> confirm");
    }
    private static UUID parseUuid(String text) {
        try { return UUID.fromString(text); } catch (IllegalArgumentException ex) { return null; }
    }
    private boolean hasClaim(UUID id) { return uncertain.contains(id) || Vars.isSet(CLAIM + id); }
    private static String pointText(Location at) {
        return String.format(Locale.ROOT, "%.1f, %.1f, %.1f", at.getX(), at.getY(), at.getZ());
    }

    private static boolean validInput(ItemStack item) {
        if (item == null) return false;
        return AwakeningShrineRules.ritualInput(Bliss.isGoldGem(item), Bliss.isAwakenedGoldGem(item),
                item.getAmount(), Bliss.goldGemField(item, "harvested"));
    }

    private static Location center(World w) {
        Location configured = Vars.getLocation("bcfg::awakening::ritualCenter");
        if (configured != null && w.equals(configured.getWorld())) return configured.clone();
        Location arrival = Vars.getLocation("aw::arrival");
        return new Location(w, .5, arrival != null && w.equals(arrival.getWorld()) ? arrival.getY() + 7 : 70, .5);
    }

    private record ShrinePoint(Location location, String source, ItemStack icon) { }

    private static List<ShrinePoint> shrinePoints(World world, Location center) {
        List<Object> raw = Vars.getList("bcfg::awakening::spots::*");
        Map<String, ShrinePoint> found = new HashMap<>();
        // Explicit overrides and our managed pedestal positions take priority.
        for (String gem : AwakeningRitualMotion.GEMS) {
            Location point = Vars.getLocation("bcfg::awakening::shrine::" + gem);
            if (point != null && world.equals(point.getWorld())) found.put(gem, new ShrinePoint(point.clone(), "manual", null));
            if (found.containsKey(gem) || raw == null) continue;
            for (int j = 0; j < raw.size(); j++) {
                AwakeningShrineRules.Spot spot = AwakeningShrineRules.parse(String.valueOf(raw.get(j)));
                if (spot == null || !spot.gem().equals(gem)) continue;
                String name = "awgem" + (j + 1);
                if (!Vars.getBool("awakening.shrineowned::" + name, false)) continue;
                Location placed = Vars.getLocation("gemshrine.loc::" + name);
                if (placed != null && world.equals(placed.getWorld())) {
                    found.put(gem, new ShrinePoint(placed.clone().add(0, 3, 0), "managed", null));
                    break;
                }
            }
        }
        // The Skript also recognizes existing item displays and shrine-tagged displays.
        // Bukkit only inspects loaded entities; this does not force-load shrine chunks.
        var nearby = world.getNearbyEntities(center, 70, 50, 70,
                entity -> entity instanceof Display && entity.isValid());
        for (Entity entity : nearby) {
            if (!(entity instanceof ItemDisplay display) || entity.getScoreboardTags().contains("bliss_awr")) continue;
            String gem = Bliss.getGem(display.getItemStack());
            if (AwakeningShrineRules.displayGem(gem)) {
                ShrinePoint existing = found.get(gem);
                if (existing == null) {
                    found.put(gem, new ShrinePoint(entity.getLocation(), "gem display", display.getItemStack().clone()));
                } else if (existing.icon() == null) {
                    found.put(gem, new ShrinePoint(existing.location(), existing.source(), display.getItemStack().clone()));
                }
            }
        }
        for (Entity entity : nearby) {
            if (entity.getScoreboardTags().contains("bliss_awr")) continue;
            for (String gem : AwakeningRitualMotion.GEMS) {
                if (!found.containsKey(gem) && AwakeningShrineRules.taggedShrine(entity.getScoreboardTags(), gem)) {
                    found.put(gem, new ShrinePoint(entity.getLocation(), "tagged display", null));
                }
            }
        }
        List<ShrinePoint> result = new ArrayList<>();
        for (int i = 0; i < AwakeningRitualMotion.GEMS.size(); i++) {
            String gem = AwakeningRitualMotion.GEMS.get(i);
            ShrinePoint point = found.get(gem);
            if (point == null) {
                double a = Math.toRadians(i * 45 + 22.5);
                point = new ShrinePoint(center.clone().add(15 * Math.cos(a), -2, 15 * Math.sin(a)), "fallback", null);
            }
            result.add(point);
        }
        return result;
    }

    private void start(Player p, int itemSlot, ItemStack expected, Location from) {
        if (owner != null) { Text.send(p, "&cAn Awakening ritual is already active."); return; }
        if (hasClaim(p.getUniqueId())) {
            Text.send(p, "&cAn earlier Awakening result needs operator review before another attempt."); return;
        }
        World w = AwakeningShrines.world();
        if (w == null || !w.equals(p.getWorld())) { Text.send(p, "&cYou must be in the Awakening world."); return; }
        Location c = center(w);
        if (p.getLocation().distanceSquared(c) > 45 * 45) { Text.send(p, "&cMove within 45 blocks of the ritual center."); return; }
        ItemStack held = p.getInventory().getItem(itemSlot);
        if (!validInput(held) || (expected != null && !held.equals(expected))) {
            Text.send(p, "&cHold one dormant Gold Gem with all eight fragments harvested."); return;
        }
        List<ShrinePoint> resolved = shrinePoints(w, c);
        List<Location> points = resolved.stream().map(ShrinePoint::location).toList();
        for (int i = 0; i < orbitIcons.length; i++) {
            ItemStack icon = resolved.get(i).icon();
            orbitIcons[i] = icon == null ? null : icon.clone();
        }
        owner = p.getUniqueId(); slot = itemSlot; input = held.clone(); center = c; shrines = points; elapsed = 0;
        displayOrigin = from.clone();
        visualFailed = false;
        try {
            ritualDisplay = w.spawn(displayOrigin, ItemDisplay.class, display -> {
                display.setPersistent(false);
                display.addScoreboardTag("bliss_awr");
                display.setItemStack(input);
                display.setBillboard(Display.Billboard.VERTICAL);
                display.setBrightness(new Display.Brightness(15, 15));
                display.setTeleportDuration(1);
                setDisplayScale(display, .7);
            });
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("Awakening ritual display unavailable: " + ex.getMessage());
        }
        try {
            ritualSound("block.beacon.activate", 2f, .7f);
            ritualSound("froggers:ritual.riser_start", 1.6f, 1f);
            ritualSound("block.amethyst_block.resonate", 2f, .6f);
        } catch (RuntimeException ex) { plugin.getLogger().warning("Awakening opening sound failed: " + ex); }
        try { task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 2L); }
        catch (RuntimeException ex) {
            stop(false);
            plugin.getLogger().warning("Awakening ritual could not start: " + ex);
            Text.send(p, "&cThe ritual could not start; no item was consumed.");
            return;
        }
        Text.send(p, "&6Awakening started. Keep the gem in its slot and stay within 45 blocks.");
    }

    private void tick() {
        Player p = Bukkit.getPlayer(owner);
        if (p == null || !p.isOnline() || p.isDead() || !p.getWorld().equals(center.getWorld())
                || p.getLocation().distanceSquared(center) > 45 * 45
                || !input.equals(p.getInventory().getItem(slot))) { stop(true); return; }
        elapsed += 2;
        World world = center.getWorld();
        if (!visualFailed) {
            try {
                updateDisplay(p);
                if (elapsed >= 312) clearOrbitDisplays();
                if (world.isChunkLoaded(center.getBlockX() >> 4, center.getBlockZ() >> 4)) {
                    if (elapsed % 4 == 0) world.spawnParticle(Particle.END_ROD, center, 4, .4, .4, .4, .01);
                    drawShrineSequence(world);
                    drawOrbitAndMilestones(world);
                    drawPhases(world);
                }
            } catch (RuntimeException ex) {
                // Visual failures must never strand the input or prevent the final slot replacement.
                visualFailed = true;
                plugin.getLogger().warning("Awakening ritual visuals stopped: " + ex.getMessage());
                clearRitualDisplay();
                clearOrbitDisplays();
            }
        }
        if (elapsed < DURATION) return;
        ItemStack reward;
        try { reward = awaken(input); }
        catch (RuntimeException ex) {
            plugin.getLogger().warning("Could not prepare Awakening reward for " + p.getUniqueId() + ": " + ex);
            stop(false);
            Text.send(p, "&cThe Awakening reward could not be prepared; no item was consumed.");
            return;
        }
        UUID id = p.getUniqueId();
        int destination = slot;
        String key = CLAIM + id;
        String token = "slot=" + destination + ",attempt=" + UUID.randomUUID();
        AwakeningCommit.Result result = AwakeningCommit.apply(new AwakeningCommit.Access<ItemStack>() {
            @Override public boolean claimed() { return hasClaim(id); }
            @Override public String claim() { return Vars.getString(key); }
            @Override public void claim(String value) { Vars.set(key, value); }
            @Override public void clearClaim() { Vars.delete(key); }
            @Override public ItemStack read() { return p.getInventory().getItem(destination); }
            @Override public void write(ItemStack item) { p.getInventory().setItem(destination, item.clone()); }
        }, input, reward, token);
        if (result == AwakeningCommit.Result.REVIEW) uncertain.add(id);
        Location visualCenter = center.clone();
        boolean showFinalVisual = !visualFailed;
        stop(false); // Never retry an attempted write automatically.
        switch (result) {
            case SUCCESS -> {
                Text.send(p, "&6Your Gold Gem has awakened!");
                try { finishVisual(p, visualCenter, showFinalVisual); }
                catch (RuntimeException ex) { plugin.getLogger().warning("Awakening completion visual failed: " + ex); }
            }
            case CHANGED -> Text.send(p, "&eThe input changed; no Awakening replacement was attempted.");
            case BLOCKED -> Text.send(p, "&cAn earlier Awakening result needs operator review.");
            case PREPARE_FAILED -> {
                plugin.getLogger().warning("Awakening commit preparation failed for " + id + "; no inventory write was attempted.");
                Text.send(p, "&cThe Awakening commit could not be prepared; no inventory write was attempted. Ask an operator to review any claim.");
            }
            case REVIEW -> {
                plugin.getLogger().warning("Unconfirmed Awakening commit for " + id + " (" + token + "); inspect before clearing the claim.");
                Text.send(p, "&cThe Awakening result is uncertain. Do not retry; ask an operator to inspect your inventory and /awr review " + id + ".");
            }
        }
    }

    private void drawOrbitAndMilestones(World world) {
        if (AwakeningRitualMotion.orbitActive(elapsed)) {
            boolean spawnIcons = AwakeningRitualMotion.crosses(elapsed - 2, elapsed, 130);
            for (int i = 0; i < orbitIcons.length; i++) {
                AwakeningRitualMotion.Point offset = AwakeningRitualMotion.orbit(elapsed, i);
                Location point = center.clone().add(offset.x(), offset.y(), offset.z());
                if (!world.isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4)) {
                    if (orbitDisplays[i] != null) { orbitDisplays[i].remove(); orbitDisplays[i] = null; }
                    continue;
                }
                if (spawnIcons && orbitIcons[i] != null) {
                    try {
                        ItemStack icon = orbitIcons[i];
                        orbitDisplays[i] = world.spawn(point, ItemDisplay.class, display -> {
                            display.setItemStack(icon);
                            display.setBillboard(Display.Billboard.CENTER);
                            display.setBrightness(new Display.Brightness(15, 15));
                            display.setTeleportDuration(1);
                            display.setPersistent(false);
                            display.addScoreboardTag("bliss_awr");
                            setDisplayScale(display, .32);
                        });
                    } catch (RuntimeException ex) {
                        plugin.getLogger().warning("Awakening orbit display unavailable: " + ex.getMessage());
                    }
                }
                ItemDisplay display = orbitDisplays[i];
                if (display != null && display.isValid()) {
                    try {
                        if (!display.teleport(point)) { display.remove(); orbitDisplays[i] = null; }
                    } catch (RuntimeException ex) {
                        display.remove(); orbitDisplays[i] = null;
                        plugin.getLogger().warning("Awakening orbit display stopped: " + ex.getMessage());
                    }
                } else {
                    orbitDisplays[i] = null;
                    Particle.DustOptions dust = new Particle.DustOptions(Color.fromRGB(AwakeningRitualMotion.color(i)), 1.1f);
                    world.spawnParticle(Particle.DUST, point, 3, .05, .05, .05, 0, dust, true);
                }
            }
        }
        if (AwakeningRitualMotion.crosses(elapsed - 2, elapsed, 130)) {
            ritualSound("block.amethyst_cluster.place", 1.6f, 1.2f);
            ritualSound("block.beacon.power_select", 1.2f, 1.5f);
        }
        if (AwakeningRitualMotion.crosses(elapsed - 2, elapsed, 196))
            ritualSound("froggers:ritual.impact_resonance", 2f, 1f);
        if (AwakeningRitualMotion.crosses(elapsed - 2, elapsed, 300)) {
            ritualSound("froggers:ritual.explosion_2", 2f, 1f);
            burst(world, 70, 2, 0xffd26e);
        }
        if (AwakeningRitualMotion.crosses(elapsed - 2, elapsed, 312)
                || AwakeningRitualMotion.crosses(elapsed - 2, elapsed, 480)) {
            world.spawnParticle(Particle.DUST, center, 100, 1.4, 1.4, 1.4, 0,
                    new Particle.DustOptions(Color.fromRGB(255, 235, 190), 1.8f), true);
            ritualSound("froggers:ritual.gem.gem_explosion", 2f, 1f);
        }
        if (AwakeningRitualMotion.crosses(elapsed - 2, elapsed, 394)) {
            ritualSound("froggers:ritual.explosion.peak", 2f, 1f);
            burst(world, 90, 3, 0xfffceb);
        }
        if (AwakeningRitualMotion.crosses(elapsed - 2, elapsed, 480))
            ritualSound("froggers:ritual.explosion.peak", 2f, 1.1f);
        if (AwakeningRitualMotion.crosses(elapsed - 2, elapsed, 455))
            ritualSound("froggers:ritual.heavy_implosion", 2f, 1f);
    }

    private void drawPhases(World world) {
        if (AwakeningRitualMotion.crosses(elapsed - 2, elapsed, 56)) {
            ritualSound("froggers:ritual.big_impact_3", 2f, 1f);
            ritualSound("froggers:ritual.gemambient1", 1.8f, 1f);
            burst(world, 60, 1.5, 0xfffceb);
        }
        if (AwakeningRitualMotion.crosses(elapsed - 2, elapsed, 70)) {
            ritualSound("froggers:ritual.gemambient2", 1.6f, 1f);
            ritualSound("froggers:ritual.cage.ambient", 1.4f, 1f);
        }
        if (elapsed >= 316 && elapsed <= 392 && (elapsed - 316) % 20 == 0) {
            ritualSound("entity.warden.heartbeat", 2f, 1f);
            ritualSound("froggers:heartbeat", 1.4f, 1f);
        }
        if (AwakeningRitualMotion.crosses(elapsed - 2, elapsed, 600))
            ritualSound("froggers:ritual.gemambient1", 1.6f, 1.2f);
        // Render at most once per four ticks; no generated point force-loads a chunk.
        if (elapsed % 4 != 0) return;
        if (elapsed >= 58 && elapsed <= 64)
            shell(world, .6 + (elapsed - 58) / 6.0 * 2.2, 0xf0ba40, 36);
        if (AwakeningRitualMotion.shellPhase(elapsed))
            shell(world, AwakeningRitualMotion.shellRadius(elapsed), 0xf0ba40, 36);
        if (elapsed >= 196 && elapsed <= 202)
            shell(world, 2 + (elapsed - 196) / 6.0 * 4, 0xffd26e, 36);
        if (elapsed >= 455 && elapsed <= 462)
            shell(world, 7 - (elapsed - 455) / 7.0 * 6.5, 0x966014, 36);
        if (AwakeningRitualMotion.ringPhase(elapsed)) {
            boolean finalRing = elapsed >= 570;
            ring(world, finalRing ? 1.3 : 1.7, finalRing ? 70 : 18,
                    elapsed * (finalRing ? 4 : 3), 0xffffff);
        }
        if (AwakeningRitualMotion.trailsPhase(elapsed)) {
            for (int gem = 0; gem < 8; gem++) {
                Particle.DustOptions dust = dust(AwakeningRitualMotion.color(gem), 1.1f);
                for (int trail = 1; trail <= 2; trail++) {
                    for (int segment = 0; segment < 8; segment += 2) {
                        AwakeningRitualMotion.Point point = AwakeningRitualMotion.trail(elapsed, gem, trail, segment);
                        dustPoint(world, point.x(), point.y(), point.z(), dust);
                    }
                }
            }
        }
        if (AwakeningRitualMotion.vortexPhase(elapsed)) {
            Particle.DustOptions gold = dust(0xf0ba40, 1.2f);
            // Bounded spiral approximation of the source's randomized gold vortex.
            for (int i = 0; i < 24; i++) {
                double radius = 1 + (i % 9);
                double angle = Math.toRadians(i * 137.5 + elapsed * 6 + 120 / radius);
                dustPoint(world, radius * Math.cos(angle), -3 + (i % 8), radius * Math.sin(angle), gold);
            }
            world.spawnParticle(Particle.DUST, center, 6, .8, .8, .8, 0, dust(0xffd26e, 2.4f), true);
            world.spawnParticle(Particle.WAX_ON, center, 6, 5, 3, 5, 0, null, true);
        }
        if (AwakeningRitualMotion.rainPhase(elapsed)) {
            world.spawnParticle(Particle.FALLING_DUST, center.clone().add(0, 6, 0), 8, 10, 1.5, 10, 0,
                    Material.GOLD_BLOCK.createBlockData(), true);
            world.spawnParticle(Particle.DUST, center.clone().add(0, -2, 0), 6, 7, 3, 7, 0, dust(0xf0ba40, 1.2f), true);
            if (AwakeningRitualMotion.rainWax(elapsed))
                world.spawnParticle(Particle.WAX_ON, center, 4, 6, 3, 6, 0, null, true);
            shell(world, 1, 0xf0ba40, 16);
        }
        if (AwakeningRitualMotion.finalRingRod(elapsed))
            world.spawnParticle(Particle.END_ROD, center, 1, .6, .6, .6, .01, null, true);
    }

    private static Particle.DustOptions dust(int rgb, float size) {
        return new Particle.DustOptions(Color.fromRGB(rgb), size);
    }

    private void burst(World world, int count, double spread, int rgb) {
        world.spawnParticle(Particle.DUST, center, count, spread, spread, spread, 0, dust(rgb, 1.8f), true);
    }

    private void shell(World world, double radius, int rgb, int count) {
        Particle.DustOptions dust = dust(rgb, 1.2f);
        for (int i = 0; i < count; i++) {
            double y = 1 - 2 * (i + .5) / count;
            double r = Math.sqrt(1 - y * y);
            double angle = i * 2.399963229728653;
            dustPoint(world, radius * r * Math.cos(angle), radius * y, radius * r * Math.sin(angle), dust);
        }
    }

    private void ring(World world, double radius, double tiltDegrees, double spinDegrees, int rgb) {
        Particle.DustOptions dust = dust(rgb, .7f);
        double tilt = Math.toRadians(tiltDegrees), spin = Math.toRadians(spinDegrees);
        for (int i = 0; i < 24; i++) {
            double angle = Math.PI * 2 * i / 24;
            double x = radius * Math.cos(angle), z = radius * Math.sin(angle);
            double y = z * Math.sin(tilt);
            z *= Math.cos(tilt);
            dustPoint(world, x * Math.cos(spin) - z * Math.sin(spin), y,
                    x * Math.sin(spin) + z * Math.cos(spin), dust);
        }
    }

    private void dustPoint(World world, double x, double y, double z, Particle.DustOptions dust) {
        Location point = center.clone().add(x, y, z);
        if (world.isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4))
            world.spawnParticle(Particle.DUST, point, 1, 0, 0, 0, 0, dust, true);
    }

    private void clearOrbitDisplays() {
        for (int i = 0; i < orbitDisplays.length; i++) {
            if (orbitDisplays[i] != null) {
                ItemDisplay display = orbitDisplays[i]; orbitDisplays[i] = null;
                try { display.remove(); } catch (RuntimeException ex) { plugin.getLogger().warning("Could not remove Awakening orbit display: " + ex); }
            }
        }
    }

    private void drawShrineSequence(World world) {
        if (elapsed < 206 || elapsed > 300) return;
        for (int i = 0; i < shrines.size(); i++) {
            Location shrine = shrines.get(i);
            double shrineDistance = shrine.distanceSquared(center);
            if (!Double.isFinite(shrineDistance) || shrineDistance > 128 * 128) continue;
            if (AwakeningRitualMotion.crosses(elapsed - 2, elapsed, AwakeningRitualMotion.beamStart(i))) {
                ritualSound("froggers:ritual.electric_impact_small", 1.2f, .8f + i * .08f);
            }
            if (AwakeningRitualMotion.crosses(elapsed - 2, elapsed, AwakeningRitualMotion.beamEnd(i))) {
                ritualSound("froggers:ritual.smallerimpct", 1.4f, .9f + i * .06f);
                ritualSound("block.respawn_anchor.charge", 1f, 1.2f + i * .05f);
            }
            Particle.DustOptions dust = new Particle.DustOptions(Color.fromRGB(AwakeningRitualMotion.color(i)), 1.1f);
            if (AwakeningRitualMotion.beamActive(elapsed, i)) {
                AwakeningRitualMotion.Point orbit = AwakeningRitualMotion.orbit(elapsed, i);
                Location start = center.clone().add(orbit.x(), orbit.y(), orbit.z());
                double progress = AwakeningRitualMotion.beamProgress(elapsed, i);
                double length = start.distance(shrine);
                int count = AwakeningRitualMotion.beamSegments(length, progress);
                if (count == 0) continue;
                for (int n = 0; n <= count; n++) {
                    double t = AwakeningRitualMotion.beamFraction(n, count, progress);
                    Location point = beamPoint(start, shrine, t);
                    if (loaded(world, point)) world.spawnParticle(Particle.DUST, point,
                            2, .06, .06, .06, 0, dust, true);
                }
                if (AwakeningRitualMotion.beamTipVisible(progress)) {
                    Location tip = beamPoint(start, shrine, progress);
                    if (loaded(world, tip)) world.spawnParticle(Particle.DUST, tip, 5, .12, .12, .12, 0,
                            new Particle.DustOptions(Color.fromRGB(AwakeningRitualMotion.color(i)), 1.8f), true);
                }
                if (AwakeningRitualMotion.beamSpark(ThreadLocalRandom.current().nextInt(100))) {
                    Location spark = beamPoint(start, shrine, ThreadLocalRandom.current().nextDouble() * progress);
                    if (loaded(world, spark)) world.spawnParticle(Particle.END_ROD, spark, 1, .05, .05, .05, .005, null, true);
                }
            } else if (elapsed % 4 == 0 && AwakeningRitualMotion.swirlActive(elapsed, i)
                    && world.isChunkLoaded(shrine.getBlockX() >> 4, shrine.getBlockZ() >> 4)) {
                int age = elapsed - AwakeningRitualMotion.beamEnd(i);
                drawShrineSwirl(world, shrine, dust, age);
                world.spawnParticle(Particle.END_ROD, shrine, 2, .6, .6, .6, .02, null, true);
            }
        }
    }

    private static Location beamPoint(Location start, Location end, double fraction) {
        return start.clone().add((end.getX() - start.getX()) * fraction,
                (end.getY() - start.getY()) * fraction, (end.getZ() - start.getZ()) * fraction);
    }

    private static boolean loaded(World world, Location point) {
        return world.isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4);
    }

    private static void drawShrineSwirl(World world, Location center, Particle.DustOptions dust, int age) {
        double radius = .9 + Math.min(1, age / 6.0) * .5;
        for (int ring = 0; ring < 3; ring++) {
            double tilt = Math.toRadians(62 + ring * 22);
            double spin = Math.toRadians(age * 26 + ring * 120);
            double r = radius + ring * .15;
            for (int point = 0; point < 12; point++) {
                double angle = Math.toRadians(point * 30.0);
                double x = r * Math.cos(angle), z = r * Math.sin(angle);
                double y = z * Math.sin(tilt);
                z *= Math.cos(tilt);
                world.spawnParticle(Particle.DUST, center.getX() + x * Math.cos(spin) - z * Math.sin(spin),
                        center.getY() + y, center.getZ() + x * Math.sin(spin) + z * Math.cos(spin),
                        1, 0, 0, 0, 0, dust, true);
            }
        }
    }

    private void ritualSound(String key, float volume, float pitch) {
        ritualSoundAt(center, key, volume, pitch);
    }

    private static void ritualSoundAt(Location center, String key, float volume, float pitch) {
        for (Player viewer : center.getWorld().getPlayers()) {
            if (viewer.getLocation().distanceSquared(center) <= 120 * 120) {
                viewer.playSound(viewer.getLocation(), key, volume, pitch);
            }
        }
    }

    private void finishVisual(Player player, Location ritualCenter, boolean enabled) {
        if (!enabled || !player.isOnline() || !player.getWorld().equals(ritualCenter.getWorld())) return;
        Location eye = player.getEyeLocation();
        Location target = eye.clone().add(eye.getDirection().multiply(1.2));
        World world = target.getWorld();
        if (loaded(world, target)) {
            world.spawnParticle(Particle.DUST, target, 40, .7, .7, .7, 0, dust(0xffd26e, 2.4f), true);
            world.spawnParticle(Particle.DUST, target, 25, .9, .9, .9, 0, dust(0xffecbe, 3f), true);
            world.spawnParticle(Particle.END_ROD, target, 25, .2, .2, .2, .25, null, true);
        }
        ritualSoundAt(ritualCenter, "froggers:ritual.gem.gem_explosion", 1.4f, 1.3f);
        ritualSoundAt(ritualCenter, "entity.player.levelup", 1.2f, 1f);
    }

    private static void setDisplayScale(ItemDisplay display, double size) {
        float scale = (float) size;
        display.setTransformation(new Transformation(new Vector3f(), new Quaternionf(),
                new Vector3f(scale, scale, scale), new Quaternionf()));
    }

    private void updateDisplay(Player player) {
        if (ritualDisplay == null) return;
        try {
            if (!ritualDisplay.isValid()) { ritualDisplay = null; return; }
            Location position;
            if (elapsed <= 54) {
                double progress = AwakeningRitualMotion.arrival(elapsed);
                position = displayOrigin.clone().add(center.toVector().subtract(displayOrigin.toVector()).multiply(progress));
                position.add(0, AwakeningRitualMotion.arrivalArc(elapsed), 0);
            } else if (elapsed < 630) {
                position = center.clone().add(0, AwakeningRitualMotion.bob(elapsed), 0);
            } else {
                Location eye = player.getEyeLocation();
                Location target = eye.clone().add(eye.getDirection().multiply(1.2));
                double progress = AwakeningRitualMotion.departure(elapsed);
                position = center.clone().add(target.toVector().subtract(center.toVector()).multiply(progress));
            }
            if (!position.getWorld().isChunkLoaded(position.getBlockX() >> 4, position.getBlockZ() >> 4)) {
                clearRitualDisplay();
                return; // Visuals must not force-load chunks.
            }
            if (!ritualDisplay.teleport(position) || !position.getWorld().equals(ritualDisplay.getWorld())
                    || ritualDisplay.getLocation().distanceSquared(position) > .25) {
                clearRitualDisplay();
                return;
            }
            setDisplayScale(ritualDisplay, AwakeningRitualMotion.scale(elapsed));
            if (elapsed == 480) ritualDisplay.setItemStack(awaken(input));
            drawTravelTrail(position);
        } catch (RuntimeException ex) {
            clearRitualDisplay();
            plugin.getLogger().warning("Awakening ritual display stopped: " + ex.getMessage());
        }
    }

    private void drawTravelTrail(Location position) {
        boolean arrival = AwakeningRitualMotion.arrivalTrail(elapsed);
        if (!arrival && !AwakeningRitualMotion.departureTrail(elapsed)) return;
        World world = position.getWorld();
        Location rod = arrival ? position.clone().add(0, -.3, 0) : position;
        Location dustAt = arrival ? position.clone().add(0, -.4, 0) : position;
        world.spawnParticle(Particle.END_ROD, rod, 2, .12, .12, .12, .01, null, true);
        world.spawnParticle(Particle.DUST, dustAt, 3, .15, .2, .15, 0, dust(0xf0ba40, 1.2f), true);
        if (AwakeningRitualMotion.arrivalWax(elapsed))
            world.spawnParticle(Particle.WAX_ON, position, 2, .4, .4, .4, 0, null, true);
    }

    private static ItemStack awaken(ItemStack input) {
        ItemStack reward = input.clone();
        ItemMeta meta = reward.getItemMeta();
        List<Component> lore = meta.lore() == null ? new ArrayList<>() : new ArrayList<>(meta.lore());
        List<Component> updated = new ArrayList<>();
        for (Component line : lore) {
            String plain = Text.plain(line);
            if (plain.startsWith("agh:") || plain.startsWith("selected:")) continue;
            if (plain.contains("Dormant")) updated.add(line.replaceText(builder -> builder.matchLiteral("Dormant").replacement("Awakened")));
            else updated.add(line);
        }
        updated.add(Text.mm("&8agh:" + Bliss.goldGemField(input, "harvested")));
        updated.add(Text.mm("&8selected:"));
        meta.lore(updated);
        Bliss.setCustomModelData(meta, 4256);
        meta.getPersistentDataContainer().set(AWAKENED, PersistentDataType.BYTE, (byte) 1);
        reward.setItemMeta(meta);
        return reward;
    }

    private void clearRitualDisplay() {
        ItemDisplay display = ritualDisplay;
        ritualDisplay = null;
        if (display != null) {
            try { display.remove(); } catch (RuntimeException ex) { plugin.getLogger().warning("Could not remove Awakening ritual display: " + ex); }
        }
    }

    private void stop(boolean notify) {
        if (task != null) { task.cancel(); task = null; }
        clearRitualDisplay();
        clearOrbitDisplays();
        java.util.Arrays.fill(orbitIcons, null);
        displayOrigin = null;
        if (notify && owner != null) {
            Player p = Bukkit.getPlayer(owner);
            if (p != null && p.isOnline()) Text.send(p, "&eAwakening interrupted; no item was consumed.");
        }
        owner = null; input = null; center = null; shrines = null;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        Player p = event.getPlayer();
        ItemStack dropped = event.getItemDrop().getItemStack();
        if (!Bliss.isGoldGem(dropped) || Bliss.isAwakenedGoldGem(dropped)) return;
        World w = AwakeningShrines.world();
        if (w == null) { Text.send(p, "&cThe Awakening world is not loaded. Ask an operator to check /awakening status."); return; }
        if (!w.equals(p.getWorld())) { Text.send(p, "&cYou must be in the configured Awakening world to start this ritual."); return; }
        if (owner != null) { Text.send(p, "&cAn Awakening ritual is already active."); return; }
        if (hasClaim(p.getUniqueId())) { Text.send(p, "&cAn earlier Awakening result needs operator review before another attempt."); return; }
        if (!validInput(dropped)) { Text.send(p, "&cHold one dormant Gold Gem with all eight fragments harvested."); return; }
        if (p.getLocation().distanceSquared(center(w)) > 45 * 45) {
            Text.send(p, "&cMove within 45 blocks of the ritual center. An operator can check /awr status."); return;
        }
        int heldSlot = p.getInventory().getHeldItemSlot();
        ItemStack snapshot = dropped.clone();
        Location from = event.getItemDrop().getLocation().clone();
        claimedDrops.add(event);
        event.setCancelled(true);
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!p.isOnline() || Bukkit.getPlayer(p.getUniqueId()) != p) return;
            if (!event.isCancelled()) {
                Text.send(p, "&cThe drop cancellation was changed; Awakening did not start. Check your inventory before retrying.");
                return;
            }
            start(p, heldSlot, snapshot, from);
        });
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDropMonitor(PlayerDropItemEvent event) {
        if (claimedDrops.remove(event) || !event.isCancelled()) return;
        Player p = event.getPlayer();
        World w = AwakeningShrines.world();
        if (w == null || !w.equals(p.getWorld()) || owner != null || hasClaim(p.getUniqueId())
                || !validInput(event.getItemDrop().getItemStack())
                || p.getLocation().distanceSquared(center(w)) > 45 * 45) return;
        Text.send(p, "&cThe drop was blocked before Awakening could start. Ask an operator to check other drop-protection plugins.");
    }

    @EventHandler public void onQuit(PlayerQuitEvent event) {
        if (event.getPlayer().getUniqueId().equals(owner)) stop(false);
    }
}
