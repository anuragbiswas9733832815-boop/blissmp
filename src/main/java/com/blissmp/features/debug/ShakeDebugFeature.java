package com.blissmp.features.debug;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.commands.CommandManager;
import com.blissmp.utils.Text;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Conversion of {@code Debug/shake.sk} — the skript-reflect camera-shake
 * effect ({@code add velocity/rotation … to players}), the
 * {@code screenShake(players, amount, duration)} function and
 * {@code /screenshaketest}.
 *
 * <p>The original imports raw NMS ({@code Vec3}, {@code PositionMoveRotation},
 * {@code Relative}, {@code ClientboundPlayerPositionPacket}) through
 * skript-reflect and sends a relative player-position packet from
 * {@code connection.send(...)}. Paper's API does not expose NMS, so this port
 * performs the same construction through runtime reflection with
 * Mojang-mapped names (Paper ≥1.20.5 runs Mojang-mapped), probing both the
 * {@code game} and {@code common} packet packages for 1.21.x layout changes;
 * if the classes cannot be found the command degrades to a single logged
 * warning and no packets, mirroring the hard dependency the original had on
 * its server's exact classes.</p>
 *
 * <p>Preserved quirks: the {@code lastPositionPacket} bare condition only
 * guards the timestamp refresh; queued metadata accumulates across patterns
 * (a rotation shake keeps a pending velocity and vice versa); the final
 * {@code screenShake} iteration unwinds the accumulated offsets; and the
 * random packet id uses the full {@code int} range (the Skript upper bound
 * {@code 2147483648} cannot fit an {@code int} and is clamped).</p>
 */
public final class ShakeDebugFeature implements Feature {

    private static final AtomicBoolean REFLECTION_WARNED = new AtomicBoolean();

    private final Map<UUID, Double> queuedYaw = new ConcurrentHashMap<>();
    private final Map<UUID, Double> queuedPitch = new ConcurrentHashMap<>();
    private final Map<UUID, Vector> queuedVel = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastPositionPacket = new ConcurrentHashMap<>();

    private BlissMP plugin;

    @Override
    public String name() {
        return "Debug/shake.sk";
    }

    @Override
    public void enable(BlissMP plugin) {
        this.plugin = plugin;
        plugin.getCommands().register(new ScreenShakeTestCommand(), "screenshaketest");
    }

    @Override
    public void disable() {
        queuedYaw.clear();
        queuedPitch.clear();
        queuedVel.clear();
        lastPositionPacket.clear();
    }

    // ------------------------------------------------------------------
    // the custom effect (patterns 1–3 of the Skript `effect:`)
    // ------------------------------------------------------------------

    private void applyShake(List<Player> players, Vector velocity,
                            Float yaw, Float pitch) {
        for (Player p : players) {
            UUID id = p.getUniqueId();
            // add (yaw ? 0) / (pitch ? 0) / (vel ? vector(0,0,0)) to queue
            double addYaw = yaw == null ? 0.0 : yaw;
            double addPitch = pitch == null ? 0.0 : pitch;
            Vector addVel = velocity == null ? new Vector(0, 0, 0) : velocity.clone();

            queuedYaw.merge(id, addYaw, Double::sum);
            queuedPitch.merge(id, addPitch, Double::sum);
            queuedVel.compute(id, (k, prev) ->
                    (prev == null ? new Vector(0, 0, 0) : prev.clone()).add(addVel));

            // bare condition: only refresh the timestamp when it is not "now"
            long now = System.currentTimeMillis();
            Long last = lastPositionPacket.get(id);
            if (last == null || last != now) {
                lastPositionPacket.put(id, now);
            }

            Double outYawBox = queuedYaw.remove(id);
            Double outPitchBox = queuedPitch.remove(id);
            Vector outVel = queuedVel.remove(id);
            double outYaw = outYawBox != null ? outYawBox : 0.0;
            double outPitch = outPitchBox != null ? outPitchBox : 0.0;
            if (outVel == null) {
                outVel = new Vector(0, 0, 0);
            }

            // new Vec3(x, y, z); new PositionMoveRotation(ZERO, vel, yaw, -pitch)
            // new Relative.ALL; random id; connection.send(packet)
            sendRelativePosition(p,
                    outVel.getX(), outVel.getY(), outVel.getZ(),
                    (float) outYaw, (float) outPitch);
        }
    }

