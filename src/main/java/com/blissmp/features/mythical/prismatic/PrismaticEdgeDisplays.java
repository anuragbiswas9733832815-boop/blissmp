package com.blissmp.features.mythical.prismatic;

import net.kyori.adventure.text.Component;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** Optional in-world HUD. Nonpersistent displays are owned and removed by this instance. */
final class PrismaticEdgeDisplays {
    private static final int RING_SIZE = (int) Math.ceil(2 * Math.PI * 1.5 * 20);
    private static final Color[] COLORS = {
            Color.fromRGB(241, 1, 3), Color.fromRGB(254, 253, 23), Color.fromRGB(254, 129, 32),
            Color.fromRGB(254, 4, 180), Color.fromRGB(239, 239, 239), Color.fromRGB(14, 201, 18),
            Color.fromRGB(160, 31, 255), Color.fromRGB(94, 215, 255)
    };
    private final Plugin plugin;
    private final Map<UUID, State> states = new HashMap<>();

    private static final class State {
        final TextDisplay[] bar = new TextDisplay[9];
        final TextDisplay[] ring = new TextDisplay[RING_SIZE];
        final int[] barColor = new int[9];
        final int[] flicker = new int[RING_SIZE];
        final boolean isPrivate;
        Location previous;
        int tick;
        State(boolean isPrivate) { this.isPrivate = isPrivate; java.util.Arrays.fill(barColor, -2); }
    }

    PrismaticEdgeDisplays(Plugin plugin) { this.plugin = plugin; }

    void update(Player player, double charge, boolean isPrivate) {
        State state = states.get(player.getUniqueId());
        if (state != null && (state.isPrivate != isPrivate || !healthy(state, player.getWorld()))) {
            hide(player);
            state = null;
        }
        if (state == null) {
            state = new State(isPrivate);
            states.put(player.getUniqueId(), state);
            try {
                for (int i = 0; i < state.bar.length; i++) state.bar[i] = spawn(player, isPrivate, Color.fromRGB(20, 20, 20));
                for (int i = 0; i < state.ring.length; i++) state.ring[i] = spawn(player, isPrivate, Color.WHITE);
                if (isPrivate) {
                    for (TextDisplay display : state.bar) player.showEntity(plugin, display);
                    for (TextDisplay display : state.ring) player.showEntity(plugin, display);
                }
            } catch (RuntimeException error) {
                hide(player);
                throw error;
            }
        }
        state.tick++;
        Location location = player.getLocation();
        double dx = 0, dy = 0, dz = 0;
        if (state.previous != null && state.previous.getWorld().equals(location.getWorld())) {
            dx = location.getX() - state.previous.getX();
            dy = location.getY() - state.previous.getY();
            dz = location.getZ() - state.previous.getZ();
            if (Math.max(Math.max(Math.abs(dx), Math.abs(dy)), Math.abs(dz)) > 2) dx = dy = dz = 0;
        }
        state.previous = location.clone();
        double yaw = Math.toRadians(location.getYaw());
        double fx = -Math.sin(yaw), fz = Math.cos(yaw), rx = -fz, rz = fx;
        Location base = player.getEyeLocation().add(dx * 1.5 + fx * 1.2 + rx * .45,
                dy * 1.5 - .28, dz * 1.5 + fz * 1.2 + rz * .45);
        for (int i = 0; i < state.bar.length; i++) {
            state.bar[i].teleport(base.clone().add(rx * .055 * i, .02 * i, rz * .055 * i));
            int color = PrismaticEdgeMath.displayBarColor(i, charge, state.tick);
            if (color != state.barColor[i]) {
                state.bar[i].setBackgroundColor(color < 0 ? Color.fromRGB(20, 20, 20) : COLORS[color]);
                state.barColor[i] = color;
            }
        }
        if (state.tick % 2 == 0) {
            Location center = location.clone().add(dx * 1.5, dy * 1.5, dz * 1.5);
            Map<Long, Double> surface = new HashMap<>();
            for (int i = 0; i < state.ring.length; i++) {
                double angle = 2 * Math.PI * i / state.ring.length;
                Location point = center.clone().add(1.5 * Math.cos(angle), 0, 1.5 * Math.sin(angle));
                int x = point.getBlockX(), z = point.getBlockZ();
                long key = ((long) x << 32) ^ (z & 0xffffffffL);
                double y = surface.computeIfAbsent(key, ignored -> surfaceY(point));
                point.setY(y);
                state.ring[i].teleport(point);
            }
        }
        for (int i = 0; i < state.flicker.length; i++) {
            if (state.flicker[i] > 0 && --state.flicker[i] == 0) state.ring[i].setBackgroundColor(Color.WHITE);
        }
        double starts = state.ring.length * .015;
        int count = (int) starts + (ThreadLocalRandom.current().nextDouble() < starts % 1 ? 1 : 0);
        for (int j = 0; j < count; j++) {
            int i = ThreadLocalRandom.current().nextInt(state.ring.length);
            if (state.flicker[i] == 0) {
                state.flicker[i] = 8;
                state.ring[i].setBackgroundColor(COLORS[ThreadLocalRandom.current().nextInt(COLORS.length)]);
            }
        }
    }

    private TextDisplay spawn(Player owner, boolean isPrivate, Color color) {
        return owner.getWorld().spawn(owner.getLocation(), TextDisplay.class, display -> {
            display.setPersistent(false);
            display.addScoreboardTag("blissmp_pedge_hud");
            display.text(Component.text(" "));
            display.setBackgroundColor(color);
            display.setShadowed(false);
            display.setSeeThrough(false);
            display.setBillboard(Display.Billboard.CENTER);
            display.setTeleportDuration(2);
            display.setTransformation(new Transformation(new Vector3f(), new Quaternionf(),
                    new Vector3f((float) (.0625 / .124), .25f, 1), new Quaternionf()));
            if (isPrivate) display.setVisibleByDefault(false);
        });
    }

    private static boolean healthy(State state, World world) {
        for (TextDisplay display : state.bar) if (display == null || !display.isValid() || !display.getWorld().equals(world)) return false;
        for (TextDisplay display : state.ring) if (display == null || !display.isValid() || !display.getWorld().equals(world)) return false;
        return true;
    }

    private static double surfaceY(Location location) {
        World world = location.getWorld();
        int x = location.getBlockX(), z = location.getBlockZ(), y = location.getBlockY();
        if (!world.isChunkLoaded(x >> 4, z >> 4) || y < world.getMinHeight() || y >= world.getMaxHeight()) return location.getY();
        boolean passable = world.getBlockAt(x, y, z).isPassable();
        for (int i = 1; i <= 4; i++) {
            int next = passable ? y - i : y + i;
            if (next < world.getMinHeight() || next >= world.getMaxHeight()) break;
            boolean nextPassable = world.getBlockAt(x, next, z).isPassable();
            if (passable && !nextPassable) return next + 1.03;
            if (!passable && nextPassable) return next + .03;
        }
        return location.getY();
    }

    void hide(Player player) {
        State state = states.remove(player.getUniqueId());
        if (state == null) return;
        for (TextDisplay display : state.bar) if (display != null) display.remove();
        for (TextDisplay display : state.ring) if (display != null) display.remove();
    }
}
