package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import com.blissmp.commands.CommandManager;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Text;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Updated harvest presentation, kept separate from existing configurable harvest outcomes. */
final class GoldHarvestVisuals {
    private static final int MAX_SESSIONS = 16;
    private final BlissMP plugin;
    private final List<Session> sessions = new ArrayList<>();
    private BukkitTask task;

    private static final class Ring {
        final Location center;
        final int start;
        final double maximum;
        Ring(Location center, int start, double maximum) { this.center = center; this.start = start; this.maximum = maximum; }
    }
    private static final class Session {
        final UUID attacker, victim;
        final String gem;
        final Location base;
        final Color color;
        final List<ItemDisplay> displays = new ArrayList<>();
        final List<Ring> rings = new ArrayList<>();
        int tick, ringCount;
        boolean particlesActive = true;
        Session(Player attacker, Player victim, String gem, Color color) {
            this.attacker = attacker.getUniqueId();
            this.victim = victim.getUniqueId();
            this.gem = gem;
            this.base = victim.getLocation().add(0, 2, 0);
            this.color = color;
        }
    }

    GoldHarvestVisuals(BlissMP plugin) { this.plugin = plugin; }

    void enable() {
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1, 1);
        plugin.getCommands().register(new CommandManager.CommandHandler() {
            @Override public boolean execute(org.bukkit.command.CommandSender sender, String label, String[] args) {
                if (!sender.isOp()) { Text.send(sender, "&cYou do not have permission."); return true; }
                if (!(sender instanceof Player player) || args.length != 1 || GoldShardModels.model(args[0], 1) < 0) {
                    Text.send(sender, "&cUsage: /" + label + " <strength|fire|speed|wealth|flux|astra|life|puff>");
                    return true;
                }
                if (!start(player, player, args[0].toLowerCase(Locale.ROOT), null)) Text.send(sender, "&cA harvest effect is already running or the effect limit was reached.");
                return true;
            }
            @Override public List<String> tabComplete(org.bukkit.command.CommandSender sender, String label, String[] args) {
                return sender.isOp() && args.length == 1 ? CommandManager.filter(GoldShardModels.GEMS, args[0]) : List.of();
            }
        }, "testharvest");
    }

    boolean start(Player attacker, Player victim, String gem, ItemStack harvested) {
        if (GoldShardModels.model(gem, 1) < 0 || sessions.size() >= MAX_SESSIONS || !attacker.getWorld().equals(victim.getWorld())) return false;
        for (Session existing : sessions) if (existing.victim.equals(victim.getUniqueId())) return false;
        Session session = new Session(attacker, victim, gem, color(gem));
        try {
            Object template = Vars.getTemp("-gem::" + gem + "::2::5");
            ItemStack visual = template instanceof ItemStack item && !item.getType().isAir() ? item.clone()
                    : harvested != null && !harvested.getType().isAir() ? harvested.clone() : GoldShardItems.create(gem, 4);
            visual.setAmount(1);
            session.displays.add(display(session.base, visual, session.color));
            session.rings.add(new Ring(session.base.clone().add(0, -.6, 0), 0, 1.5));
            sound(victim.getLocation(), "ritualvfx:start", 3f, 2f);
            sessions.add(session);
            return true;
        } catch (RuntimeException ex) {
            try { clear(session); } catch (RuntimeException cleanup) {
                plugin.getLogger().warning("Gold harvest visual cleanup failed: " + cleanup.getMessage());
            }
            plugin.getLogger().warning("Gold harvest visual could not start: " + ex.getMessage());
            return false;
        }
    }

    private static ItemDisplay display(Location location, ItemStack item, Color color) {
        return location.getWorld().spawn(location, ItemDisplay.class, entity -> {
            entity.setPersistent(false);
            entity.addScoreboardTag("blissmp_gold_harvest_fx");
            entity.setItemStack(item);
            entity.setBillboard(Display.Billboard.FIXED);
            entity.setGlowing(true);
            entity.setGlowColorOverride(color);
            entity.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(GoldHarvestTiming.LEFT_ROTATION_RADIANS, 0, 0, 1),
                    new Vector3f(2, 2, 2), new AxisAngle4f()));
        });
    }

    private void tick() {
        for (Iterator<Session> iterator = sessions.iterator(); iterator.hasNext();) {
            Session s = iterator.next();
            Player victim = Bukkit.getPlayer(s.victim), attacker = Bukkit.getPlayer(s.attacker);
            boolean removed = false;
            try {
                if (victim == null || !victim.isOnline() || attacker == null || !attacker.isOnline()
                        || !attacker.getWorld().equals(s.base.getWorld()) || !victim.getWorld().equals(s.base.getWorld())
                        || s.displays.stream().anyMatch(display -> !display.isValid())) {
                    iterator.remove(); removed = true;
                    clear(s);
                    continue;
                }
                frame(s, attacker, victim);
                if (++s.tick >= GoldHarvestTiming.DURATION) {
                    // Remove the session before attempting drops; failures must not duplicate shards on retry.
                    iterator.remove(); removed = true;
                    clear(s);
                    Location end = attacker.getLocation().add(0, 1, 0);
                    GoldRitualDeliveryReport report = GoldShardDelivery.drop(plugin, end, s.gem, 3, false);
                    if (!report.complete()) Text.send(attacker, "&cCould not confirm harvest shard stages "
                            + report.unconfirmed() + ". Check nearby drops and contact an administrator before replacing them.");
                }
            } catch (RuntimeException ex) {
                // An individual failed effect must not kill the shared scheduler or repeat rewards.
                if (!removed) iterator.remove();
                try { clear(s); } catch (RuntimeException cleanup) {
                    plugin.getLogger().warning("Gold harvest visual cleanup failed: " + cleanup.getMessage());
                }
                plugin.getLogger().warning("Gold harvest visual stopped: " + ex.getMessage());
                if (attacker != null && attacker.isOnline())
                    Text.send(attacker, "&cThe Gold harvest animation stopped; its remaining shard drops were not confirmed.");
            }
        }
    }

    private void frame(Session s, Player attacker, Player victim) {
        int tick = s.tick;
        if (tick < 80) {
            double rise = GoldHarvestTiming.rise(tick);
            s.displays.get(0).teleport(s.base.clone().add(0, rise, 0));
            if (GoldHarvestTiming.ringDue(tick, s.ringCount)) {
                s.ringCount++;
                s.rings.add(new Ring(s.base.clone().add(0, rise, 0), tick, 4.5));
                sound(victim.getLocation(), "ritualvfx:expand", 3f, 1f);
            }
            if (tick == 74) sound(victim.getLocation(), "ritualvfx:thirdring", 3f, 1f);
        }
        if (tick == 140) {
            Location at = s.displays.get(0).getLocation();
            clearDisplays(s);
            for (int i = 1; i <= 4; i++) s.displays.add(display(at, GoldShardItems.create(s.gem, i), s.color));
            sound(victim.getLocation(), "ritualvfx:rift", .3f, 1.8f);
        }
        if (tick < 300 && (tick < 140 || tick >= 170)) {
            for (int i = 0; i < s.displays.size(); i++) {
                float angle = (float) GoldHarvestTiming.wobble(tick, i * 1.3);
                s.displays.get(i).setTransformation(new Transformation(new Vector3f(),
                        new AxisAngle4f(GoldHarvestTiming.LEFT_ROTATION_RADIANS, 0, 0, 1),
                        new Vector3f(2, 2, 2), new AxisAngle4f(angle, 1, 0, 0)));
            }
        }
        if (tick == 200) sound(victim.getLocation(), "ritualvfx:buildupstart", 3f, 1f);
        if (tick == 294) sound(victim.getLocation(), "ritualvfx:buildupend", 3f, 1f);
        if (tick == 300) {
            try { s.base.getWorld().strikeLightningEffect(attacker.getLocation().add(0, 1, 0)); }
            catch (RuntimeException ex) { plugin.getLogger().warning("Gold harvest lightning visual failed: " + ex.getMessage()); }
            s.rings.add(new Ring(s.base.clone(), tick, 6.5));
        }
        if (tick > 320) {
            double progress = GoldHarvestTiming.descent(tick);
            Location from = s.base.clone().add(0, GoldHarvestTiming.rise(79), 0);
            Location to = attacker.getLocation().add(0, 1, 0);
            Location at = from.clone().add(to.toVector().subtract(from.toVector()).multiply(progress));
            float scale = (float) (2 - 1.7 * progress);
            for (ItemDisplay display : s.displays) {
                display.teleport(at);
                display.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(GoldHarvestTiming.LEFT_ROTATION_RADIANS, 0, 0, 1),
                        new Vector3f(scale, scale, scale), new AxisAngle4f()));
            }
        }
        if (s.particlesActive) {
            try {
                if (s.ringCount < 2 && tick % 10 == 0) drawCrosshair(s);
                drawRings(s);
                if (tick >= 299 && tick <= 325) drawShardRays(s, attacker.getLocation().add(0, 1, 0));
            } catch (RuntimeException ex) {
                s.particlesActive = false;
                s.rings.clear();
                plugin.getLogger().warning("Gold harvest particles stopped: " + ex.getMessage());
            }
        }
    }

    private static void drawCrosshair(Session s) {
        Location center = s.base.clone().add(0, -.6, 0);
        Particle.DustOptions dust = new Particle.DustOptions(s.color, .8f);
        particle(center, Particle.DUST, dust);
        for (int i = 1; i <= 4; i++) {
            double distance = i * .3;
            for (int axis = 0; axis < 4; axis++) {
                double x = axis == 0 ? distance : axis == 1 ? -distance : 0;
                double z = axis == 2 ? distance : axis == 3 ? -distance : 0;
                particle(center.clone().add(x, 0, z), Particle.DUST, dust);
            }
        }
    }

    private static void drawShardRays(Session s, Location target) {
        Location start = s.base.clone().add(0, GoldHarvestTiming.rise(79), 0);
        Particle.DustOptions dust = new Particle.DustOptions(Color.fromRGB(180, 80, 255), 1.6f);
        for (int ray = 1; ray <= 5; ray++) {
            double angle = Math.toRadians(ray * 72);
            for (int trail = 1; trail <= 8; trail++) {
                double q = GoldHarvestTiming.shardProgress(s.tick, trail);
                if (q < 0) continue;
                double ease = GoldHarvestTiming.smoothstep(q);
                double bow = 2.5 * Math.sin(Math.PI * q);
                Location point = start.clone().add(
                        (target.getX() - start.getX()) * ease + Math.cos(angle) * bow,
                        (target.getY() - start.getY()) * ease + 1.2 * Math.sin(Math.PI * q),
                        (target.getZ() - start.getZ()) * ease + Math.sin(angle) * bow);
                particle(point, Particle.DUST, dust);
            }
        }
    }

    private static void drawRings(Session s) {
        for (Iterator<Ring> iterator = s.rings.iterator(); iterator.hasNext();) {
            Ring ring = iterator.next();
            double radius = .3 + (s.tick - ring.start) * .3;
            if (radius > ring.maximum) { iterator.remove(); continue; }
            Particle.DustOptions dust = new Particle.DustOptions(s.color, 2.2f);
            for (int i = 0; i < 48; i++) {
                var offset = GoldHarvestTiming.ringPoint(i, radius);
                Location point = ring.center.clone().add(offset.x(), 0, offset.z());
                particle(point, Particle.END_ROD, null);
                particle(point, Particle.DUST, dust);
            }
        }
    }

    private void sound(Location location, String sound, float volume, float pitch) {
        try { location.getWorld().playSound(location, sound, volume, pitch); }
        catch (RuntimeException ex) { plugin.getLogger().warning("Gold harvest sound failed: " + ex.getMessage()); }
    }

    private static void particle(Location location, Particle type, Particle.DustOptions data) {
        if (!location.getWorld().isChunkLoaded(location.getBlockX() >> 4, location.getBlockZ() >> 4)) return;
        location.getWorld().spawnParticle(type, location, 1, 0, 0, 0, 0, data, true);
    }

    static Color color(String gem) {
        return switch (gem) {
            case "fire" -> Color.fromRGB(254, 129, 32);
            case "speed" -> Color.fromRGB(254, 253, 23);
            case "puff" -> Color.fromRGB(239, 239, 239);
            case "wealth" -> Color.fromRGB(14, 201, 18);
            case "flux" -> Color.fromRGB(94, 215, 255);
            case "astra" -> Color.fromRGB(160, 31, 255);
            case "strength" -> Color.fromRGB(241, 1, 3);
            case "life" -> Color.fromRGB(254, 4, 180);
            default -> Color.fromRGB(246, 197, 0);
        };
    }

    private static void clearDisplays(Session s) { for (ItemDisplay display : s.displays) display.remove(); s.displays.clear(); }
    private static void clear(Session s) { clearDisplays(s); s.rings.clear(); }
    void disable() {
        if (task != null) task.cancel();
        for (Session session : sessions) clear(session);
        sessions.clear();
    }
}
