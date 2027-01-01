package com.blissmp.features.gems;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;

/** Temporary public and target-only Prophet's Ladder column displays. */
final class AwakenedLadderVisual implements AutoCloseable {
    private ItemDisplay outer;
    private ItemDisplay inner;

    static AwakenedLadderVisual spawn(Plugin plugin, LivingEntity target) {
        AwakenedLadderVisual visual = new AwakenedLadderVisual();
        Location at = flat(target.getLocation());
        try {
            var world = at.getWorld();
            if (world == null || !world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4))
                throw new IllegalStateException("Ladder target chunk is not loaded");
            ItemDisplay spawnedOuter = world.spawn(at, ItemDisplay.class, e -> {
                visual.outer = e;
                configure(e, false, 0xffffff);
            });
            requireSameDisplay(spawnedOuter, visual.outer);
            if (!ready(visual.outer)) throw new IllegalStateException("Ladder public display spawn was not confirmed");
            if (target instanceof Player) {
                ItemDisplay spawnedInner = world.spawn(at, ItemDisplay.class, e -> {
                    visual.inner = e;
                    configure(e, true, 0xfffffe);
                });
                requireSameDisplay(spawnedInner, visual.inner);
            }
            if (!LadderGeometry.displaysReady(ready(visual.outer), target instanceof Player, ready(visual.inner)))
                throw new IllegalStateException("Ladder display spawn was not confirmed");
            if (target instanceof Player player) player.showEntity(plugin, visual.inner);
            return visual;
        } catch (RuntimeException ex) {
            try { visual.close(); }
            catch (RuntimeException cleanup) { ex.addSuppressed(cleanup); }
            throw ex;
        }
    }

    private static void requireSameDisplay(ItemDisplay returned, ItemDisplay tracked) {
        if (returned == tracked && returned != null) return;
        if (returned != null) returned.remove();
        throw new IllegalStateException("Ladder spawn returned an unexpected display");
    }

    private static boolean ready(ItemDisplay display) {
        return display != null && display.isValid() && !display.isDead();
    }

    private static void configure(ItemDisplay display, boolean privateView, int color) {
        display.setPersistent(false);
        ItemStack model = new ItemStack(Material.PAPER);
        ItemMeta meta = model.getItemMeta();
        meta.setItemModel(new NamespacedKey("awkfx", "prophet_column"));
        var data = meta.getCustomModelDataComponent();
        data.setColors(List.of(Color.fromRGB(color)));
        meta.setCustomModelDataComponent(data);
        model.setItemMeta(meta);
        display.addScoreboardTag("bliss_agg_ladder");
        if (privateView) display.setVisibleByDefault(false);
        display.setItemStack(model);
        display.setBrightness(new Display.Brightness(15, 15));
        display.setViewRange(8);
        display.setTeleportDuration(1);
        display.setTransformation(transform(privateView ? -.3f : .3f, 0, 0));
    }

    private static Location flat(Location location) {
        Location copy = location.clone();
        copy.setYaw(0); copy.setPitch(0);
        return copy;
    }

    private static Transformation transform(float width, float height, float translationY) {
        return new Transformation(new Vector3f(0, translationY, 0), new Quaternionf(),
                new Vector3f(width, height, width), new Quaternionf());
    }

    private static void updateTransform(ItemDisplay display, float width, float height, float translation, int ticks) {
        if (display == null || !display.isValid()) return;
        display.setInterpolationDelay(0);
        display.setInterpolationDuration(ticks);
        display.setTransformation(transform(width, height, translation));
    }

    void expand() {
        updateTransform(outer, 7, 7, 10.5f, 4);
        updateTransform(inner, -6.4f, -7, 10.5f, 4);
    }

    void follow(LivingEntity target) {
        Location location = flat(target.getLocation());
        outer = followDisplay(outer, location);
        inner = followDisplay(inner, location);
    }

    private static ItemDisplay followDisplay(ItemDisplay display, Location location) {
        if (display == null || !display.isValid()) return null;
        boolean accepted = display.teleport(location);
        Location actual = display.getLocation();
        boolean sameWorld = location.getWorld().equals(actual.getWorld());
        double distance = sameWorld ? location.distanceSquared(actual) : Double.NaN;
        if (!LadderGeometry.followConfirmed(accepted, sameWorld, distance)) {
            display.remove();
            return null;
        }
        return display;
    }

    void retract() {
        if (inner != null) { inner.remove(); inner = null; }
        updateTransform(outer, .8f, 8, 12, 6);
    }

    @Override public void close() {
        ItemDisplay oldOuter = outer, oldInner = inner;
        outer = null; inner = null;
        RuntimeException failure = null;
        try { if (oldOuter != null) oldOuter.remove(); } catch (RuntimeException ex) { failure = ex; }
        try { if (oldInner != null) oldInner.remove(); } catch (RuntimeException ex) {
            if (failure == null) failure = ex; else failure.addSuppressed(ex);
        }
        if (failure != null) throw failure;
    }
}