    /** Skript pattern 1: velocity only (yaw/pitch unset → defaults). */
    public void applyVelocity(List<Player> players, Vector velocity) {
        applyShake(players, velocity, null, null);
    }

    /** Skript pattern 2: rotation only (velocity unset → {@code vector(0,0,0)}). */
    public void applyRotation(List<Player> players, double yaw, double pitch) {
        applyShake(players, null, (float) yaw, (float) pitch);
    }

    /** Skript pattern 3: velocity + rotation. */
    public void applyVelocityRotation(List<Player> players, Vector velocity,
                                  double yaw, double pitch) {
        applyShake(players, velocity, (float) yaw, (float) pitch);
    }

    // ------------------------------------------------------------------
    // NMS packet construction (runtime reflection)
    // ------------------------------------------------------------------

    private void sendRelativePosition(Player p, double vx, double vy, double vz,
                                      float yaw, float pitch) {
        if (!Double.isFinite(vx) || !Double.isFinite(vy) || !Double.isFinite(vz)
                || !Float.isFinite(yaw) || !Float.isFinite(pitch)) {
            return;
        }
        try {
            Object handle = p.getClass().getMethod("getHandle").invoke(p);
            Field connField;
            try {
                connField = handle.getClass().getField("connection");
            } catch (NoSuchFieldException ex) {
                connField = findField(handle.getClass(), "connection");
            }
            Object connection = connField.get(handle);

            Class<?> vec3 = firstClass(
                    "net.minecraft.world.phys.Vec3",
                    "net.minecraft.world.math.Vec3");
            Class<?> pmr = firstClass(
                    "net.minecraft.world.entity.PositionMoveRotation",
                    "net.minecraft.network.protocol.game.PositionMoveRotation",
                    "net.minecraft.network.protocol.common.PositionMoveRotation");
            Class<?> pkt = firstClass(
                    "net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket",
                    "net.minecraft.network.protocol.common.ClientboundPlayerPositionPacket");

            Method of = null;
            for (Method m : pkt.getMethods()) {
                if (m.getName().equals("of") && m.getParameterCount() == 3
                        && m.getParameterTypes()[1] == pmr) {
                    of = m;
                    break;
                }
            }
            if (of == null) {
                throw new NoSuchMethodException(pkt.getName() + ".of");
            }
            Class<?> flagParam = of.getParameterTypes()[2];
            Object all;
            if (flagParam.isArray()) {
                Class<?> flagComponent = flagParam.getComponentType();
                all = staticField(flagComponent, "ALL");
                if (all == null && flagComponent.getEnclosingClass() != null) {
                    all = staticField(flagComponent.getEnclosingClass(), "ALL");
                }
                if (all == null) {
                    throw new NoSuchFieldException(flagComponent.getName() + ".ALL");
                }
            } else {
                // MC 1.21.2+ takes Set<Relative>; resolve Relative.ALL
                Class<?> relativeClass = firstClass(
                        "net.minecraft.world.entity.Relative",
                        "net.minecraft.network.protocol.game.Relative",
                        "net.minecraft.network.protocol.common.Relative");
                all = staticField(relativeClass, "ALL");
                if (all == null) {
                    throw new NoSuchFieldException(relativeClass.getName() + ".ALL");
                }
            }

            Object zero = vec3.getField("ZERO").get(null);
            Object vel = vec3.getConstructor(
                    double.class, double.class, double.class).newInstance(vx, vy, vz);
            Object posMoveRot;
            try {
                posMoveRot = pmr.getConstructor(vec3, vec3, float.class, float.class)
                        .newInstance(zero, vel, yaw, -pitch);
            } catch (NoSuchMethodException ex) {
                // some builds expose a static factory instead of the ctor
                Method factory = null;
                for (Method m : pmr.getMethods()) {
                    if (Modifier.isStatic(m.getModifiers())
                            && m.getParameterCount() == 4
                            && m.getParameterTypes()[0] == vec3) {
                        factory = m;
                        break;
                    }
                }
                if (factory == null) {
                    throw ex;
                }
                posMoveRot = factory.invoke(null, zero, vel, yaw, -pitch);
            }

            int tpId = ThreadLocalRandom.current().nextInt(1, Integer.MAX_VALUE);
            Object packet = of.invoke(null, tpId, posMoveRot, all);

            for (Method m : connection.getClass().getMethods()) {
                if (m.getName().equals("send") && m.getParameterCount() == 1
                        && m.getParameterTypes()[0].isInstance(packet)) {
                    m.invoke(connection, packet);
                    return;
                }
            }
            throw new NoSuchMethodException(
                    connection.getClass().getName() + ".send");
        } catch (Throwable t) {
            if (REFLECTION_WARNED.compareAndSet(false, true)) {
                plugin.getLogger().warning(
                        "shake.sk: cannot send position packet via NMS reflection ("
                                + t + ") — screen shake disabled");
            }
        }
    }

