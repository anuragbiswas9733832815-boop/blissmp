package com.blissmp.obfuscator;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.BasicValue;
import org.objectweb.asm.tree.analysis.BasicVerifier;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

/**
 * Post-obfuscation bytecode & Paper-plugin safety verifier.
 *
 * <p>Validates every class in the obfuscated JAR with ASM's {@link BasicVerifier},
 * confirms JVM ClassFile version {@code <= 65} (Java 21), checks that every
 * {@code plugin.yml} / {@code paper-plugin.yml} entrypoint exists with a public
 * no-arg constructor, and verifies every {@code @EventHandler} listener method
 * remains non-synthetic and non-bridge so Paper will register it.</p>
 */
final class JarVerifier {

    private static final String EVENT_HANDLER_DESC = "Lorg/bukkit/event/EventHandler;";
    private static final int MAX_SUPPORTED_MAJOR = 65; // Java 21

    private JarVerifier() {
    }

    static void verify(Path jarPath, Set<String> expectedEntrypoints, ObfuscationStats stats)
            throws IOException {
        Set<String> foundClasses = new HashSet<>();
        int verifiedCount = 0;
        int eventHandlerCount = 0;

        try (JarFile jar = new JarFile(jarPath.toFile())) {
            Enumeration<JarEntry> entries = jar.entries();
            while (entries.hasMoreElements()) {
                JarEntry entry = entries.nextElement();
                if (entry.isDirectory() || !entry.getName().endsWith(".class")
                        || entry.getName().endsWith("module-info.class")) {
                    continue;
                }
                byte[] bytes;
                try (InputStream in = jar.getInputStream(entry)) {
                    bytes = in.readAllBytes();
                }

                ClassNode cn = new ClassNode(Opcodes.ASM9);
                ClassReader cr = new ClassReader(bytes);
                cr.accept(cn, 0);

                int major = cn.version & 0xFFFF;
                if (major > MAX_SUPPORTED_MAJOR) {
                    throw new IllegalStateException("Class " + cn.name
                            + " has unsupported ClassFile major version " + major);
                }

                foundClasses.add(cn.name);
                verifyEntrypointContract(cn, expectedEntrypoints);

                Analyzer<BasicValue> analyzer = new Analyzer<>(new BasicVerifier());
                for (MethodNode mn : cn.methods) {
                    if (hasAnnotation(mn, EVENT_HANDLER_DESC)) {
                        verifyEventHandler(cn.name, mn);
                        eventHandlerCount++;
                    }
                    if (mn.instructions != null && mn.instructions.size() > 0) {
                        try {
                            analyzer.analyze(cn.name, mn);
                        } catch (AnalyzerException ex) {
                            throw new IllegalStateException("Bytecode verification failed in "
                                    + cn.name + "." + mn.name + mn.desc + ": " + ex.getMessage(), ex);
                        }
                    }
                }
                verifiedCount++;
            }
        }

        for (String entrypoint : expectedEntrypoints) {
            String internal = entrypoint.replace('.', '/');
            if (!foundClasses.contains(internal)) {
                throw new IllegalStateException("Required plugin entrypoint class missing from "
                        + "obfuscated JAR: " + entrypoint);
            }
        }

        stats.setVerifiedClasses(verifiedCount);
        stats.setVerifiedEventHandlers(eventHandlerCount);
    }

    private static void verifyEntrypointContract(ClassNode cn, Set<String> expectedEntrypoints) {
        String dotted = cn.name.replace('/', '.');
        if (!expectedEntrypoints.contains(dotted)) {
            return;
        }
        if ((cn.access & Opcodes.ACC_PUBLIC) == 0 || (cn.access & Opcodes.ACC_ABSTRACT) != 0) {
            throw new IllegalStateException("Entrypoint class " + dotted
                    + " must remain public and non-abstract");
        }
        boolean hasPublicNoArgCtor = false;
        for (MethodNode mn : cn.methods) {
            if ("<init>".equals(mn.name) && "()V".equals(mn.desc)
                    && (mn.access & Opcodes.ACC_PUBLIC) != 0) {
                hasPublicNoArgCtor = true;
                break;
            }
        }
        if (!hasPublicNoArgCtor) {
            throw new IllegalStateException("Entrypoint class " + dotted
                    + " is missing its public no-arg constructor");
        }
    }

    private static void verifyEventHandler(String owner, MethodNode mn) {
        if ((mn.access & (Opcodes.ACC_SYNTHETIC | Opcodes.ACC_BRIDGE)) != 0) {
            throw new IllegalStateException("@EventHandler method " + owner + "." + mn.name
                    + " was marked synthetic/bridge — Paper would skip registering it!");
        }
        Type returnType = Type.getReturnType(mn.desc);
        Type[] argTypes = Type.getArgumentTypes(mn.desc);
        if (returnType.getSort() != Type.VOID || argTypes.length != 1) {
            throw new IllegalStateException("@EventHandler method " + owner + "." + mn.name
                    + mn.desc + " has invalid Bukkit listener signature");
        }
    }

    private static boolean hasAnnotation(MethodNode mn, String desc) {
        if (mn.visibleAnnotations == null) {
            return false;
        }
        for (AnnotationNode an : mn.visibleAnnotations) {
            if (desc.equals(an.desc)) {
                return true;
            }
        }
        return false;
    }
}
