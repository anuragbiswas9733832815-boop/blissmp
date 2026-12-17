package com.blissmp.obfuscator;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.SimpleRemapper;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.BasicValue;
import org.objectweb.asm.tree.analysis.BasicVerifier;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.Collections;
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
                verifyPaperRemapperCompatibility(cn, bytes);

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

    /**
     * Paper 1.21+ runs NeoForged AutoRenamingTool ({@code PluginRemapper}) on every plugin
     * JAR at server startup. {@code ClassProviderImpl$ClassInfo} indexes fields strictly by
     * {@code field.name} (without descriptor) and methods by {@code name + " " + desc}, and
     * {@code RenamingTransformer} runs ASM's {@code ClassRemapper} over every class.
     * Enforce all three invariants here so no obfuscated JAR can crash Paper startup.
     */
    private static void verifyPaperRemapperCompatibility(ClassNode cn, byte[] rawBytes) {
        if (cn.fields != null) {
            Set<String> seenFields = new HashSet<>(cn.fields.size() * 2);
            for (FieldNode fn : cn.fields) {
                if (!seenFields.add(fn.name)) {
                    throw new IllegalStateException("Duplicate field name '" + fn.name + "' in class "
                            + cn.name + " (incompatible with Paper PluginRemapper / AutoRenamingTool)");
                }
            }
        }
        if (cn.methods != null) {
            Set<String> seenMethods = new HashSet<>(cn.methods.size() * 2);
            for (MethodNode mn : cn.methods) {
                String key = mn.name + " " + mn.desc;
                if (!seenMethods.add(key)) {
                    throw new IllegalStateException("Duplicate method signature '" + key
                            + "' in class " + cn.name);
                }
            }
        }
        ClassWriter cw = new ClassWriter(0);
        ClassRemapper remapper = new ClassRemapper(
                cw, new SimpleRemapper(Opcodes.ASM9, Collections.emptyMap()));
        new ClassReader(rawBytes).accept(remapper, 0);
        if (cw.toByteArray().length == 0) {
            throw new IllegalStateException("ASM ClassRemapper produced empty output for " + cn.name);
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
