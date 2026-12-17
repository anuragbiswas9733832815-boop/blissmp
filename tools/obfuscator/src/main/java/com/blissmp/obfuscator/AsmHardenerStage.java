package com.blissmp.obfuscator;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.jar.JarOutputStream;
import java.util.stream.Collectors;

/**
 * Stage 2: Runs the multi-layer ASM 9.8 bytecode hardening pipeline over every
 * class in the JAR, recomputing valid Java 21 {@code StackMapTable} frames using
 * {@link ClassHierarchyResolver}.
 */
final class AsmHardenerStage {

    private AsmHardenerStage() {
    }

    static void run(ObfuscationConfig config,
                    Path inputJar,
                    Path outputJar,
                    Set<String> protectedClassNames,
                    ObfuscationStats stats) throws IOException {
        Map<String, byte[]> classBytes = new LinkedHashMap<>();
        Map<String, byte[]> resources = new LinkedHashMap<>();

        try (JarFile jar = new JarFile(inputJar.toFile())) {
            Enumeration<JarEntry> entries = jar.entries();
            while (entries.hasMoreElements()) {
                JarEntry entry = entries.nextElement();
                if (entry.isDirectory()) {
                    continue;
                }
                try (InputStream in = jar.getInputStream(entry)) {
                    byte[] data = in.readAllBytes();
                    String name = entry.getName();
                    if (name.endsWith(".class") && !name.endsWith("module-info.class")) {
                        String internal = name.substring(0, name.length() - 6);
                        classBytes.put(internal, data);
                    } else {
                        resources.put(name, data);
                    }
                }
            }
        }

        ClassHierarchyResolver resolver = new ClassHierarchyResolver(classBytes, config.libraries());
        Set<String> protectedInternal = protectedClassNames.stream()
                .map(c -> c.replace('.', '/'))
                .collect(Collectors.toSet());

        Random rng = new Random(config.seed() ^ 0xA5A55A5AF0F00F0FL);

        if (outputJar.getParent() != null) {
            Files.createDirectories(outputJar.getParent());
        }
        try (JarOutputStream jos = new JarOutputStream(Files.newOutputStream(outputJar))) {
            // Write preserved resources first (including META-INF/MANIFEST.MF and plugin.yml).
            for (Map.Entry<String, byte[]> res : resources.entrySet()) {
                JarEntry je = new JarEntry(res.getKey());
                je.setTime(0L); // deterministic reproducible ZIP timestamps
                jos.putNextEntry(je);
                jos.write(res.getValue());
                jos.closeEntry();
                stats.incResourcesCopied();
            }

            // Harden and write every class file.
            for (Map.Entry<String, byte[]> cls : classBytes.entrySet()) {
                byte[] hardened = hardenClass(
                        cls.getValue(), config, resolver, protectedInternal, rng, stats);
                JarEntry je = new JarEntry(cls.getKey() + ".class");
                je.setTime(0L);
                jos.putNextEntry(je);
                jos.write(hardened);
                jos.closeEntry();
                stats.incClassesProcessed();
            }
        }
    }

    private static byte[] hardenClass(byte[] originalBytes,
                                      ObfuscationConfig config,
                                      ClassHierarchyResolver resolver,
                                      Set<String> protectedInternal,
                                      Random rng,
                                      ObfuscationStats stats) {
        ClassNode cn = new ClassNode(Opcodes.ASM9);
        ClassReader cr = new ClassReader(originalBytes);
        cr.accept(cn, ClassReader.EXPAND_FRAMES);

        boolean transformed = false;
        String decryptorMethod = null;

        if (config.desugarConcatEnabled()) {
            int before = stats.concatSitesDesugared();
            StringConcatDesugarPass.apply(cn, stats);
            if (stats.concatSitesDesugared() > before) {
                transformed = true;
            }
        }
        if (config.stringEncryptionEnabled()) {
            decryptorMethod = StringEncryptionPass.apply(cn, protectedInternal, rng, stats);
            if (decryptorMethod != null) {
                transformed = true;
            }
        }
        if (config.numberObfuscationEnabled()) {
            int before = stats.numbersObfuscated();
            NumberObfuscationPass.apply(cn, decryptorMethod, rng, stats);
            if (stats.numbersObfuscated() > before) {
                transformed = true;
            }
        }
        if (config.flowObfuscationEnabled()) {
            int before = stats.opaquePredicatesInjected();
            FlowObfuscationPass.apply(cn, decryptorMethod, rng, stats);
            if (stats.opaquePredicatesInjected() > before) {
                transformed = true;
            }
        }
        if (config.antiDecompilerEnabled()) {
            int before = stats.syntheticMembersMarked();
            AntiDecompilerPass.apply(cn, protectedInternal, stats);
            if (stats.syntheticMembersMarked() > before) {
                transformed = true;
            }
        }
        if (config.metadataStripEnabled()) {
            int before = stats.debugItemsStripped();
            MetadataStripPass.apply(cn, stats);
            if (stats.debugItemsStripped() > before) {
                transformed = true;
            }
        }

        if (!transformed) {
            return originalBytes;
        }

        ClassWriter cw = resolver.newClassWriter();
        cn.accept(cw);
        return cw.toByteArray();
    }
}
