package com.blissmp.obfuscator;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

/**
 * Pure-bytecode type hierarchy resolver backing ASM {@link ClassWriter#COMPUTE_FRAMES}.
 *
 * <p>Avoids {@link Class#forName} (which runs static initializers and fails on optional
 * runtime dependencies) by reading class headers directly from the program JAR, configured
 * library JARs (such as Paper API), and JDK system resources.</p>
 */
final class ClassHierarchyResolver {

    record TypeInfo(String name, String superName, String[] interfaces, boolean isInterface) {
    }

    private final Map<String, TypeInfo> cache = new HashMap<>();
    private final Map<String, byte[]> programClasses;
    private final List<Path> libraryJars;

    ClassHierarchyResolver(Map<String, byte[]> programClasses, List<Path> libraryJars) {
        this.programClasses = programClasses;
        this.libraryJars = libraryJars;
        preloadProgramClasses();
        preloadLibraryHeaders();
    }

    private void preloadProgramClasses() {
        for (Map.Entry<String, byte[]> entry : programClasses.entrySet()) {
            readHeader(entry.getValue());
        }
    }

    private void preloadLibraryHeaders() {
        for (Path lib : libraryJars) {
            if (lib == null || !Files.isRegularFile(lib)) {
                continue;
            }
            String fileName = lib.getFileName().toString();
            if (!fileName.endsWith(".jar")) {
                continue;
            }
            try (JarFile jar = new JarFile(lib.toFile())) {
                var entries = jar.entries();
                while (entries.hasMoreElements()) {
                    JarEntry je = entries.nextElement();
                    if (!je.isDirectory() && je.getName().endsWith(".class")
                            && !je.getName().startsWith("META-INF/")
                            && !je.getName().endsWith("module-info.class")) {
                        String internal = je.getName().substring(0, je.getName().length() - 6);
                        if (cache.containsKey(internal)) {
                            continue;
                        }
                        try (InputStream in = jar.getInputStream(je)) {
                            readHeader(in.readAllBytes());
                        }
                    }
                }
            } catch (IOException ignored) {
                // Non-JAR or unreadable library entry; fall back to JDK loader if needed.
            }
        }
    }

    private TypeInfo readHeader(byte[] bytes) {
        ClassReader cr = new ClassReader(bytes);
        TypeInfo info = new TypeInfo(
                cr.getClassName(),
                cr.getSuperName(),
                cr.getInterfaces(),
                (cr.getAccess() & Opcodes.ACC_INTERFACE) != 0);
        cache.put(info.name(), info);
        return info;
    }

    TypeInfo resolve(String internalName) {
        if (internalName == null) {
            return null;
        }
        TypeInfo cached = cache.get(internalName);
        if (cached != null) {
            return cached;
        }
        byte[] programBytes = programClasses.get(internalName);
        if (programBytes != null) {
            return readHeader(programBytes);
        }
        try (InputStream in = ClassLoader.getSystemResourceAsStream(internalName + ".class")) {
            if (in != null) {
                return readHeader(in.readAllBytes());
            }
        } catch (IOException ignored) {
        }
        return null;
    }

    boolean isAssignableFrom(String target, String candidate) {
        if (target.equals(candidate) || "java/lang/Object".equals(target)) {
            return true;
        }
        Set<String> visited = new HashSet<>();
        return dfsAssignable(target, candidate, visited);
    }

    private boolean dfsAssignable(String target, String current, Set<String> visited) {
        if (current == null || !visited.add(current)) {
            return false;
        }
        if (target.equals(current)) {
            return true;
        }
        TypeInfo info = resolve(current);
        if (info == null) {
            return false;
        }
        if (info.superName() != null && dfsAssignable(target, info.superName(), visited)) {
            return true;
        }
        if (info.interfaces() != null) {
            for (String itf : info.interfaces()) {
                if (dfsAssignable(target, itf, visited)) {
                    return true;
                }
            }
        }
        return false;
    }

    String getCommonSuperClass(String type1, String type2) {
        if (type1.equals(type2)) {
            return type1;
        }
        if ("java/lang/Object".equals(type1) || "java/lang/Object".equals(type2)) {
            return "java/lang/Object";
        }
        if (isAssignableFrom(type1, type2)) {
            return type1;
        }
        if (isAssignableFrom(type2, type1)) {
            return type2;
        }
        TypeInfo info1 = resolve(type1);
        TypeInfo info2 = resolve(type2);
        if (info1 == null || info2 == null || info1.isInterface() || info2.isInterface()) {
            return "java/lang/Object";
        }
        String cur = type1;
        Set<String> visited = new HashSet<>();
        while (cur != null && visited.add(cur)) {
            TypeInfo curInfo = resolve(cur);
            if (curInfo == null || curInfo.superName() == null) {
                return "java/lang/Object";
            }
            cur = curInfo.superName();
            if (isAssignableFrom(cur, type2)) {
                return cur;
            }
        }
        return "java/lang/Object";
    }

    ClassWriter newClassWriter() {
        return new ClassWriter(ClassWriter.COMPUTE_FRAMES) {
            @Override
            protected String getCommonSuperClass(String type1, String type2) {
                return ClassHierarchyResolver.this.getCommonSuperClass(type1, type2);
            }
        };
    }
}
