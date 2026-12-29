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
            visual.outer = at.getWorld().spawn(at, ItemDisplay.class, e -> configure(e, false, 0xffffff));
            if (target instanceof Player player) {
                visual.inner = at.getWorld().spawn(at, ItemDisplay.class, e -> configure(e, true, 0xfffffe));
                player.showEntity(plugin, visual.inner);
            }
            return visual;
        } catch (RuntimeException ex) {
            visual.close();
            throw ex;
        }
    }

    private static void configure(ItemDisplay display, boolean privateView, int color) {
        ItemStack model = new ItemStack(Material.PAPER);
        ItemMeta meta = model.getItemMeta();
        meta.setItemModel(new NamespacedKey("awkfx", "prophet_column"));
        var data = meta.getCustomModelDataComponent();
        data.setColors(List.of(Color.fromRGB(color)));
        meta.setCustomModelDataComponent(data);
        model.setItemMeta(meta);
        display.addScoreboardTag("bliss_agg_ladder");
        display.setPersistent(false);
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
        if (outer != null && outer.isValid()) outer.teleport(location);
        if (inner != null && inner.isValid()) inner.teleport(location);
    }

    void retract() {
        if (inner != null) { inner.remove(); inner = null; }
        updateTransform(outer, .8f, 8, 12, 6);
    }

    @Override public void close() {
        if (outer != null) { outer.remove(); outer = null; }
        if (inner != null) { inner.remove(); inner = null; }
    }
}
