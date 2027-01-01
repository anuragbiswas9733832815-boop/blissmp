package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import com.blissmp.commands.CommandManager;
import com.blissmp.utils.Text;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** Capped, temporary Black Flash animation, shared by combat and the preview command. */
final class AwakenedBlackFlash {
    private static final int MAX_EFFECTS = 16;
    private static final int MAX_VIEWERS = 32;
    private static final int[] RED = {255, 255, 250, 235, 210, 180, 150, 120, 90, 60, 35, 15, 0};
    private static final int[] GREEN = {0, 0, 20, 60, 110, 150, 185, 210, 225, 235, 240, 245, 250};
    private static final Particle.DustOptions GOLD = new Particle.DustOptions(Color.fromRGB(255, 205, 70), 1.4f);
    private static final Particle.DustOptions CREAM = new Particle.DustOptions(Color.fromRGB(255, 246, 210), 1.2f);
    private final BlissMP plugin;
    private final List<Effect> effects = new ArrayList<>();
    private final List<ItemStack> frames = new ArrayList<>();
    private BukkitTask task;

    private static final class Viewer {
        final UUID player;
        final ItemDisplay display;
        Viewer(UUID player, ItemDisplay display) { this.player = player; this.display = display; }
    }
    private static final class Effect {
        final Player source;
        final Entity target;
        final World world;
        final Location soundCenter;
        Vector forward;
        Vector side;
        final List<Viewer> viewers = new ArrayList<>();
        int age;
        Effect(Player source, Entity target, World world, Location soundCenter) {
            this.source = source; this.target = target; this.world = world; this.soundCenter = soundCenter;
            updateDirection();
        }
        void updateDirection() {
            var offset = target.getLocation().toVector().subtract(source.getLocation().toVector());
            var direction = BlackFlashGeometry.forward(offset.getX(), offset.getZ());
            forward = new Vector(direction.x(), 0, direction.y());
            side = forward.clone().crossProduct(new Vector(0, 1, 0));
        }
    }

    AwakenedBlackFlash(BlissMP plugin) { this.plugin = plugin; }

