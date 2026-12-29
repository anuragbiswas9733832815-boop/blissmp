package com.blissmp.features.mythical.prismatic;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** Short-lived, nonpersistent diamond displays and expanding perfect-parry stars. */
final class PrismaticEdgeStarVisuals {
    private static final int MAX_DISPLAYS = 400;
    private final List<Diamond> diamonds = new ArrayList<>();
    private final List<Wave> waves = new ArrayList<>();

    private static final class Diamond {
        final Display display;
        final Location destination;
        int age;
        Diamond(Display display, Location destination) { this.display = display; this.destination = destination; }
    }
    private static final class Wave {
        final Location center;
        final Vector right, up;
        int age;
        Wave(Location center, Vector right, Vector up) { this.center = center; this.right = right; this.up = up; }
    }

    void create(Location center, Vector right, Vector up, String modelName) {
        if (waves.size() < 32) waves.add(new Wave(center.clone(), right.clone(), up.clone()));
        NamespacedKey model = modelKey(modelName);
        for (int i = 0; i < 40 && diamonds.size() < MAX_DISPLAYS; i++) {
            double theta = 2 * Math.PI * i / 40;
            Vector radial = right.clone().multiply(2 * PrismaticEdgeMath.starCoordinate(Math.cos(theta)))
                    .add(up.clone().multiply(2 * PrismaticEdgeMath.starCoordinate(Math.sin(theta))));
            Location start = center.clone().add(radial.clone().multiply(.4));
            Location end = center.clone().add(radial.clone().multiply(5));
            double scale = ThreadLocalRandom.current().nextDouble(1.6, 2.8);
            Display display;
            if (model != null) {
                display = start.getWorld().spawn(start, ItemDisplay.class, item -> {
                    ItemStack paper = new ItemStack(Material.PAPER);
                    ItemMeta meta = paper.getItemMeta();
                    meta.setItemModel(model);
                    paper.setItemMeta(meta);
                    item.setItemStack(paper);
                    configure(item, scale * .35);
                });
            } else {
                display = start.getWorld().spawn(start, TextDisplay.class, text -> {
                    text.text(Component.text("◆").color(TextColor.color(0xfff7dc)));
                    text.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
                    text.setShadowed(false);
                    configure(text, scale);
                });
            }
            diamonds.add(new Diamond(display, end));
        }
    }

    private static NamespacedKey modelKey(String modelName) {
        if (modelName == null || modelName.isBlank() || modelName.equals("<none>")) return null;
        return NamespacedKey.fromString(modelName);
    }

    private static void configure(Display display, double scale) {
        display.setPersistent(false);
        display.addScoreboardTag("blissmp_pedge_star");
        display.setBillboard(Display.Billboard.CENTER);
        display.setBrightness(new Display.Brightness(15, 15));
        display.setTransformation(new Transformation(new Vector3f(), new Quaternionf(),
                new Vector3f((float) scale, (float) scale, (float) scale), new Quaternionf()));
    }

    void tick() {
        for (Iterator<Diamond> iterator = diamonds.iterator(); iterator.hasNext();) {
            Diamond diamond = iterator.next();
            if (!diamond.display.isValid() || ++diamond.age > 14) {
                diamond.display.remove();
                iterator.remove();
            } else if (diamond.age == 1) {
                diamond.display.setTeleportDuration(10);
                diamond.display.teleport(diamond.destination);
            }
        }
        for (Iterator<Wave> iterator = waves.iterator(); iterator.hasNext();) {
            Wave wave = iterator.next();
            if (wave.center.getWorld() == null || wave.age >= 4) { iterator.remove(); continue; }
            double radius = .2 + wave.age++ * .75;
            for (int i = 0; i < 64; i++) {
                double theta = 2 * Math.PI * i / 64;
                Location point = wave.center.clone()
                        .add(wave.right.clone().multiply(radius * PrismaticEdgeMath.signedPower(Math.cos(theta), 4)))
                        .add(wave.up.clone().multiply(radius * PrismaticEdgeMath.signedPower(Math.sin(theta), 4)));
                point.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, point, 1, 0, 0, 0, 0);
            }
        }
    }

    void clear() {
        for (Diamond diamond : diamonds) diamond.display.remove();
        diamonds.clear();
        waves.clear();
    }
}
