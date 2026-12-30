package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.InvocationTargetException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Optional WorldEdit/FAWE API bridge, loaded only when one of the plugins is enabled. */
public final class AwakeningSchematic {
    private AwakeningSchematic() { }

    /** Shared centered Y=40 paste used by the Awakening and Control Room Skripts. */
    public static String pasteCentered(World world, String filename) throws Exception {
        AwakeningPasteRules.Bounds b = paste(world, filename);
        return b.minX() + "," + b.minY() + "," + b.minZ() + "," + b.maxX() + "," + b.maxY() + "," + b.maxZ();
    }

    public static boolean validFileName(String filename) { return AwakeningPasteRules.validFileName(filename); }

    private record Source(Plugin plugin, Path file) { }

    /** Check dependencies and file existence before creating worlds or recording a paste attempt. */
    public static void checkAvailable(String filename) throws IOException { source(filename); }

    private static Source source(String filename) throws IOException {
        if (!AwakeningPasteRules.validFileName(filename)) throw new IOException("Invalid schematic filename (use a plain file name).");
        Plugin we = Bukkit.getPluginManager().getPlugin("FastAsyncWorldEdit");
        if (we == null || !we.isEnabled()) we = Bukkit.getPluginManager().getPlugin("WorldEdit");
        if (we == null || !we.isEnabled()) throw new IOException("FastAsyncWorldEdit or WorldEdit must be installed and enabled.");
        Path root = BlissMP.getInstance().getDataFolder().toPath().getParent();
        Path file = find(root, filename);
        if (file == null) throw new IOException("Schematic not found in plugins/FastAsyncWorldEdit/schematics or plugins/WorldEdit/schematics.");
        return new Source(we, file);
    }

    static AwakeningPasteRules.Bounds paste(World world, String filename) throws Exception {
        Source source = source(filename);
        Path file = source.file();
        ClassLoader loader = source.plugin().getClass().getClassLoader();
        try {
            return runPaste(loader, file.toFile(), world);
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause();
            throw new IOException("WorldEdit failed: " + (cause == null ? e.getMessage() : cause.getMessage()), cause);
        } catch (ReflectiveOperationException | LinkageError e) {
            throw new IOException("Incompatible WorldEdit/FAWE API: " + e.getMessage(), e);
        }
    }

    static Path find(Path pluginsDirectory, String name) throws IOException {
        if (!AwakeningPasteRules.validFileName(name)) return null;
        for (String candidate : List.of(name, name + ".schem")) {
            for (String folder : List.of("FastAsyncWorldEdit", "WorldEdit")) {
                Path directory = pluginsDirectory.resolve(folder).resolve("schematics");
                if (!Files.isDirectory(directory)) continue;
                Path realDirectory = directory.toRealPath();
                Path path = directory.resolve(candidate);
                if (!Files.isRegularFile(path)) continue;
                Path real = path.toRealPath();
                if (real.startsWith(realDirectory)) return real;
            }
        }
        return null;
    }

    private static AwakeningPasteRules.Bounds runPaste(ClassLoader loader, File file, World world) throws Exception {
        Class<?> formats = type(loader, "extent.clipboard.io.ClipboardFormats");
        Class<?> formatClass = type(loader, "extent.clipboard.io.ClipboardFormat");
        Class<?> readerClass = type(loader, "extent.clipboard.io.ClipboardReader");
        Class<?> clipboardClass = type(loader, "extent.clipboard.Clipboard");
        Class<?> regionClass = type(loader, "regions.Region");
        Class<?> vectorClass = type(loader, "math.BlockVector3");
        Class<?> extentClass = type(loader, "extent.Extent");
        Class<?> weWorldClass = type(loader, "world.World");
        Class<?> worldEditClass = type(loader, "WorldEdit");
        Class<?> adapterClass = type(loader, "bukkit.BukkitAdapter");
        Class<?> holderClass = type(loader, "session.ClipboardHolder");
        Class<?> builderClass = type(loader, "session.PasteBuilder");
        Class<?> operationClass = type(loader, "function.operation.Operation");
        Class<?> operationsClass = type(loader, "function.operation.Operations");
        Class<?> editSessionClass = type(loader, "EditSession");
        Object format = formats.getMethod("findByFile", File.class).invoke(null, file);
        if (format == null) throw new IOException("The schematic format is not supported by WorldEdit.");
        Object clipboard;
        try (InputStream stream = Files.newInputStream(file.toPath())) {
            Object reader = formatClass.getMethod("getReader", InputStream.class).invoke(format, stream);
            try { clipboard = readerClass.getMethod("read").invoke(reader); }
            finally { ((AutoCloseable) reader).close(); }
        }
        Object region = clipboardClass.getMethod("getRegion").invoke(clipboard);
        Object min = regionClass.getMethod("getMinimumPoint").invoke(region);
        Object max = regionClass.getMethod("getMaximumPoint").invoke(region);
        Object origin = clipboardClass.getMethod("getOrigin").invoke(clipboard);
        int minX = coordinate(vectorClass, min, "getX"), minY = coordinate(vectorClass, min, "getY"), minZ = coordinate(vectorClass, min, "getZ");
        int maxX = coordinate(vectorClass, max, "getX"), maxY = coordinate(vectorClass, max, "getY"), maxZ = coordinate(vectorClass, max, "getZ");
        AwakeningPasteRules.Placement placement = AwakeningPasteRules.placement(new AwakeningPasteRules.Bounds(minX, minY, minZ, maxX, maxY, maxZ),
                coordinate(vectorClass, origin, "getX"), coordinate(vectorClass, origin, "getY"), coordinate(vectorClass, origin, "getZ"),
                world.getMinHeight(), world.getMaxHeight());
        if (placement == null) throw new IOException("Schematic bounds are too large or do not fit this world.");
        Object weWorld = adapterClass.getMethod("adapt", World.class).invoke(null, world);
        Object instance = worldEditClass.getMethod("getInstance").invoke(null);
        Object session = worldEditClass.getMethod("newEditSession", weWorldClass).invoke(instance, weWorld);
        try {
            Object holder = holderClass.getConstructor(clipboardClass).newInstance(clipboard);
            Object builder = holderClass.getMethod("createPaste", extentClass).invoke(holder, session);
            Object destination = vectorClass.getMethod("at", int.class, int.class, int.class)
                    .invoke(null, placement.x(), placement.y(), placement.z());
            builderClass.getMethod("to", vectorClass).invoke(builder, destination);
            builderClass.getMethod("ignoreAirBlocks", boolean.class).invoke(builder, true);
            Object operation = builderClass.getMethod("build").invoke(builder);
            operationsClass.getMethod("complete", operationClass).invoke(null, operation);
        } finally {
            editSessionClass.getMethod("close").invoke(session);
        }
        return placement.bounds();
    }

    private static Class<?> type(ClassLoader loader, String suffix) throws ClassNotFoundException {
        return Class.forName("com.sk89q.worldedit." + suffix, true, loader);
    }
    private static int coordinate(Class<?> vector, Object value, String method) throws ReflectiveOperationException {
        return ((Number) vector.getMethod(method).invoke(value)).intValue();
    }
}