    void enable() {
        for (int i = 0; i < RED.length; i++) {
            ItemStack item = new ItemStack(Material.PAPER);
            ItemMeta meta = item.getItemMeta();
            meta.setItemModel(new NamespacedKey("astral", "fx/vfx_flash"));
            var data = meta.getCustomModelDataComponent();
            data.setColors(List.of(Color.fromRGB(RED[i], GREEN[i], 0)));
            meta.setCustomModelDataComponent(data);
            item.setItemMeta(meta);
            frames.add(item);
        }
        plugin.getCommands().register(new CommandManager.CommandHandler() {
            @Override public boolean execute(CommandSender sender, String label, String[] args) {
                if (!sender.isOp()) { Text.send(sender, "&cYou do not have permission."); return true; }
                if (!(sender instanceof Player player)) { Text.send(sender, "&cThis command requires a player."); return true; }
                if (args.length > 1) { Text.send(sender, "&cUsage: /blackflash [player|entity-uuid]"); return true; }
                Entity target = args.length == 0 ? player.getTargetEntity(20) : resolve(args[0]);
                if (args.length == 0 && target == null) target = player;
                if (target == null || !target.isValid() || !target.getWorld().equals(player.getWorld())) {
                    Text.send(sender, "&cTarget not found in your world."); return true;
                }
                if (!play(player, target)) Text.send(player, "&cBlack Flash visuals could not start; check the log or try again shortly.");
                return true;
            }
            @Override public List<String> tabComplete(CommandSender sender, String label, String[] args) {
                return sender.isOp() && args.length == 1
                        ? CommandManager.filter(Bukkit.getOnlinePlayers().stream().map(Player::getName).toList(), args[0]) : List.of();
            }
        }, "blackflash");
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    private static Entity resolve(String input) {
        Player player = Bukkit.getPlayerExact(input);
        if (player != null) return player;
        try { return Bukkit.getEntity(UUID.fromString(input)); } catch (IllegalArgumentException ex) { return null; }
    }

    void disable() {
        if (task != null) task.cancel();
        for (Effect effect : effects) remove(effect);
        effects.clear();
        frames.clear();
    }

    boolean play(Player source, Entity target) {
        if (effects.size() >= MAX_EFFECTS || !target.isValid() || !source.getWorld().equals(target.getWorld())) return false;
        World world = target.getWorld();
        Location center = target.getLocation().add(0, 1.1, 0);
        Effect effect = new Effect(source, target, world, center.clone());
        effects.add(effect);
        try {
            AwakenedGoldSounds.play(plugin, center, AwakenedGoldSounds.BLACK_FLASH_OPEN);
            for (Player viewer : world.getPlayers()) {
                if (effect.viewers.size() >= MAX_VIEWERS) break;
                ItemDisplay display = null;
                ItemDisplay[] created = new ItemDisplay[1];
                try {
                    if (viewer.getLocation().distanceSquared(center) > 30 * 30) continue;
                    display = world.spawn(viewer.getEyeLocation(), ItemDisplay.class, entity -> {
                        created[0] = entity;
                        entity.setVisibleByDefault(false);
                        entity.setPersistent(false);
                        entity.addScoreboardTag("bliss_agg_flash");
                        entity.setBrightness(new Display.Brightness(15, 15));
                        entity.setTeleportDuration(1);
                        entity.setTransformation(new Transformation(new Vector3f(), new Quaternionf(),
                                new Vector3f(-6, -6, -6), new Quaternionf()));
                        entity.setItemStack(frames.get(0));
                    });
                    if (!BlackFlashViewers.spawnReady(display != null && display == created[0],
                            display != null && display.isValid(), display == null || display.isDead()))
                        throw new IllegalStateException("Black Flash viewer display spawn was not confirmed");
                    viewer.showEntity(plugin, display);
                    effect.viewers.add(new Viewer(viewer.getUniqueId(), display));
                } catch (RuntimeException ex) {
                    plugin.getLogger().warning("Black Flash viewer setup failed for " + viewer.getUniqueId() + ": " + ex);
                    removeFailedViewer(created[0]);
                    if (display != created[0]) removeFailedViewer(display);
                }
            }
        } catch (RuntimeException ex) {
            effects.remove(effect);
            remove(effect);
            plugin.getLogger().warning("Black Flash visual could not start: " + ex);
            return false;
        }
        return true;
    }

    private void removeFailedViewer(ItemDisplay display) {
        if (display == null) return;
        try { display.remove(); }
        catch (RuntimeException ex) { plugin.getLogger().warning("Black Flash viewer cleanup failed: " + ex); }
    }

    private void tick() {
        Iterator<Effect> it = effects.iterator();
        while (it.hasNext()) {
            Effect effect = it.next();
            try {
                if (!effect.target.isValid() || !effect.target.getWorld().equals(effect.world) || ++effect.age > 28) {
                    remove(effect); it.remove(); continue;
                }
                BlackFlashViewers.update(effect.viewers, viewer -> {
                    Player player = Bukkit.getPlayer(viewer.player);
                    int frame = BlackFlashViewers.frameIndex(effect.age, frames.size());
                    if (frame < 0 || player == null || !player.isOnline()
                            || !player.getWorld().equals(effect.world) || !viewer.display.isValid()) return false;
                    if (!viewer.display.teleport(player.getEyeLocation())) return false;
                    viewer.display.setItemStack(frames.get(frame));
                    return true;
                }, viewer -> viewer.display.remove(), (viewer, ex) -> plugin.getLogger().warning(
                        "Black Flash viewer failed for " + viewer.player + ": " + ex));
                Location center = effect.target.getLocation().add(0, 1.1, 0);
                if (effect.age == 3) {
                    AwakenedGoldSounds.play(plugin, effect.soundCenter, AwakenedGoldSounds.BLACK_FLASH_DELAYED);
                    if (effect.source.isOnline() && effect.source.getWorld().equals(effect.world)) effect.updateDirection();
                }
                int t = effect.age - 2;
                if (t < 1) continue;
                if (t <= 20 && t % 2 == 1) drawStar(effect, center, t);
                if (t <= 8) drawTrails(effect, center, t);
                if (t <= 18 && loaded(center)) {
                    effect.world.spawnParticle(Particle.WAX_ON, center, 3, 2, 2, 2, 0, null, true);
                    effect.world.spawnParticle(Particle.END_ROD, center, 2, 1.2, 1.5, 1.2, .04, null, true);
                }
            } catch (RuntimeException ex) {
                remove(effect);
                it.remove();
                plugin.getLogger().warning("Black Flash visual stopped: " + ex);
            }
        }
    }

    private static void drawStar(Effect effect, Location center, int tick) {
        Location star = center.clone().add(effect.forward.clone().multiply(1.2)).add(0, .8, 0);
        double radius = BlackFlashGeometry.radius(tick);
        for (int i = 0; i < 10; i++) {
            BlackFlashGeometry.Point a = BlackFlashGeometry.point(i, radius, tick * 1.5);
            BlackFlashGeometry.Point b = BlackFlashGeometry.point(i + 1, radius, tick * 1.5);
            for (int step = 0; step < 9; step++) {
                double f = step / 9.0, x = a.x() + (b.x() - a.x()) * f, y = a.y() + (b.y() - a.y()) * f;
                Location at = star.clone().add(effect.side.clone().multiply(x)).add(0, y, 0);
                dust(at, ThreadLocalRandom.current().nextDouble() < .75 ? GOLD : CREAM, .04);
            }
        }
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int i = 0; i < 14; i++) {
            double angle = random.nextDouble(Math.PI * 2), distance = random.nextDouble(radius * .5);
            Location at = star.clone().add(effect.side.clone().multiply(Math.cos(angle) * distance))
                    .add(0, Math.sin(angle) * distance, 0);
            dust(at, new Particle.DustOptions(Color.fromRGB(240, 170, 40), (float) random.nextDouble(.9, 1.5)), 0);
        }
    }