    private static Class<?> firstClass(String... names) throws ClassNotFoundException {
        for (String n : names) {
            try {
                return Class.forName(n);
            } catch (ClassNotFoundException ignored) {
                // try next
            }
        }
        throw new ClassNotFoundException(names[0]);
    }

    private static Field findField(Class<?> cls, String name) throws NoSuchFieldException {
        Class<?> c = cls;
        while (c != null) {
            try {
                return c.getDeclaredField(name);
            } catch (NoSuchFieldException ex) {
                c = c.getSuperclass();
            }
        }
        throw new NoSuchFieldException(name);
    }

    private static Object staticField(Class<?> cls, String name) {
        try {
            Field f = cls.getField(name); // public static (Mojang-mapped records/enums)
            if (Modifier.isStatic(f.getModifiers())) {
                return f.get(null);
            }
        } catch (ReflectiveOperationException ignored) {
            // fall through
        }
        return null;
    }

    // ------------------------------------------------------------------
    // screenShake(p, amount, duration)
    // ------------------------------------------------------------------

    private void screenShake(List<Player> players, double amount, double seconds) {
        long ticks = Math.round(seconds * 20.0); // ticks of duration
        if (ticks <= 0) {
            return;
        }
        final double[] yawOffset = {0.0};
        final double[] pitchOffset = {0.0};
        final long[] iteration = {0};
        BukkitTask[] task = new BukkitTask[1];
        task[0] = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            iteration[0]++;
            long i = iteration[0];
            double yaw;
            double pitch;
            if (i == ticks) {
                yaw = -yawOffset[0];   // final iteration unwinds the shake
                pitch = -pitchOffset[0];
            } else {
                double thisYawOffset = yawOffset[0] < 0 ? 1
                        : (yawOffset[0] == 0 ? 0 : -1);
                double thisPitchOffset = pitchOffset[0] < 0 ? 1
                        : (pitchOffset[0] == 0 ? 0 : -1);
                double decay = Math.pow(1.0 - (double) i / ticks, 4);
                yaw = (ThreadLocalRandom.current().nextDouble(-1, 1) + thisYawOffset)
                        * amount * decay;
                pitch = (ThreadLocalRandom.current().nextDouble(-1, 1) + thisPitchOffset)
                        * amount * decay;
            }
            yawOffset[0] += yaw;
            pitchOffset[0] += pitch;
            applyRotation(players, yaw, pitch);
            if (i >= ticks) {
                task[0].cancel();
            }
        }, 1L, 1L); // Skript: wait 1 tick happens first inside the loop
    }

    // ------------------------------------------------------------------
    // command
    // ------------------------------------------------------------------

    private final class ScreenShakeTestCommand implements CommandManager.CommandHandler {

        @Override
        public boolean execute(org.bukkit.command.CommandSender sender, String label,
                               String[] args) {
            if (sender instanceof Player p) {
                screenShake(List.of(p), 3.0, 4.0); // screenShake(player, 3, 4 seconds)
            } else {
                Text.send(sender, "&cPlayers only.");
            }
            return true;
        }
    }
}