    private static void drawTrails(Effect effect, Location center, int tick) {
        Particle.DustOptions white = new Particle.DustOptions(Color.WHITE, 1.6f);
        Particle.DustOptions warm = new Particle.DustOptions(Color.fromRGB(255, 214, 120), 1.2f);
        for (int arm = 1; arm <= 6; arm++) for (int sample = 1; sample <= 3; sample++) {
            var p = BlackFlashGeometry.risingTrail(tick, arm, sample);
            dust(center.clone().add(p.x(), p.y(), p.z()), white, 0);
        }
        for (int side : new int[] {-1, 1}) {
            for (boolean trailing : new boolean[] {false, true}) {
                double distance = BlackFlashGeometry.sideTrailDistance(tick, trailing) * side;
                Location point = center.clone().add(effect.side.clone().multiply(distance)).add(0, .6, 0);
                dust(point, trailing ? warm : white, 0);
            }
        }
    }

    private static boolean loaded(Location at) {
        return at.getWorld() != null && at.getWorld().isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4);
    }

    private static void dust(Location at, Particle.DustOptions color, double spread) {
        if (loaded(at)) at.getWorld().spawnParticle(Particle.DUST, at, 1, spread, spread, spread, 0, color, true);
    }

    private void remove(Effect effect) {
        for (Viewer viewer : effect.viewers) {
            try {
                if (viewer.display.isValid()) viewer.display.remove();
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("Failed to remove Black Flash display: " + ex);
            }
        }
        effect.viewers.clear();
    }
}
